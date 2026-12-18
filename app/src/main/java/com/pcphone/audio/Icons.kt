package com.pcphone.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Icon names. Paths are 24x24, outline style. A path starting with "F:" is filled. */
object Ic {
    const val HOME = "home"
    const val MIC = "mic"
    const val MIC_OFF = "micoff"
    const val HEADPHONES = "headphones"
    const val SLIDERS = "sliders"
    const val SETTINGS = "settings"
    const val PLAY = "play"
    const val STOP = "stop"
    const val CLOCK = "clock"
    const val CHEVRON = "chevron"
    const val MINUS = "minus"
    const val PLUS = "plus"
    const val CHECK = "check"
    const val CLOSE = "close"
    const val RESET = "reset"
    const val SAVE = "save"
    const val TRASH = "trash"
    const val VOLUME = "volume"
    const val BASS = "bass"
    const val STEPS = "steps"
    const val VOICE = "voice"
    const val SHIELD = "shield"
    const val GAUGE = "gauge"
    const val BELL = "bell"
    const val PHONE = "phone"
    const val SUN = "sun"
    const val ACTIVITY = "activity"
    const val INFO = "info"
    const val WAVE = "wave"
    const val TIMER = "timer"
    const val LIST = "list"
    const val FILTER = "filter"
    const val DOTS = "dots"
    const val MUSIC = "music"
    const val EDIT = "edit"

    val data: Map<String, List<String>> = mapOf(
        HOME to listOf("M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", "M9 22V12h6v10"),
        MIC to listOf(
            "M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3z",
            "M19 10v2a7 7 0 0 1-14 0v-2",
            "M12 19v3"
        ),
        MIC_OFF to listOf(
            "M2 2l20 20",
            "M18.89 13.23A7.12 7.12 0 0 0 19 12v-2",
            "M5 10v2a7 7 0 0 0 12 5",
            "M15 9.34V5a3 3 0 0 0-5.68-1.33",
            "M9 9v3a3 3 0 0 0 5.12 2.12",
            "M12 19v3"
        ),
        HEADPHONES to listOf(
            "M3 18v-6a9 9 0 0 1 18 0v6",
            "M21 19a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3z",
            "M3 19a2 2 0 0 0 2 2h1a2 2 0 0 0 2-2v-3a2 2 0 0 0-2-2H3z"
        ),
        SLIDERS to listOf(
            "M4 21v-7", "M4 10V3", "M12 21v-9", "M12 8V3", "M20 21v-5", "M20 12V3",
            "M1 14h6", "M9 8h6", "M17 16h6"
        ),
        SETTINGS to listOf(
            "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z",
            "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1z"
        ),
        PLAY to listOf("F:M7 4.5v15a1 1 0 0 0 1.5.86l12-7.5a1 1 0 0 0 0-1.72l-12-7.5A1 1 0 0 0 7 4.5z"),
        STOP to listOf("F:M8 5.5h8a2.5 2.5 0 0 1 2.5 2.5v8a2.5 2.5 0 0 1-2.5 2.5H8A2.5 2.5 0 0 1 5.5 16V8A2.5 2.5 0 0 1 8 5.5z"),
        CLOCK to listOf("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 7v5l3 3"),
        CHEVRON to listOf("M9 18l6-6-6-6"),
        MINUS to listOf("M5 12h14"),
        PLUS to listOf("M12 5v14", "M5 12h14"),
        CHECK to listOf("M20 6L9 17l-5-5"),
        CLOSE to listOf("M18 6L6 18", "M6 6l12 12"),
        RESET to listOf("M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5"),
        SAVE to listOf(
            "M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2z",
            "M17 21v-8H7v8", "M7 3v5h8"
        ),
        TRASH to listOf(
            "M3 6h18", "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6", "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
            "M10 11v6", "M14 11v6"
        ),
        VOLUME to listOf(
            "M11 5L6 9H2v6h4l5 4V5z",
            "M19.07 4.93a10 10 0 0 1 0 14.14",
            "M15.54 8.46a5 5 0 0 1 0 7.07"
        ),
        BASS to listOf("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z"),
        STEPS to listOf(
            "M8 3a2.6 3.6 0 1 0 0 7.2a2.6 3.6 0 1 0 0-7.2z",
            "M8 12.5v1.2",
            "M16 12.8a2.6 3.6 0 1 0 0 7.2a2.6 3.6 0 1 0 0-7.2z",
            "M16 22.2v-.4"
        ),
        VOICE to listOf(
            "M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7a8.4 8.4 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8z"
        ),
        SHIELD to listOf("M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z", "M9 12l2 2 4-4"),
        GAUGE to listOf("M12 14l4-4", "M3.34 19a10 10 0 1 1 17.32 0"),
        BELL to listOf("M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9", "M13.73 21a2 2 0 0 1-3.46 0"),
        PHONE to listOf("M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z", "M12 18h.01"),
        SUN to listOf(
            "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z",
            "M12 1v2", "M12 21v2", "M4.22 4.22l1.42 1.42", "M18.36 18.36l1.42 1.42",
            "M1 12h2", "M21 12h2", "M4.22 19.78l1.42-1.42", "M18.36 5.64l1.42-1.42"
        ),
        ACTIVITY to listOf("M22 12h-4l-3 9L9 3l-3 9H2"),
        INFO to listOf("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 16v-4", "M12 8h.01"),
        WAVE to listOf("M2 12h2l2-6 3 12 3-14 3 16 3-10 2 4h3"),
        TIMER to listOf("M10 2h4", "M12 14l3-3", "M12 5a8 8 0 1 0 0 16a8 8 0 1 0 0-16z"),
        FILTER to listOf("M22 3H2l8 9.46V19l4 2v-8.54L22 3z"),
        DOTS to listOf("M4 12h.01", "M9 12h.01", "M14 12h.01", "M19 12h.01", "M6.5 6h.01", "M11.5 6h.01", "M16.5 6h.01", "M6.5 18h.01", "M11.5 18h.01", "M16.5 18h.01"),
        MUSIC to listOf("M9 18V5l12-2v13", "M6 15a3 3 0 1 0 0 6a3 3 0 1 0 0-6z", "M18 13a3 3 0 1 0 0 6a3 3 0 1 0 0-6z"),
        EDIT to listOf("M12 20h9", "M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"),
        LIST to listOf("M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01"),
    )

    private val cache = HashMap<String, List<Pair<Path, Boolean>>>()

    fun paths(name: String): List<Pair<Path, Boolean>> = cache.getOrPut(name) {
        (data[name] ?: emptyList()).map { raw ->
            val fill = raw.startsWith("F:")
            val d = if (fill) raw.substring(2) else raw
            Pair(PathParser().parsePathString(d).toPath(), fill)
        }
    }
}

@Composable
fun Ico(name: String, dp: Dp = 20.dp, color: Color = P.text, width: Float = 2f) {
    val paths = remember(name) { Ic.paths(name) }
    Canvas(Modifier.size(dp)) {
        val s = this.size.width / 24f
        scale(s, s, pivot = Offset.Zero) {
            for ((path, fill) in paths) {
                if (fill) drawPath(path, color)
                else drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
