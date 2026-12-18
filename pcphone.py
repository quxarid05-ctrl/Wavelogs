"""PC side. Setup once:  pip install PyAudioWPatch sounddevice numpy
Run (in the platform-tools folder, phone plugged in, app started):  python pcphone.py
Mic delay mode (match the Latency mode in Wavelogs):  python pcphone.py --lat low | balanced | safe
"""
import argparse, ctypes, queue, socket, subprocess, sys, threading, time
import numpy as np
import pyaudiowpatch as pyaudio
import sounddevice as sd

PORT = 5555
CTL_PORT = 5556        # latency ping
KEY_PORT = 5557        # meme sound hotkeys (Numpad keys set in the app)
MIC_RATE = 48000
LAT_PREFILL = {"low": 0.02, "balanced": 0.05, "safe": 0.12}   # mic jitter buffer, seconds
MIC_PREFILL = LAT_PREFILL["balanced"]   # default; changed by --lat


class MicBuf:
    """Jitter buffer: smooths the phone-mic stream so the virtual mic never stutters."""
    def __init__(self):
        self.b = bytearray()
        self.lock = threading.Lock()
        self.playing = False
        self.pre = int(MIC_RATE * 4 * MIC_PREFILL) // 4 * 4

    def push(self, data):
        with self.lock:
            self.b += data
            if len(self.b) > MIC_RATE * 8:             # 2 s emergency cap only
                del self.b[:(len(self.b) - self.pre) // 4 * 4]

    def pull(self, n):
        with self.lock:
            if not self.playing:
                if len(self.b) < self.pre:
                    return bytes(n)
                self.playing = True
            if len(self.b) < n:
                self.playing = False                  # underrun: silence, rebuffer
                return bytes(n)
            out = bytes(self.b[:n])
            del self.b[:n]
            extra = len(self.b) - self.pre * 2        # backlog: catch up slowly, never dump
            if extra > 0:
                del self.b[:min(extra // 4 * 4, 8)]   # 2 frames per callback (inaudible)
            return out


def adb_forward():
    try:
        for p in (PORT, CTL_PORT, KEY_PORT):
            subprocess.run(["adb", "forward", f"tcp:{p}", f"tcp:{p}"],
                           check=True, capture_output=True)
        return True
    except Exception:
        return False


def find_cable():
    """Returns (device_index, is_wasapi). Prefers WASAPI, falls back to any API.
    If nothing is found, prints every audio device so we can see what Python sees."""
    devs = sd.query_devices()
    apis = sd.query_hostapis()

    def pick(wasapi_only):
        for i, d in enumerate(devs):
            if "cable in" not in d["name"].lower() or d["max_output_channels"] <= 0:
                continue
            is_w = "WASAPI" in apis[d["hostapi"]]["name"]
            if wasapi_only and not is_w:
                continue
            return i, is_w
        return None

    found = pick(True) or pick(False)
    if found:
        print("Using virtual mic device:", devs[found[0]]["name"],
              "| API:", apis[devs[found[0]]["hostapi"]]["name"])
        return found

    print("---- DEBUG: audio devices Python can see ----")
    print("Python:", sys.version.split()[0], "| sounddevice:", sd.__version__)
    for i, d in enumerate(devs):
        print(f"[{i}] {d['name']} | API: {apis[d['hostapi']]['name']} "
              f"| out={d['max_output_channels']} in={d['max_input_channels']}")
    print("---- END DEBUG ----")
    sys.exit("VB-Cable not found (see device list above). "
             "Send me this list and I will fix the match.")


def get_loopback(p):
    wasapi = p.get_host_api_info_by_type(pyaudio.paWASAPI)
    spk = p.get_device_info_by_index(wasapi["defaultOutputDevice"])
    if "CABLE" in spk["name"]:
        sys.exit("Windows default output is CABLE. Set it to your normal output device.")
    if not spk.get("isLoopbackDevice"):
        for lb in p.get_loopback_device_info_generator():
            if spk["name"] in lb["name"]:
                return lb
        sys.exit("No loopback device found for your default output.")
    return spk


def connect():
    while True:
        if adb_forward():
            s = socket.socket()
            s.settimeout(3)
            try:
                s.connect(("127.0.0.1", PORT))
                if s.recv(1) == b"\x01":
                    s.settimeout(None)
                    s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                    return s
            except OSError:
                pass
            s.close()
            print("Waiting for phone app (open it and press START)...")
        else:
            print("ADB not ready: check cable, USB debugging, adb in this folder.")
        time.sleep(1)


def key_listener(alive):
    """Meme hotkeys. The phone sends which Numpad key plays which sound ("B id:vk,id:vk");
    when one of those keys is pressed we tell the phone to play it ("P id").
    Only reads the key state, never blocks or changes any key, so games are not affected."""
    if sys.platform != "win32":
        return
    user32 = ctypes.windll.user32
    user32.GetAsyncKeyState.argtypes = [ctypes.c_int]
    while alive.is_set():
        try:
            c = socket.create_connection(("127.0.0.1", KEY_PORT), timeout=3)
        except OSError:
            time.sleep(1)
            continue
        c.settimeout(None)
        c.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        binds = {}               # virtual-key code -> sound id (replaced as a whole, so no lock needed)
        dead = threading.Event()

        def reader():
            nonlocal binds
            buf = b""
            try:
                while not dead.is_set():
                    d = c.recv(4096)
                    if not d:
                        break
                    buf += d
                    while b"\n" in buf:
                        line, buf = buf.split(b"\n", 1)
                        text = line.decode(errors="ignore").strip()
                        if text.startswith("B"):
                            nb = {}
                            for part in text[1:].strip().split(","):
                                if ":" in part:
                                    sid, vk = part.split(":", 1)
                                    try:
                                        nb[int(vk)] = sid
                                    except ValueError:
                                        pass
                            binds = nb
                            print("Meme keys:", len(nb), "sound(s) assigned")
            except OSError:
                pass
            dead.set()

        threading.Thread(target=reader, daemon=True).start()
        down = {}
        try:
            while alive.is_set() and not dead.is_set():
                for vk, sid in list(binds.items()):
                    pressed = bool(user32.GetAsyncKeyState(vk) & 0x8000)
                    if pressed and not down.get(vk):
                        c.sendall(f"P {sid}\n".encode())
                    down[vk] = pressed
                time.sleep(0.01)
        except OSError:
            pass
        dead.set()
        try:
            c.close()
        except OSError:
            pass
        time.sleep(1)


def run(sock, p, spk, cable):
    cable_idx, cable_wasapi = cable
    rate = int(spk["defaultSampleRate"])
    ch = int(spk["maxInputChannels"])
    sock.sendall(rate.to_bytes(4, "big"))
    q = queue.Queue(maxsize=12)      # about 120 ms; old audio is dropped, never piles up
    alive = threading.Event()
    alive.set()

    def cb(data, frames, t, status):
        a = np.frombuffer(data, dtype=np.int16).reshape(-1, ch)
        if ch == 1:
            a = np.repeat(a, 2, axis=1)
        elif ch > 2:
            a = a[:, :2]
        b = a.tobytes()
        try:
            q.put_nowait(b)
        except queue.Full:
            try:
                q.get_nowait()
                q.put_nowait(b)
            except Exception:
                pass
        return (None, pyaudio.paContinue)

    def sender():
        try:
            while alive.is_set():
                try:
                    data = q.get(timeout=0.5)
                except queue.Empty:
                    continue
                sock.sendall(data)
        except OSError:
            pass
        alive.clear()

    def control():
        while alive.is_set():
            try:
                c = socket.create_connection(("127.0.0.1", CTL_PORT), timeout=3)
                c.settimeout(5)
                c.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                while alive.is_set():
                    d = c.recv(64)
                    if not d:
                        break
                    c.sendall(d)      # echo -> phone measures USB ping
                c.close()
            except OSError:
                pass
            time.sleep(1)

    cap = p.open(format=pyaudio.paInt16, channels=ch, rate=rate,
                 frames_per_buffer=rate // 100, input=True,
                 input_device_index=spk["index"], stream_callback=cb)
    mb = MicBuf()

    def mic_cb(outdata, frames, t, status):
        outdata[:] = mb.pull(frames * 4)

    extra = sd.WasapiSettings(auto_convert=True) if cable_wasapi else None
    out = sd.RawOutputStream(samplerate=MIC_RATE, channels=2, dtype="int16",
                             device=cable_idx, latency="low", callback=mic_cb,
                             extra_settings=extra)
    out.start()
    threading.Thread(target=sender, daemon=True).start()
    threading.Thread(target=control, daemon=True).start()
    threading.Thread(target=key_listener, args=(alive,), daemon=True).start()
    print(f"CONNECTED. PC audio ({rate} Hz) -> phone, phone mic -> CABLE Input.")
    buf = b""
    try:
        while alive.is_set():
            data = sock.recv(65536)
            if not data:
                break
            buf += data
            n = len(buf) // 2 * 2
            chunk, buf = buf[:n], buf[n:]
            mono = np.frombuffer(chunk, dtype=np.int16)
            mb.push(np.repeat(mono, 2).tobytes())
    finally:
        alive.clear()
        for fn in (cap.stop_stream, cap.close, out.stop, out.close, sock.close):
            try:
                fn()
            except Exception:
                pass
        print("Disconnected. Reconnecting...")


def main():
    global MIC_PREFILL
    ap = argparse.ArgumentParser()
    ap.add_argument("--lat", choices=list(LAT_PREFILL), default="balanced")
    MIC_PREFILL = LAT_PREFILL[ap.parse_args().lat]
    print(f"Mic delay mode: {MIC_PREFILL * 1000:.0f} ms buffer")
    if sys.platform == "win32":
        try:
            ctypes.windll.winmm.timeBeginPeriod(1)    # finer Windows timer = steadier audio
        except Exception:
            pass
    cable = find_cable()
    p = pyaudio.PyAudio()
    spk = get_loopback(p)
    print("Capturing:", spk["name"])
    while True:
        try:
            run(connect(), p, spk, cable)
        except Exception as e:
            print("Error:", e)
        time.sleep(1)


if __name__ == "__main__":
    main()
