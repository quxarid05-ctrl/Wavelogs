package com.pcphone.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt

/** One saved meme sound. The audio itself is stored as raw 48 kHz mono 16-bit in the app's private folder. */
class Clip(val id: String, val name: String, val key: Int, val ms: Int)

private class Voice(val id: String, val data: ShortArray) {
    @Volatile var pos = 0
}

/**
 * Meme soundboard.
 * Mic live -> the sound is mixed into the mic stream, so the PC hears it.
 * Otherwise -> it plays on the phone speaker / earbuds.
 */
object MemeBoard {
    const val RATE = 48000
    const val MAX_SEC = 60

    /** Keys that can be assigned (label, Windows virtual-key code). 0 = no key. Numpad only, games rarely use it. */
    val KEYS: List<Pair<String, Int>> = listOf(
        "None" to 0,
        "0" to 0x60, "1" to 0x61, "2" to 0x62, "3" to 0x63, "4" to 0x64,
        "5" to 0x65, "6" to 0x66, "7" to 0x67, "8" to 0x68, "9" to 0x69,
        "*" to 0x6A, "+" to 0x6B, "-" to 0x6D, "." to 0x6E, "/" to 0x6F
    )

    val clips = mutableStateListOf<Clip>()
    var vol by mutableFloatStateOf(100f)
    var playingId by mutableStateOf<String?>(null)
    var editId by mutableStateOf<String?>(null)
    var importing by mutableStateOf(false)

    /** Goes up whenever a key assignment changes, so the service can resend the list to the PC. */
    @Volatile var bindVer = 0

    private val lock = Any()
    private var voice: Voice? = null
    @Volatile private var gen = 0
    private var prefs: SharedPreferences? = null
    private lateinit var dir: File
    private val cache = HashMap<String, ShortArray>()

