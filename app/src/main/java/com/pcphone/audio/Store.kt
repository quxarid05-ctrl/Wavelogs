package com.pcphone.audio

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** One point of the latency graph, in milliseconds. */
class LatPoint(val measured: Float, val estimated: Float)

/** Plain values of an equalizer (used by presets). */
class EqVals(val bass: Float, val steps: Float, val voice: Float, val loud: Float, val bands: List<Float>) {
    fun same(o: EqVals): Boolean =
        abs1(bass, o.bass) && abs1(steps, o.steps) && abs1(voice, o.voice) && abs1(loud, o.loud) &&
            bands.size == o.bands.size && bands.indices.all { abs1(bands[it], o.bands[it]) }

    private fun abs1(a: Float, b: Float) = kotlin.math.abs(a - b) < 0.01f
}

class Preset(val id: String, val name: String, val v: EqVals)

/** Equalizer state. Simple sliders: 0..100 (50 = neutral). Bands: -12..+12 dB. */
class Eq(val key: String) {
    var advanced by mutableStateOf(false)
    var bass by mutableFloatStateOf(50f)
    var steps by mutableFloatStateOf(50f)
    var voice by mutableFloatStateOf(50f)
    var loud by mutableFloatStateOf(50f)
    val bands = mutableStateListOf(0f, 0f, 0f, 0f, 0f)

    fun vals() = EqVals(bass, steps, voice, loud, bands.toList())

    fun set(v: EqVals) {
        bass = v.bass; steps = v.steps; voice = v.voice; loud = v.loud
        for (i in 0..4) bands[i] = v.bands[i]
    }

    fun snap() = EqSnap(bass, steps, voice, loud, bands.toFloatArray())

    fun encode(): String = listOf(bass, steps, voice, loud).plus(bands).joinToString(",")

    fun decode(s: String?) {
        val v = (s ?: "").split(",").mapNotNull { it.toFloatOrNull() }
        if (v.size == 9) {
            bass = v[0]; steps = v[1]; voice = v[2]; loud = v[3]
            for (i in 0..4) bands[i] = v[4 + i]
        }
    }
}

object Store {
    val BAND_LABELS = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    val SRC_LABELS = listOf("Normal", "Voice call", "Voice recognition", "Camcorder", "Raw")
    val SRC_HINTS = listOf(
        "Best for most phones", "Phone-call processing", "Clean, little processing",
        "Uses the rear mic", "No processing at all"
    )
    val STOP_OPTIONS = listOf(5, 15, 30, 0)   // minutes, 0 = off

    val BUILT_IN = listOf(
        Preset("flat", "Flat", EqVals(50f, 50f, 50f, 50f, listOf(0f, 0f, 0f, 0f, 0f))),
        Preset("bass", "Bass boost", EqVals(85f, 45f, 50f, 60f, listOf(9f, 5f, 0f, -1f, 1f))),
        Preset("voice", "Clear voice", EqVals(40f, 50f, 85f, 55f, listOf(-3f, -1f, 5f, 6f, 2f))),
        Preset("steps", "Footsteps", EqVals(35f, 90f, 55f, 65f, listOf(-4f, -2f, 2f, 7f, 5f))),
    )

    // ---- engine outputs (written by audio threads, polled by the UI) ----
    @Volatile var conn = 0              // 0 stopped, 1 waiting, 2 connected
    @Volatile var pingRaw = 0f
    @Volatile var queueRaw = 0f
    @Volatile var history: List<LatPoint> = emptyList()
    @Volatile var micLevelRaw = 0f
    @Volatile var earLevelRaw = 0f
    @Volatile var micVer = 0
    @Volatile var autoStopLeft = -1     // seconds, -1 = not counting
    @Volatile var testState = 0         // 0 idle, 1 recording, 2 playing
    @Volatile var testProgress = 0f
    @Volatile var testLevels: List<Float> = emptyList()
    @Volatile var testHas = false

    // ---- one-shot messages ----
    var toastMsg by mutableStateOf<String?>(null)
    var toastTick by mutableIntStateOf(0)

