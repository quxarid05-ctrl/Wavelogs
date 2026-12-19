package com.pcphone.audio

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.ToneGenerator
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** Hardware noise suppressor and auto gain on the phone mic (when the phone has them). */
object Fx {
    @Volatile var ns: NoiseSuppressor? = null
    @Volatile var agc: AutomaticGainControl? = null

    fun attachMic(sid: Int) {
        detachMic()
        ns = try { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(sid) else null } catch (_: Exception) { null }
        agc = try { if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(sid) else null } catch (_: Exception) { null }
        applyMic()
    }

    fun detachMic() {
        try { ns?.release() } catch (_: Exception) {}
        try { agc?.release() } catch (_: Exception) {}
        ns = null; agc = null
    }

    fun applyMic() {
        try { ns?.enabled = Store.noiseSup } catch (_: Exception) {}
        try { agc?.enabled = Store.agc } catch (_: Exception) {}
    }
}

class AudioService : Service() {
    companion object {
        const val PORT = 5555
        const val CTL_PORT = 5556
        const val KEY_PORT = 5557   // PC hotkeys for the meme sounds
        const val PC_MS = 15f   // estimated PC capture delay
        const val HW_MS = 12f   // estimated phone output delay
        const val ACTION_STOP = "com.pcphone.audio.STOP"
        const val ACTION_MUTE = "com.pcphone.audio.MUTE"
        private const val CH_ID = "a"
        private const val NOTIF_ID = 1
    }

