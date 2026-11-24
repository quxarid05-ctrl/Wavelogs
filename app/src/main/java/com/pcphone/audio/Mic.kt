package com.pcphone.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder

object Mic {
    private val SRC = intArrayOf(
        MediaRecorder.AudioSource.MIC,
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        MediaRecorder.AudioSource.CAMCORDER,
        MediaRecorder.AudioSource.UNPROCESSED
    )

    @SuppressLint("MissingPermission")
    fun open(idx: Int): AudioRecord {
        val enc = AudioFormat.ENCODING_PCM_16BIT
        val buf = maxOf(AudioRecord.getMinBufferSize(48000, AudioFormat.CHANNEL_IN_MONO, enc), 4096)
        var r: AudioRecord? = try {
            AudioRecord(SRC[idx.coerceIn(0, 4)], 48000, AudioFormat.CHANNEL_IN_MONO, enc, buf)
        } catch (_: Exception) {
            null
        }
        if (r != null && r.state != AudioRecord.STATE_INITIALIZED) {
            try { r.release() } catch (_: Exception) {}
            r = null
        }
        val rec: AudioRecord = r ?: AudioRecord(MediaRecorder.AudioSource.MIC, 48000, AudioFormat.CHANNEL_IN_MONO, enc, buf)
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            try { rec.release() } catch (_: Exception) {}
            throw IllegalStateException("Mic could not be opened")
        }
        Fx.attachMic(rec.audioSessionId)
        rec.startRecording()
        return rec
    }

    fun close(r: AudioRecord) {
        try { r.stop() } catch (_: Exception) {}
        try { r.release() } catch (_: Exception) {}
        Fx.detachMic()
    }
}

/** Records 5 s on the phone with the chosen source and settings, then plays it back. */
object MicTest {
    private const val RATE = 48000
    private const val SECONDS = 5

    fun start() {
        if (Store.testState != 0) return
        Store.testState = 1
        Store.testProgress = 0f
        Store.testLevels = emptyList()
        Thread {
            try {
                val total = RATE * SECONDS
                val data = ShortArray(total)
                val dsp = MicDsp(48000.0)
                val tmp = ShortArray(480)
                val rec = Mic.open(Store.micSrc)
                var off = 0
                val levels = ArrayList<Float>()
                var nextLevelAt = 0
                try {
                    while (off < total) {
                        val n = rec.read(tmp, 0, 480)
                        if (n <= 0) break
                        dsp.process(tmp, n)
                        for (i in 0 until n) if (off + i < total) data[off + i] = tmp[i]
                        off += n
                        if (off >= nextLevelAt) {
                            levels.add(Store.micLevelRaw)
                            nextLevelAt += RATE / 8
                            Store.testLevels = ArrayList(levels)
                        }
                        Store.testProgress = (off.toFloat() / total).coerceIn(0f, 1f)
                    }
                } finally {
                    Mic.close(rec)
                }
                Store.micLevelRaw = 0f
                Store.testHas = levels.isNotEmpty()
                Store.testProgress = 0f
                Store.testState = 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder().setSampleRate(RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                    )
                    .setBufferSizeInBytes(total * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                try {
                    track.write(data, 0, total)
                    track.play()
                    val t0 = System.currentTimeMillis()
                    while (true) {
                        val el = System.currentTimeMillis() - t0
                        Store.testProgress = (el / (SECONDS * 1000f)).coerceIn(0f, 1f)
                        if (el >= SECONDS * 1000L + 200L) break
                        Thread.sleep(60)
                    }
                    track.stop()
                } finally {
                    track.release()
                }
            } catch (_: Exception) {
                Store.toast("Mic test failed. Allow the microphone and try again.")
            }
            Store.testProgress = 0f
            Store.testState = 0
        }.start()
    }
}