    fun toast(m: String) {
        toastMsg = m
        toastTick++
    }

    // ---- settings (Compose state, saved on the device) ----
    var earOn by mutableStateOf(true)
    var earVol by mutableFloatStateOf(100f)
    var micOn by mutableStateOf(true)
    var micGain by mutableFloatStateOf(100f)
    var muted by mutableStateOf(true)          // not saved: the mic is muted at every app start
    var holding by mutableStateOf(false)       // not saved
    var micMode by mutableIntStateOf(1)        // 0 hold, 1 toggle
    var micSrc by mutableIntStateOf(0)
    var noiseSup by mutableStateOf(true)
    var agc by mutableStateOf(false)
    var gate by mutableFloatStateOf(20f)
    var monitorOn by mutableStateOf(false)
    var monitorVol by mutableFloatStateOf(40f)
    var latMode by mutableIntStateOf(0)        // 0 low, 1 balanced, 2 safe
    var levelDots by mutableStateOf(true)
    var calib by mutableFloatStateOf(0f)
    var autoStopMin by mutableIntStateOf(15)
    var soundOnConnect by mutableStateOf(true)
    var notifButtons by mutableStateOf(true)
    var keepScreen by mutableStateOf(false)
    var theme by mutableIntStateOf(0)          // 0 light, 1 dark, 2 auto
    var graphWin by mutableIntStateOf(60)

    val earEq = Eq("ear")
    val micEq = Eq("mic")
    val earPresets = mutableStateListOf<Preset>()
    val micPresets = mutableStateListOf<Preset>()

    private var prefs: SharedPreferences? = null

    // ---- mic state helpers ----
    /** Mic is switched on and not muted. In hold mode the mic stays open (ready), but nothing is sent. */
    fun micArmed() = micOn && !muted

    /** Audio is really being sent to the PC. */
    fun micTransmit() = micArmed() && (micMode == 1 || holding)

    fun micLive() = conn == 2 && micTransmit()

    fun micTap() {
        if (micTransmit()) muted = true else { micOn = true; muted = false }
    }

    fun holdDown() {
        micOn = true; muted = false; holding = true
    }

    fun holdUp() {
        holding = false
    }

    // ---- persistence ----
    fun init(c: Context) {
        if (prefs != null) return
        val p = c.applicationContext.getSharedPreferences("linkaudio", Context.MODE_PRIVATE)
        prefs = p
        MemeBoard.init(c)
        earOn = p.getBoolean("earOn", true)
        earVol = p.getFloat("earVol", 100f)
        micOn = p.getBoolean("micOn", true)
        micGain = p.getFloat("micGain", 100f)
        micMode = p.getInt("micMode", 1)
        micSrc = p.getInt("src", 0).coerceIn(0, 4)
        noiseSup = p.getBoolean("ns", true)
        agc = p.getBoolean("agc", false)
        gate = p.getFloat("gate", 20f)
        monitorOn = p.getBoolean("monOn", false)
        monitorVol = p.getFloat("monVol", 40f)
        latMode = p.getInt("latMode2", 0).coerceIn(0, 2)
        levelDots = p.getBoolean("dots", true)
        calib = p.getFloat("calib", 0f)
        autoStopMin = p.getInt("autoStop", 15)
        soundOnConnect = p.getBoolean("snd", true)
        notifButtons = p.getBoolean("notifBtn", true)
        keepScreen = p.getBoolean("keepOn", false)
        theme = p.getInt("theme", 0).coerceIn(0, 2)
        graphWin = if (p.getInt("graphWin", 60) == 30) 30 else 60
        for (e in listOf(earEq, micEq)) {
            e.decode(p.getString("eq_" + e.key, null))
            e.advanced = p.getBoolean("adv_" + e.key, false)
        }
        loadPresets(earPresets, p.getString("pre_ear", null))
        loadPresets(micPresets, p.getString("pre_mic", null))
        micVer++
    }