    fun init(c: Context) {
        if (prefs != null) return
        val app = c.applicationContext
        val p = app.getSharedPreferences("memes", Context.MODE_PRIVATE)
        prefs = p
        dir = File(app.filesDir, "memes").also { it.mkdirs() }
        vol = p.getFloat("vol", 100f)
        clips.clear()
        try {
            val a = JSONArray(p.getString("clips", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val id = o.getString("id")
                if (File(dir, "$id.pcm").exists()) {
                    clips.add(Clip(id, o.getString("name"), o.optInt("key", 0), o.optInt("ms", 0)))
                }
            }
        } catch (_: Exception) {
        }
        bindVer++
    }

    private fun save() {
        val a = JSONArray()
        for (c in clips.toList()) {
            a.put(JSONObject().put("id", c.id).put("name", c.name).put("key", c.key).put("ms", c.ms))
        }
        prefs?.edit()?.putString("clips", a.toString())?.apply()
    }

    fun saveVol() {
        prefs?.edit()?.putFloat("vol", vol)?.apply()
    }

    fun keyName(vk: Int): String {
        if (vk == 0) return "None"
        val l = KEYS.firstOrNull { it.second == vk }?.first ?: return "None"
        return "Num $l"
    }

    /** "id:vk,id:vk" for the PC. */
    fun binds(): String =
        clips.toList().filter { it.key != 0 }.joinToString(",") { "${it.id}:${it.key}" }

    /** Renames a sound and sets its PC key. Returns an error message when the key is already used. */
    fun update(id: String, name: String, key: Int): String? {
        if (key != 0) {
            val o = clips.firstOrNull { it.key == key && it.id != id }
            if (o != null) return "${keyName(key)} is already used by “${o.name}”"
        }
        val i = clips.indexOfFirst { it.id == id }
        if (i < 0) return null
        val c = clips[i]
        clips[i] = Clip(c.id, name.trim().ifEmpty { c.name }, key, c.ms)
        save()
        bindVer++
        return null
    }

    fun delete(id: String) {
        if (playingId == id) stop()
        clips.removeAll { it.id == id }
        synchronized(cache) { cache.remove(id) }
        try { File(dir, "$id.pcm").delete() } catch (_: Exception) {}
        save()
        bindVer++
    }

    // ------------------------------------------------------------------ import

    fun import(ctx: Context, uri: Uri) {
        if (importing) return
        importing = true
        val app = ctx.applicationContext
        Thread {
            try {
                val pcm = decode(app, uri)
                if (pcm.isEmpty()) throw IllegalStateException("empty")
                val id = "m" + System.currentTimeMillis()
                writePcm(File(dir, "$id.pcm"), pcm)
                clips.add(Clip(id, displayName(app, uri), 0, (pcm.size * 1000L / RATE).toInt()))
                save()
                editId = id          // open the name box right away
            } catch (_: Exception) {
                Store.toast("Couldn't read this audio file")
            }
            importing = false
        }.start()
    }

    private fun displayName(c: Context, uri: Uri): String {
        var n = ""
        try {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) n = it.getString(0) ?: ""
            }
        } catch (_: Exception) {
        }
        n = n.substringBeforeLast('.').trim()
        if (n.isEmpty()) n = "Sound " + (clips.size + 1)
        return n.take(24)
    }

    /** Any audio file -> 48 kHz mono 16-bit, at most [MAX_SEC] seconds. */
    private fun decode(ctx: Context, uri: Uri): ShortArray {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, uri, null)
            var track = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    track = i
                    fmt = f
                    break
                }
            }
            if (track < 0 || fmt == null) throw IllegalStateException("no audio track")
            ex.selectTrack(track)
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(fmt, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            var mono = ShortArray(rate * 8)
            var n = 0
            while (!outDone) {
                if (!inDone) {
                    val ib = c.dequeueInputBuffer(10_000)
                    if (ib >= 0) {
                        val buf = c.getInputBuffer(ib)!!
                        val sz = ex.readSampleData(buf, 0)
                        if (sz < 0) {
                            c.queueInputBuffer(ib, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            c.queueInputBuffer(ib, 0, sz, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val ob = c.dequeueOutputBuffer(info, 10_000)
                if (ob == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (ob >= 0) {
                    val out = c.getOutputBuffer(ob)!!
                    out.position(info.offset)
                    out.limit(info.offset + info.size)
                    val sb = out.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val frames = sb.remaining() / maxOf(ch, 1)
                    if (n + frames > mono.size) mono = mono.copyOf(maxOf(mono.size * 2, n + frames))
                    for (f in 0 until frames) {
                        var s = 0
                        for (k in 0 until ch) s += sb.get().toInt()
                        mono[n++] = (s / ch).toShort()
                    }
                    c.releaseOutputBuffer(ob, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                    if (n > rate * MAX_SEC) outDone = true
                }
            }
            if (n == 0) return ShortArray(0)
            val res: ShortArray
            if (rate == RATE) {
                res = mono.copyOf(n)
            } else {
                val outLen = (n.toLong() * RATE / rate).toInt()
                res = ShortArray(outLen)
                val ratio = rate.toDouble() / RATE
                for (i in 0 until outLen) {
                    val pos = i * ratio
                    val i0 = pos.toInt()
                    val fr = (pos - i0).toFloat()
                    val a = mono[min(i0, n - 1)].toInt()
                    val b = mono[min(i0 + 1, n - 1)].toInt()
                    res[i] = (a + (b - a) * fr).toInt().toShort()
                }
            }
            return if (res.size > RATE * MAX_SEC) res.copyOf(RATE * MAX_SEC) else res
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { ex.release() } catch (_: Exception) {}
        }
    }

    private fun writePcm(f: File, d: ShortArray) {
        val bb = ByteBuffer.allocate(d.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bb.asShortBuffer().put(d)
        f.writeBytes(bb.array())
    }

    private fun pcm(id: String): ShortArray? {
        synchronized(cache) { cache[id]?.let { return it } }
        val f = File(dir, "$id.pcm")
        if (!f.exists()) return null
        val b = f.readBytes()
        val s = ShortArray(b.size / 2)
        ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s)
        synchronized(cache) {
            if (cache.size >= 8) cache.clear()
            cache[id] = s
        }
        return s
    }

    // ------------------------------------------------------------------ playback

    /** Tap a sound: plays it, or stops it if it is already playing. */
    fun toggle(id: String) {
        if (playingId == id) stop() else play(id)
    }

    @Synchronized
    fun play(id: String) {
        val clip = clips.firstOrNull { it.id == id } ?: return
        val data = try { pcm(id) } catch (_: Exception) { null }
        if (data == null || data.isEmpty()) {
            Store.toast("Couldn't load “${clip.name}”")
            return
        }
        stop()
        playingId = id
        if (Store.conn == 2 && Store.micTransmit()) {
            synchronized(lock) { voice = Voice(id, data) }      // the mic thread mixes it into the PC stream
        } else {
            playLocal(data, id)
        }
    }

    @Synchronized
    fun stop() {
        synchronized(lock) { voice = null }
        gen++
        playingId = null
    }

    /** Called from the UI loop: if the mic stopped being live, a sound meant for the PC must not hang. */
    fun tick() {
        val v = synchronized(lock) { voice }
        if (v != null && !(Store.conn == 2 && Store.micTransmit())) stop()
    }

    /** Called by the mic thread for every block that goes to the PC. */
    fun mix(sb: ShortArray, n: Int) {
        val v = synchronized(lock) { voice } ?: return
        val g = vol / 100f
        var i = 0
        var p = v.pos
        val d = v.data
        while (i < n && p < d.size) {
            val s = sb[i] + (d[p] * g).toInt()
            sb[i] = (if (s > 32767) 32767 else if (s < -32768) -32768 else s).toShort()
            i++
            p++
        }
        v.pos = p
        if (p >= d.size) {
            synchronized(lock) { if (voice === v) voice = null }
            if (playingId == v.id) playingId = null
        }
    }

    private fun playLocal(data: ShortArray, id: String) {
        val my = ++gen
        Thread {
            var t: AudioTrack? = null
            try {
                val enc = AudioFormat.ENCODING_PCM_16BIT
                val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, enc)
                t = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder().setSampleRate(RATE).setEncoding(enc)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                    )
                    .setBufferSizeInBytes(maxOf(min * 2, 8192))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                t.setVolume((vol / 100f).coerceIn(0f, 1f))
                t.play()
                var off = 0
                while (off < data.size && gen == my) {
                    val w = t.write(data, off, min(4800, data.size - off))
                    if (w < 0) break
                    off += w
                }
                // let the last bit finish before the track is released
                val until = System.currentTimeMillis() + 1500
                while (gen == my && (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL) < off &&
                    System.currentTimeMillis() < until
                ) Thread.sleep(20)
            } catch (_: Exception) {
                Store.toast("Couldn't play this sound")
            }
            try { t?.stop() } catch (_: Exception) {}
            try { t?.release() } catch (_: Exception) {}
            if (gen == my && playingId == id) playingId = null
        }.start()
    }
}

// ====================================================================== UI

@Composable
fun MemeCard() {
    val p = P
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) MemeBoard.import(ctx, uri)
    }
    val toPc = Live.conn == 2 && Store.micTransmit()
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Ic.MUSIC, true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Meme sounds", 17, p.text, FontWeight.Bold)
                T(
                    if (toPc) "Mic is live: sounds play on your PC" else "Mic is off: sounds play on this phone",
                    12, p.sub
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            T("Volume", 13, p.sub, FontWeight.Medium)
            T("${MemeBoard.vol.roundToInt()}", 13, p.text, FontWeight.Bold, tnum = true)
        }
        RangeSlider(MemeBoard.vol, { MemeBoard.vol = it }, onDone = { MemeBoard.saveVol() })
        Spacer(Modifier.height(8.dp))
        if (MemeBoard.clips.isEmpty()) {
            T("No sounds yet. Add a short audio file (mp3, wav, m4a, ogg).", 12, p.faint)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in MemeBoard.clips.toList()) key(c.id) { ClipRow(c) }
            }
        }
        Spacer(Modifier.height(12.dp))
        PillButton(
            if (MemeBoard.importing) "Adding…" else "Add sound", Ic.PLUS,
            accent = true, enabled = !MemeBoard.importing
        ) { pick.launch(arrayOf("audio/*")) }
        Spacer(Modifier.height(8.dp))
        T("Tap a sound to play it. Edit it to set a name and a PC key.", 11, p.faint)
    }
}

