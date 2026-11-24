package com.pcphone.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** One filter description. */
class Spec(val type: Int, val f: Double, val db: Double, val q: Double) {
    companion object {
        const val PEAK = 0
        const val LOW_SHELF = 1
        const val HIGH_SHELF = 2
        const val HIGH_PASS = 3
    }
}

class Biquad {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0

    private fun set(nb0: Double, nb1: Double, nb2: Double, a0: Double, na1: Double, na2: Double): Biquad {
        b0 = nb0 / a0; b1 = nb1 / a0; b2 = nb2 / a0
        a1 = na1 / a0; a2 = na2 / a0
        return this
    }

    /** Sets the coefficients only. The running state is kept, so sliders move without clicks. */
    fun configure(s: Spec, fs: Double): Biquad {
        val w = 2 * PI * s.f / fs
        val c = cos(w)
        val sn = sin(w)
        return when (s.type) {
            Spec.PEAK -> {
                val a = 10.0.pow(s.db / 40.0)
                val al = sn / (2 * s.q)
                set(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
            }
            Spec.LOW_SHELF -> {
                val a = 10.0.pow(s.db / 40.0)
                val sa = 2 * sqrt(a) * (sn / 2 * sqrt(2.0))
                set(
                    a * ((a + 1) - (a - 1) * c + sa), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - sa),
                    (a + 1) + (a - 1) * c + sa, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - sa
                )
            }
            Spec.HIGH_SHELF -> {
                val a = 10.0.pow(s.db / 40.0)
                val sa = 2 * sqrt(a) * (sn / 2 * sqrt(2.0))
                set(
                    a * ((a + 1) + (a - 1) * c + sa), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - sa),
                    (a + 1) - (a - 1) * c + sa, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - sa
                )
            }
            else -> {
                val al = sn / (2 * s.q)
                set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al)
            }
        }
    }

    fun process(x: Float): Float {
        val xd = x.toDouble()
        val y = b0 * xd + z1
        z1 = b1 * xd - a1 * y + z2
        z2 = b2 * xd - a2 * y
        return y.toFloat()
    }

    /** Magnitude of this filter at frequency f, in dB. */
    fun magDb(f: Double, fs: Double): Double {
        val w = 2 * PI * f / fs
        val c1 = cos(w); val s1 = sin(w)
        val c2 = cos(2 * w); val s2 = sin(2 * w)
        val nr = b0 + b1 * c1 + b2 * c2
        val ni = -(b1 * s1 + b2 * s2)
        val dr = 1.0 + a1 * c1 + a2 * c2
        val di = -(a1 * s1 + a2 * s2)
        val num = nr * nr + ni * ni
        val den = dr * dr + di * di
        return 10.0 * log10(max(num / max(den, 1e-20), 1e-20))
    }
}

/** A snapshot of an equalizer: four simple sliders (0..100, 50 = neutral) and five bands in dB. */
class EqSnap(val bass: Float, val steps: Float, val voice: Float, val loud: Float, val bands: FloatArray) {
    fun isFlat(): Boolean =
        abs(bass - 50f) < 1f && abs(steps - 50f) < 1f && abs(voice - 50f) < 1f && abs(loud - 50f) < 1f &&
            bands.all { abs(it) < 0.05f }
}

object EqMath {
    val BAND_HZ = doubleArrayOf(60.0, 230.0, 910.0, 3600.0, 14000.0)
    const val FS = 48000.0

    /** Always 12 filters, so the structure never changes while a slider moves. */
    fun specs(e: EqSnap): List<Spec> {
        val l = ArrayList<Spec>(12)
        for (i in 0..4) l.add(Spec(Spec.PEAK, BAND_HZ[i], e.bands[i].toDouble(), 1.0))
        val bass = (e.bass - 50.0) / 50.0 * 9.0
        l.add(Spec(Spec.LOW_SHELF, 120.0, bass, 0.7))
        val st = (e.steps - 50.0) / 50.0 * 8.0
        l.add(Spec(Spec.PEAK, 3500.0, st, 0.9))
        l.add(Spec(Spec.PEAK, 1500.0, st * 0.35, 0.9))
        val vo = (e.voice - 50.0) / 50.0 * 7.0
        l.add(Spec(Spec.PEAK, 2500.0, vo, 0.9))
        l.add(Spec(Spec.PEAK, 1000.0, vo * 0.6, 0.9))
        val lo = (e.loud - 50.0) / 50.0 * 5.0
        l.add(Spec(Spec.LOW_SHELF, 100.0, lo, 0.7))
        l.add(Spec(Spec.HIGH_SHELF, 8000.0, lo * 0.7, 0.7))
        return l
    }

    /** Combined response of all filters at f (Hz), in dB. Used for drawing the curve and for headroom. */
    fun responseDb(specs: List<Spec>, f: Double): Double {
        var db = 0.0
        val b = Biquad()
        for (s in specs) db += b.configure(s, FS).magDb(f, FS)
        return db
    }

    fun responseDb(e: EqSnap, f: Double): Double = responseDb(specs(e), f)