    @Volatile private var running = false
    @Volatile private var activeSock: Socket? = null
    @Volatile private var ctlSock: Socket? = null
    private var server: ServerSocket? = null
    private var ctl: ServerSocket? = null
    private var keySrv: ServerSocket? = null
    @Volatile private var keySock: Socket? = null
    private var sentBindVer = -1
    private var lastSig = ""

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Store.init(this)
        when (i?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_MUTE -> {
                Store.muted = !Store.muted
                if (!Store.muted) Store.micOn = true
                refreshNotification()
                return START_NOT_STICKY
            }
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_ID, "Audio link", NotificationManager.IMPORTANCE_LOW))
        startForeground(
            NOTIF_ID, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        if (!running) {
            running = true
            Store.conn = 1
            Store.history = emptyList()
            Store.autoStopLeft = -1
            lastSig = ""
            Thread { serve() }.start()
            Thread { serveCtl() }.start()
            Thread { serveKeys() }.start()
            Thread { monitorLoop() }.start()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        Store.conn = 0
        Store.autoStopLeft = -1
        Store.earLevelRaw = 0f
        Store.micLevelRaw = 0f
        Store.queueRaw = 0f
        Store.history = emptyList()
        try { server?.close() } catch (_: Exception) {}
        try { ctl?.close() } catch (_: Exception) {}
        try { keySrv?.close() } catch (_: Exception) {}
        try { keySock?.close() } catch (_: Exception) {}
        MemeBoard.stop()
        try { activeSock?.close() } catch (_: Exception) {}
        try { ctlSock?.close() } catch (_: Exception) {}
        super.onDestroy()
    }

    // ---------------------------------------------------------------- notification

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val text = when (Store.conn) {
            2 -> if (Store.muted) "PC connected · mic muted" else "PC connected · USB"
            else -> "Waiting for PC"
        }
        val b = Notification.Builder(this, CH_ID)
            .setContentTitle("Wavelogs")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        if (Store.notifButtons) {
            b.addAction(action("Stop", ACTION_STOP, 1, android.R.drawable.ic_menu_close_clear_cancel))
            b.addAction(
                action(if (Store.muted) "Unmute" else "Mute", ACTION_MUTE, 2, android.R.drawable.ic_lock_silent_mode)
            )
        }
        return b.build()
    }

    private fun action(title: String, act: String, code: Int, icon: Int): Notification.Action {
        val pi = PendingIntent.getService(
            this, code, Intent(this, AudioService::class.java).setAction(act),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Action.Builder(Icon.createWithResource(this, icon), title, pi).build()
    }

    private fun refreshNotification() {
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
        } catch (_: Exception) {}
    }

    // ---------------------------------------------------------------- 1 Hz housekeeping

    private fun monitorLoop() {
        var waitStart = 0L
        while (running) {
            try {
                val c = Store.conn

                // latency graph: measured = USB ping + phone buffer, estimated = PC + phone hardware
                if (c == 2) {
                    val est = (PC_MS + HW_MS + Store.calib).coerceAtLeast(0f)
                    val meas = Store.pingRaw + Store.queueRaw
                    Store.history = (Store.history + LatPoint(meas, est)).takeLast(70)
                }

                // auto-stop when no PC connects
                val mins = Store.autoStopMin
                if (c == 1 && mins > 0) {
                    if (waitStart == 0L) waitStart = System.currentTimeMillis()
                    val left = mins * 60 - ((System.currentTimeMillis() - waitStart) / 1000L).toInt()
                    Store.autoStopLeft = left.coerceAtLeast(0)
                    if (left <= 0) {
                        Store.toast("Auto-stopped. No PC connected for $mins min.")
                        Store.autoStopLeft = -1
                        stopSelf()
                        return
                    }
                } else {
                    waitStart = 0L
                    Store.autoStopLeft = -1
                }

                // meme hotkeys: send the list to the PC again when it changed
                val ks = keySock
                if (ks != null && sentBindVer != MemeBoard.bindVer) sendBinds(ks)

                // notification text / buttons
                val sig = "${Store.conn}|${Store.muted}|${Store.notifButtons}"
                if (sig != lastSig) {
                    lastSig = sig
                    refreshNotification()
                }
                Thread.sleep(1000)
            } catch (_: InterruptedException) {
                return
            } catch (_: Exception) {
            }
        }
    }

    private fun connectFx() {
        try {
            val v = getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 160)
            Handler(Looper.getMainLooper()).postDelayed({ try { tg.release() } catch (_: Exception) {} }, 500)
        } catch (_: Exception) {}
    }

    // ---------------------------------------------------------------- sockets

    private fun serve() {
        try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(PORT))
            server = ss
            while (running) {
                val s = ss.accept()
                try { handle(s) } catch (_: Exception) {}
                try { s.close() } catch (_: Exception) {}
                if (running) Store.conn = 1
            }
        } catch (_: Exception) {
            if (running) Store.toast("Port $PORT is busy. Stop the app and start it again.")
        }
    }

    private fun serveCtl() {
        try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(CTL_PORT))
            ctl = ss
            while (running) {
                val s = ss.accept()
                try { ping(s) } catch (_: Exception) {}
                try { s.close() } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun serveKeys() {
        try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(KEY_PORT))
            keySrv = ss
            while (running) {
                val s = ss.accept()
                try { keys(s) } catch (_: Exception) {}
                keySock = null
                try { s.close() } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    /** Sends "B id:vk,id:vk" to the PC. */
    private fun sendBinds(s: Socket) {
        try {
            synchronized(s) {
                sentBindVer = MemeBoard.bindVer
                val o = s.getOutputStream()
                o.write(("B " + MemeBoard.binds() + "\n").toByteArray())
                o.flush()
            }
        } catch (_: Exception) {}
    }

    /** The PC tells us which hotkey was pressed: "P id". */
    private fun keys(s: Socket) {
        s.tcpNoDelay = true
        keySock = s
        sendBinds(s)
        val r = BufferedReader(InputStreamReader(s.getInputStream()))
        while (running) {
            val line = r.readLine() ?: break
            if (line.startsWith("P ")) MemeBoard.toggle(line.substring(2).trim())   // same key again = stop
        }
    }

    private fun ping(s: Socket) {
        ctlSock = s
        s.tcpNoDelay = true
        s.soTimeout = 3000
        val o = java.io.DataOutputStream(s.getOutputStream())
        val i = DataInputStream(s.getInputStream())
        var ema = 0f
        var first = true
        while (running) {
            val t0 = System.nanoTime()
            o.writeLong(t0); o.flush()
            i.readLong()
            val one = (System.nanoTime() - t0) / 1e6f / 2f
            ema = if (first) one else ema * 0.7f + one * 0.3f
            first = false
            Store.pingRaw = ema
            Thread.sleep(1000)
        }
    }

    // ---------------------------------------------------------------- audio

    private fun latFrames(minBytes: Int): Int {
        val mul = when (Store.latMode) { 0 -> 1f; 1 -> 1.5f; else -> 3f }
        return ((minBytes / 4) * mul).toInt()
    }

    private fun openMonitor(): AudioTrack? = try {
        val enc = AudioFormat.ENCODING_PCM_16BIT
        val min = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_MONO, enc)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(48000).setEncoding(enc)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setBufferSizeInBytes(min * 2)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        t.play()
        t
    } catch (_: Exception) {
        null
    }

    private fun closeMonitor(t: AudioTrack?) {
        if (t == null) return
        try { t.stop() } catch (_: Exception) {}
        try { t.release() } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    private fun handle(s: Socket) {
        activeSock = s
        s.tcpNoDelay = true
        val inp = DataInputStream(s.getInputStream())
        val out = s.getOutputStream()
        out.write(1); out.flush()
        val rate = inp.readInt()
        if (rate < 8000 || rate > 192000) return

        val enc = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, enc)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(rate).setEncoding(enc)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            )
            .setBufferSizeInBytes(minBuf * 4)   // room for every latency mode, the active size is set below
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        var lastLat = Store.latMode
        track.setBufferSizeInFrames(latFrames(minBuf))

        Store.history = emptyList()
        Store.pingRaw = 0f
        Store.conn = 2
        if (Store.soundOnConnect) connectFx()

        val alive = AtomicBoolean(true)
        val mic = Thread {
            var rec: AudioRecord? = null
            var cur = -1
            var mon: AudioTrack? = null
            try {
                val dsp = MicDsp(48000.0)
                val sb = ShortArray(960)
                val ob = ByteArray(1920)
                while (alive.get()) {
                    if (!Store.micArmed()) {                    // mic OFF or muted: really release it
                        rec?.let { Mic.close(it) }
                        rec = null; cur = -1
                        if (mon != null) { closeMonitor(mon); mon = null }
                        Store.micLevelRaw = 0f
                        Thread.sleep(30)
                        continue
                    }
                    if (rec == null || cur != Store.micSrc) {   // (re)open with the chosen source
                        rec?.let { Mic.close(it) }
                        rec = null
                        cur = Store.micSrc
                        rec = try { Mic.open(cur) } catch (_: Exception) { null }
                        if (rec == null) {                       // mic busy or not allowed: keep the link alive
                            Store.muted = true
                            Store.toast("Couldn't open the mic. Check the permission.")
                            continue
                        }
                    }
                    val r = rec ?: break
                    val want = when (Store.latMode) { 0 -> 240; 1 -> 480; else -> 960 }
                    val n = r.read(sb, 0, want)
                    if (n < 0) break
                    if (n == 0) continue
                    if (!Store.micTransmit()) {                  // hold mode, button not pressed
                        Store.micLevelRaw = 0f
                        if (mon != null) { closeMonitor(mon); mon = null }
                        continue
                    }
                    dsp.process(sb, n)
                    MemeBoard.mix(sb, n)                         // meme sound heading to the PC
                    for (k in 0 until n) {
                        ob[2 * k] = (sb[k].toInt() and 0xFF).toByte()
                        ob[2 * k + 1] = (sb[k].toInt() shr 8).toByte()
                    }
                    out.write(ob, 0, n * 2)
                    if (Store.monitorOn) {                       // hear yourself in the earbuds
                        if (mon == null) mon = openMonitor()
                        val m = mon
                        if (m != null) {
                            m.setVolume(Store.monitorVol / 100f)
                            m.write(sb, 0, n, AudioTrack.WRITE_NON_BLOCKING)
                        }
                    } else if (mon != null) {
                        closeMonitor(mon); mon = null
                    }
                }
            } catch (_: Exception) {}
            rec?.let { Mic.close(it) }
            closeMonitor(mon)
            alive.set(false)
            try { s.close() } catch (_: Exception) {}
        }
        mic.start()

        try {
            track.play()
            val b = ByteArray(960)
            var written = 0L
            val ear = EarDsp(rate.toDouble())
            while (alive.get()) {
                if (Store.latMode != lastLat) {
                    lastLat = Store.latMode
                    track.setBufferSizeInFrames(latFrames(minBuf))
                }
                // too much audio waiting: drop the oldest so the delay never grows
                val avail = inp.available()
                val high: Int
                val keep: Int
                when (lastLat) {
                    0 -> { high = 7680; keep = 2880 }
                    1 -> { high = 11520; keep = 3840 }
                    else -> { high = 23040; keep = 9600 }
                }
                if (avail > high) {
                    var left = (avail - keep) / 4 * 4
                    while (left > 0) {
                        val k = inp.skipBytes(left)
                        if (k <= 0) break
                        left -= k
                    }
                }
                inp.readFully(b)
                if (!Store.earOn) {                              // PC -> phone switched off: just discard
                    Store.earLevelRaw = 0f
                    Store.queueRaw = 0f
                    continue
                }
                val vol = Store.earVol / 100f
                Store.earLevelRaw = levelFromRms(ear.rms(b, b.size) * vol)
                ear.process(b, b.size)
                track.setVolume(vol)
                track.write(b, 0, b.size)
                written += b.size / 4
                val head = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                val q = maxOf(0f, (written - head) * 1000f / rate)
                Store.queueRaw = Store.queueRaw * 0.9f + q * 0.1f
            }
        } finally {
            alive.set(false)
            try { s.close() } catch (_: Exception) {}
            try { track.stop() } catch (_: Exception) {}
            track.release()
            Fx.detachMic()
            Store.queueRaw = 0f
            Store.micLevelRaw = 0f
            Store.earLevelRaw = 0f
            Store.history = emptyList()
        }
    }
}
