package com.pcphone.audio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max

/** What the screens show. Copied from the audio threads about 20 times a second. */
object Live {
    var conn by mutableIntStateOf(0)
    var earLevel by mutableFloatStateOf(0f)
    var micLevel by mutableFloatStateOf(0f)
    var history by mutableStateOf<List<LatPoint>>(emptyList())
    var autoStopLeft by mutableIntStateOf(-1)
    var connSince by mutableLongStateOf(0L)
    var testState by mutableIntStateOf(0)
    var testProgress by mutableFloatStateOf(0f)
    var testLevels by mutableStateOf<List<Float>>(emptyList())
    var testHas by mutableStateOf(false)
    var now by mutableLongStateOf(System.currentTimeMillis())
    var powerSave by mutableStateOf(false)

    fun pull() {
        val c = Store.conn
        if (c != conn) {
            conn = c
            connSince = if (c == 2) System.currentTimeMillis() else 0L
        }
        // levels rise at once and fall slowly, so the dots and the wave look smooth
        if (Ui.tab == 0) earLevel = max(Store.earLevelRaw, earLevel * 0.82f).let { if (it < 0.01f) 0f else it }
        if (Ui.tab <= 1) micLevel = max(Store.micLevelRaw, micLevel * 0.82f).let { if (it < 0.01f) 0f else it }
        val h = Store.history
        if (h !== history) history = h
        autoStopLeft = Store.autoStopLeft
        testState = Store.testState
        testProgress = Store.testProgress
        val tl = Store.testLevels
        if (tl !== testLevels) testLevels = tl
        testHas = Store.testHas
        val t = System.currentTimeMillis()
        if (t - now >= 1000L) now = t
    }
}

/** Which sheets and dialogs are open. */
object Ui {
    /** True after the first start-up animation, so switching tabs never replays it. */
    var introDone = false
    /** Page on screen: 0 home, 1 mic, 2 settings. Hidden pages skip their per-frame work. */
    @Volatile var tab = 0
    var eqOpen by mutableStateOf(false)
    var eqTarget by mutableIntStateOf(0)        // 0 earbuds, 1 microphone
    var calOpen by mutableStateOf(false)
    var voiceOpen by mutableStateOf(false)
    var sourceOpen by mutableStateOf(false)
    var stopOpen by mutableStateOf(false)
    var saveOpen by mutableStateOf(false)
    var resetOpen by mutableStateOf(false)
    var deleteId by mutableStateOf<String?>(null)
    var deleteName by mutableStateOf("")

    fun anyOpen() = MemeBoard.editId != null || eqOpen || calOpen || voiceOpen || sourceOpen || stopOpen || saveOpen || resetOpen || deleteId != null

    /** Closes the top-most sheet or dialog. Returns false if nothing was open. */
    fun closeTop(): Boolean {
        when {
            MemeBoard.editId != null -> MemeBoard.editId = null
            deleteId != null -> deleteId = null
            saveOpen -> saveOpen = false
            resetOpen -> resetOpen = false
            calOpen -> calOpen = false
            voiceOpen -> voiceOpen = false
            sourceOpen -> sourceOpen = false
            stopOpen -> stopOpen = false
            eqOpen -> eqOpen = false
            else -> return false
        }
        return true
    }

    fun openEq(target: Int) {
        eqTarget = target
        eqOpen = true
    }
}