    /** Output gain in dB: headroom for boosts plus the loudness slider. */
    fun gainDb(e: EqSnap, specs: List<Spec>): Double {
        var peak = 0.0
        for (i in 0 until 40) {
            val f = 20.0 * 1000.0.pow(i / 39.0)
            peak = max(peak, responseDb(specs, f))
        }
        val head = -0.6 * peak
        val loud = (e.loud - 50.0) / 50.0 * 4.0
        return head + loud
    }
}

/** Filter bank for one equalizer, one set of filter states per channel. */
class EqChain(private val fs: Double, channels: Int) {
    private val chain = Array(channels) { Array(12) { Biquad() } }
    var gain = 1f
    var bypass = true

    fun update(e: EqSnap) {
        val specs = EqMath.specs(e)
        bypass = e.isFlat()
        gain = if (bypass) 1f else 10.0.pow(EqMath.gainDb(e, specs) / 20.0).toFloat()
        for (c in chain) for (i in 0 until 12) c[i].configure(specs[i], fs)
    }

    fun process(ch: Int, x: Float): Float {
        var y = x
        for (b in chain[ch]) y = b.process(y)
        return y
    }
}

fun levelFromRms(rms: Float): Float {
    val db = 20f * log10(max(rms, 1e-5f))
    return ((db + 60f) / 60f).coerceIn(0f, 1f)
}

/** Phone mic chain: high-pass -> EQ -> noise gate -> gain -> clip. The caller decides when to send. */
class MicDsp(private val fs: Double) {
    private val hp = Biquad().configure(Spec(Spec.HIGH_PASS, 90.0, 0.0, 0.707), fs)
    private val eq = EqChain(fs, 1)
    private var ver = -1
    private var gateGain = 1f
    private var gateOpen = true
    private val tmp = FloatArray(2048)

    fun process(buf: ShortArray, n: Int) {
        if (ver != Store.micVer) {
            ver = Store.micVer
            eq.update(Store.micEq.snap())
        }
        val useHp = Store.noiseSup
        val gain = Store.micGain / 100f * eq.gain
        var sumIn = 0.0
        val cnt = if (n > tmp.size) tmp.size else n
        for (i in 0 until cnt) {
            var x = buf[i] / 32768f
            if (useHp) x = hp.process(x)
            sumIn += (x * x).toDouble()
            if (!eq.bypass) x = eq.process(0, x)
            tmp[i] = x
        }
        val rmsIn = sqrt(sumIn / cnt).toFloat()
        val g = Store.gate
        val thr = 0.0015f * 30f.pow(g / 100f)
        if (g > 0f) {
            gateOpen = if (gateOpen) rmsIn > thr * 0.7f else rmsIn > thr
        } else gateOpen = true
        val target = if (gateOpen) 1f else 0f
        val g0 = gateGain
        gateGain += (target - gateGain) * (if (gateOpen) 0.6f else 0.15f)
        val g1 = gateGain
        var sumOut = 0.0
        for (i in 0 until cnt) {
            val gg = g0 + (g1 - g0) * i / cnt
            var y = tmp[i] * gain * gg
            if (y > 1f) y = 1f else if (y < -1f) y = -1f
            sumOut += (y * y).toDouble()
            buf[i] = (y * 32767f).toInt().toShort()
        }
        Store.micLevelRaw = levelFromRms(sqrt(sumOut / cnt).toFloat())
    }
}

/** Software EQ for the PC -> earbuds audio (stereo 16-bit little-endian). Works on every phone. */
class EarDsp(private val fs: Double) {
    private val eq = EqChain(fs, 2)
    private var ver = -1

    private fun soft(x: Float): Float {
        val a = abs(x)
        if (a <= 0.9f) return x
        val y = 0.9f + 0.1f * tanh((a - 0.9f) / 0.1f)
        return if (x < 0f) -y else y
    }

    /** RMS of a stereo 16-bit buffer, 0..1. */
    fun rms(b: ByteArray, n: Int): Float {
        var sum = 0.0
        var cnt = 0
        var i = 0
        while (i + 1 < n) {
            val v = ((b[i].toInt() and 0xFF) or (b[i + 1].toInt() shl 8)) / 32768f
            sum += (v * v).toDouble()
            cnt++
            i += 2
        }
        return if (cnt == 0) 0f else sqrt(sum / cnt).toFloat()
    }

    fun process(b: ByteArray, n: Int) {
        if (ver != Store.micVer) {
            ver = Store.micVer
            eq.update(Store.earEq.snap())
        }
        if (eq.bypass) return
        val gain = eq.gain
        var i = 0
        while (i + 3 < n) {
            var l = ((b[i].toInt() and 0xFF) or (b[i + 1].toInt() shl 8)) / 32768f
            var r = ((b[i + 2].toInt() and 0xFF) or (b[i + 3].toInt() shl 8)) / 32768f
            l = soft(eq.process(0, l) * gain)
            r = soft(eq.process(1, r) * gain)
            val li = (l * 32767f).toInt()
            val ri = (r * 32767f).toInt()
            b[i] = (li and 0xFF).toByte()
            b[i + 1] = (li shr 8).toByte()
            b[i + 2] = (ri and 0xFF).toByte()
            b[i + 3] = (ri shr 8).toByte()
            i += 4
        }
    }
}