@Composable
private fun ClipRow(c: Clip) {
    val p = P
    val on = MemeBoard.playingId == c.id
    val sec = c.ms / 1000f
    val sub = (if (sec < 10f) "%.1f s".format(sec) else "${sec.roundToInt()} s") +
        (if (c.key != 0) " · ${MemeBoard.keyName(c.key)}" else "")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (on) p.soft else p.chip)
            .tap(scaleTo = 0.98f) { MemeBoard.toggle(c.id) }
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconCircle(if (on) Ic.STOP else Ic.PLAY, on, 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            T(c.name, 15, p.text, FontWeight.SemiBold, maxLines = 1)
            T(sub, 11, p.sub)
        }
        Box(
            Modifier.size(42.dp).tap(scaleTo = 0.9f) { MemeBoard.editId = c.id },
            contentAlignment = Alignment.Center
        ) {
            Ico(Ic.EDIT, 18.dp, p.sub, 2.2f)
        }
    }
}

@Composable
fun MemeEditSheet() {
    val p = P
    val id = MemeBoard.editId
    val holder = remember { arrayOfNulls<String>(1) }
    if (id != null) holder[0] = id
    val shownId = holder[0]
    val clip = MemeBoard.clips.firstOrNull { it.id == shownId }
    Sheet(visible = id != null, onDismiss = { MemeBoard.editId = null }) {
        if (clip != null) {
            var name by remember(shownId) { mutableStateOf(clip.name) }
            var key by remember(shownId) { mutableIntStateOf(clip.key) }
            var confirm by remember(shownId) { mutableStateOf(false) }
            fun save() {
                val err = MemeBoard.update(clip.id, name, key)
                if (err != null) {
                    Store.toast(err)
                } else {
                    MemeBoard.editId = null
                }
            }
            Column(Modifier.imePadding()) {
                SheetTitle("Edit sound", "Name it and pick a PC key.") { MemeBoard.editId = null }
                Spacer(Modifier.height(14.dp))
                BasicTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(p.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.chip)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            if (name.isEmpty()) T("Sound name", 16, p.faint)
                            inner()
                        }
                    }
                )
                Spacer(Modifier.height(16.dp))
                T("Numpad key on PC", 13, p.sub, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                for (row in MemeBoard.KEYS.chunked(4)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((label, vk) in row) {
                            Chip(label, key == vk, Modifier.weight(1f)) { key = vk }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                T("Works while pcphone.py is running on the PC.", 11, p.faint)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(
                        if (confirm) "Tap again" else "Delete", Ic.TRASH, Modifier.weight(1f), danger = true
                    ) {
                        if (confirm) {
                            MemeBoard.delete(clip.id)
                            MemeBoard.editId = null
                        } else confirm = true
                    }
                    PillButton("Save", Ic.CHECK, Modifier.weight(1f), accent = true) { save() }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