    private fun loadPresets(into: MutableList<Preset>, json: String?) {
        into.clear()
        if (json.isNullOrEmpty()) return
        try {
            val a = JSONArray(json)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val v = o.getString("v").split(",").mapNotNull { it.toFloatOrNull() }
                if (v.size == 9) {
                    into.add(Preset(o.getString("id"), o.getString("name"), EqVals(v[0], v[1], v[2], v[3], v.subList(4, 9))))
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun presetsJson(l: List<Preset>): String {
        val a = JSONArray()
        for (p in l) {
            val o = JSONObject()
            o.put("id", p.id)
            o.put("name", p.name)
            o.put("v", listOf(p.v.bass, p.v.steps, p.v.voice, p.v.loud).plus(p.v.bands).joinToString(","))
            a.put(o)
        }
        return a.toString()
    }

    /** Saves everything to the device. */
    fun save() {
        val ed = prefs?.edit() ?: return
        ed.putBoolean("earOn", earOn).putFloat("earVol", earVol)
        ed.putBoolean("micOn", micOn).putFloat("micGain", micGain)
        ed.putInt("micMode", micMode).putInt("src", micSrc)
        ed.putBoolean("ns", noiseSup).putBoolean("agc", agc).putFloat("gate", gate)
        ed.putBoolean("monOn", monitorOn).putFloat("monVol", monitorVol)
        ed.putInt("latMode2", latMode).putFloat("calib", calib).putBoolean("dots", levelDots)
        ed.putInt("autoStop", autoStopMin).putBoolean("snd", soundOnConnect)
        ed.putBoolean("notifBtn", notifButtons).putBoolean("keepOn", keepScreen)
        ed.putInt("theme", theme).putInt("graphWin", graphWin)
        for (e in listOf(earEq, micEq)) {
            ed.putString("eq_" + e.key, e.encode())
            ed.putBoolean("adv_" + e.key, e.advanced)
        }
        ed.putString("pre_ear", presetsJson(earPresets))
        ed.putString("pre_mic", presetsJson(micPresets))
        ed.apply()
    }

    /** Call after any change to an equalizer: the audio threads rebuild their filters and the values are saved. */
    fun eqChanged() {
        micVer++
        save()
    }

    /** Call after any change to a mic/ear setting that the audio code reads. */
    fun settingsChanged() {
        Fx.applyMic()
        save()
    }

    fun eqOf(target: Int) = if (target == 0) earEq else micEq
    fun presetsOf(target: Int) = if (target == 0) earPresets else micPresets

    fun applyPreset(target: Int, v: EqVals) {
        eqOf(target).set(v)
        eqChanged()
    }

    fun addPreset(target: Int, name: String) {
        presetsOf(target).add(Preset("c" + System.currentTimeMillis(), name, eqOf(target).vals()))
        save()
    }

    fun deletePreset(target: Int, id: String) {
        presetsOf(target).removeAll { it.id == id }
        save()
    }

    /** Name of the preset that matches the current equalizer, or "Custom". */
    fun eqLabel(target: Int): String {
        val cur = eqOf(target).vals()
        for (p in BUILT_IN) if (cur.same(p.v)) return p.name
        for (p in presetsOf(target)) if (cur.same(p.v)) return p.name
        return "Custom"
    }

    /** Puts every setting back to its default. Saved custom presets are kept. */
    fun resetAll() {
        earOn = true; earVol = 100f; micOn = true; micGain = 100f
        muted = true; holding = false
        micMode = 1; micSrc = 0; noiseSup = true; agc = false; gate = 20f
        monitorOn = false; monitorVol = 40f
        latMode = 0; levelDots = true; calib = 0f; autoStopMin = 15
        soundOnConnect = true; notifButtons = true; keepScreen = false
        theme = 0; graphWin = 60
        earEq.set(BUILT_IN[0].v); micEq.set(BUILT_IN[0].v)
        earEq.advanced = false; micEq.advanced = false
        micVer++
        Fx.applyMic()
        save()
    }
}
