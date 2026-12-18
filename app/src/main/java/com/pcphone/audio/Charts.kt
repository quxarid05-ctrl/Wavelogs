package com.pcphone.audio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** Catmull-Rom spline through the points, as a cubic Bezier path. */
private fun smooth(path: Path, pts: List<Offset>) {
    if (pts.isEmpty()) return
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 0 until pts.size - 1) {
        val p0 = pts.getOrElse(i - 1) { pts[i] }
        val p1 = pts[i]
        val p2 = pts[i + 1]
        val p3 = pts.getOrElse(i + 2) { p2 }
        path.cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y
        )
    }
}


/** Same Catmull-Rom spline as [smooth], but sampled into a polyline (x always increases). */
private fun sampleSmooth(pts: List<Offset>, per: Int): List<Offset> {
    val out = ArrayList<Offset>(pts.size * per + 1)
    if (pts.isEmpty()) return out
    out.add(pts[0])
    for (i in 0 until pts.size - 1) {
        val p0 = pts.getOrElse(i - 1) { pts[i] }
        val p1 = pts[i]
        val p2 = pts[i + 1]
        val p3 = pts.getOrElse(i + 2) { p2 }
        val c1x = p1.x + (p2.x - p0.x) / 6f
        val c1y = p1.y + (p2.y - p0.y) / 6f
        val c2x = p2.x - (p3.x - p1.x) / 6f
        val c2y = p2.y - (p3.y - p1.y) / 6f
        for (k in 1..per) {
            val t = k / per.toFloat()
            val u = 1f - t
            val a = u * u * u
            val b = 3f * u * u * t
            val c = 3f * u * t * t
            val d = t * t * t
            out.add(Offset(a * p1.x + b * c1x + c * c2x + d * p2.x, a * p1.y + b * c1y + c * c2y + d * p2.y))
        }
    }
    return out
}

/**
 * Dashed path whose dashes are pinned to the data (not to the start of the path),
 * so they scroll left together with the graph and never jump when the oldest point drops off.
 */
private fun dashedPath(samples: List<Offset>, anchor: Float, dash: Float, gap: Float): Path {
    val path = Path()
    val period = dash + gap
    var drawing = false
    for (i in 0 until samples.size - 1) {
        val a = samples[i]
        val b = samples[i + 1]
        val xm = (a.x + b.x) / 2f + anchor
        val v = ((xm % period) + period) % period
        if (v < dash) {
            if (!drawing) path.moveTo(a.x, a.y)
            path.lineTo(b.x, b.y)
            drawing = true
        } else drawing = false
    }
    return path
}

/**
 * Latency graph. Solid orange line = measured (USB ping + phone buffer),
 * dashed grey line = estimated (PC + phone hardware). Scrolls left smoothly once per second.
 */
@Composable
fun LatencyChart(data: List<LatPoint>, window: Int, modifier: Modifier = Modifier, height: Dp = 112.dp) {
    val p = P
    val last = data.lastOrNull()
    // the moment this newest point arrived (taken in the same frame as the data, so there is no one-frame jump)
    val arrivals = remember { longArrayOf(0L) }
    val born = remember(last) { arrivals[0]++; System.nanoTime() }
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(data.size > 1) {
        while (data.size > 1) {
            if (Ui.tab == 0) androidx.compose.runtime.withFrameNanos { frame.longValue = it }
            else kotlinx.coroutines.delay(200)
        }
    }
    Canvas(modifier.fillMaxWidth().height(height)) {
        frame.longValue   // redraw every frame while the graph is scrolling
        val shiftV = (1f - (System.nanoTime() - born) / 1_000_000_000f).coerceIn(0f, 1f)
        val w = size.width
        val h = size.height
        val pad = 8.dp.toPx()
        for (f in listOf(0.25f, 0.5f, 0.75f)) {
            drawLine(p.border, Offset(0f, h * f), Offset(w, h * f), 1.dp.toPx())
        }
        if (data.size < 2) {
            drawLine(
                p.track, Offset(0f, h - pad), Offset(w, h - pad), 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            )
            return@Canvas
        }
        var hi = 0f
        var lo = Float.MAX_VALUE
        for (d in data) {
            hi = max(hi, max(d.measured, d.estimated))
            lo = min(lo, min(d.measured, d.estimated))
        }
        // zoom to the real range so both lines are always visible, even when they are close or low
        val span = max(hi - lo + 16f, 30f)
        val floor = max(0f, lo - 8f)
        val top = floor + span
        val step = w / (max(window, 2) - 1)
        val off = shiftV * step
        fun xOf(i: Int) = w - (data.size - 1 - i) * step + off
        fun yOf(v: Float) = h - pad - ((v - floor) / (top - floor)).coerceIn(0f, 1f) * (h - 2 * pad)

        val mPts = data.mapIndexed { i, d -> Offset(xOf(i), yOf(d.measured)) }
        val ePts = data.mapIndexed { i, d -> Offset(xOf(i), yOf(d.estimated)) }
        val line = Path().also { smooth(it, mPts) }
        val area = Path().also {
            smooth(it, mPts)
            it.lineTo(mPts.last().x, h)
            it.lineTo(mPts.first().x, h)
            it.close()
        }
        val dashPx = 10f
        val anchor = ((arrivals[0] * step.toDouble() - off) % (2.0 * dashPx)).toFloat()
        val est = dashedPath(sampleSmooth(ePts, 10), anchor, dashPx, dashPx)
        clipRect(0f, 0f, w, h) {
            drawPath(area, Brush.verticalGradient(listOf(p.primary.copy(alpha = 0.22f), p.primary.copy(alpha = 0f))))
            drawPath(
                est, p.sub.copy(alpha = 0.75f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Round)
            )
            drawPath(line, p.primary, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private const val WAVE_N = 48

private fun smoothstep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun DrawScope.drawWave(levels: FloatArray, phase: Float, base: Int, p: Pal, alpha: Float) {
    val w = size.width
    val h = size.height
    val mid = h / 2
    val seg = w / (WAVE_N - 1)
    val path = Path()
    var x0 = -phase * seg
    path.moveTo(x0, mid)
    for (i in 0 until WAVE_N) {
        val dir = if ((base + i) % 2 == 0) -1f else 1f
        // blend with the neighbours so the peaks rise and fall smoothly
        val l0 = levels[max(0, i - 1)]
        val l2 = levels[min(WAVE_N - 1, i + 1)]
        val lv = l0 * 0.25f + levels[i] * 0.5f + l2 * 0.25f
        // the wave grows in from the right edge and fades out at the left edge
        val t = ((i + 0.5f - phase) / WAVE_N).coerceIn(0f, 1f)
        val e = min(smoothstep(0f, 0.14f, t), smoothstep(0f, 0.14f, 1f - t))
        val amp = max(0.04f, min(1f, lv * 1.15f)) * e * (h / 2 - 4.dp.toPx())
        val x1 = x0 + seg
        path.cubicTo(x0 + seg * 0.15f, mid + dir * amp * 1.3f, x0 + seg * 0.85f, mid + dir * amp * 1.3f, x1, mid)
        x0 = x1
    }
    val brush = Brush.horizontalGradient(
        0f to p.primary.copy(alpha = 0.25f),
        0.2f to p.primary,
        0.8f to p.peach,
        1f to p.peach.copy(alpha = 0.25f),
        startX = 0f, endX = w
    )
    drawPath(path, brush, alpha = alpha, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Live waveform that scrolls smoothly. [level] is read about 11 times a second. */
@Composable
fun WaveformLive(level: () -> Float, dim: Boolean, modifier: Modifier = Modifier, height: Dp = 96.dp) {
    val p = P
    val get by rememberUpdatedState(level)
    val levels = remember { FloatArray(WAVE_N) }
    val base = remember { intArrayOf(0) }
    val frame = remember { mutableLongStateOf(0L) }
    val phaseState = remember { floatArrayOf(0f) }
    LaunchedEffect(Unit) {
        var lastPush = 0L
        while (true) {
            if (Ui.tab != 1) {
                kotlinx.coroutines.delay(200)
                continue
            }
            androidx.compose.runtime.withFrameNanos { now ->
                if (lastPush == 0L) lastPush = now
                if (now - lastPush >= 90_000_000L) {
                    for (i in 0 until WAVE_N - 1) levels[i] = levels[i + 1]
                    levels[WAVE_N - 1] = get()
                    base[0] = base[0] + 1
                    lastPush = now
                }
                phaseState[0] = ((now - lastPush) / 90_000_000f).coerceIn(0f, 1f)
                frame.longValue = now
            }
        }
    }
    val a by animateFloatAsState(if (dim) 0.4f else 1f, tween(300))
    Canvas(modifier.fillMaxWidth().height(height)) {
        frame.longValue   // redraw every frame
        drawWave(levels, phaseState[0], base[0], p, a)
    }
}

/** Static waveform for a finished recording (levels 0..1). */
@Composable
fun WaveformStatic(levels: List<Float>, modifier: Modifier = Modifier, height: Dp = 56.dp) {
    val p = P
    Canvas(modifier.fillMaxWidth().height(height)) {
        val arr = FloatArray(WAVE_N)
        val n = levels.size
        for (i in 0 until WAVE_N) {
            arr[i] = if (n == 0) 0f else levels[min(n - 1, (i.toFloat() / (WAVE_N - 1) * (n - 1)).toInt())]
        }
        drawWave(arr, 0f, 0, p, 1f)
    }
}

/** Frequency response curve (20 Hz to 20 kHz) of the equalizer, with a dot on each band. */
@Composable
fun EqCurve(snap: EqSnap, modifier: Modifier = Modifier, height: Dp = 96.dp) {
    val p = P
    Canvas(modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height
        val range = 18.0
        fun xOf(f: Double) = (ln(f / 20.0) / ln(1000.0)).toFloat() * w
        fun yOf(db: Double) = (h / 2f - (db.coerceIn(-range, range) / range).toFloat() * (h / 2f - 6.dp.toPx()))
        drawLine(p.border, Offset(0f, h / 2), Offset(w, h / 2), 1.dp.toPx())
        val specs = EqMath.specs(snap)
        val pts = ArrayList<Offset>()
        val n = 48
        for (i in 0 until n) {
            val f = 20.0 * Math.pow(1000.0, i / (n - 1.0))
            pts.add(Offset(xOf(f), yOf(EqMath.responseDb(specs, f))))
        }
        val line = Path().also { smooth(it, pts) }
        val area = Path().also {
            smooth(it, pts)
            it.lineTo(w, h / 2)
            it.lineTo(0f, h / 2)
            it.close()
        }
        drawPath(area, Brush.verticalGradient(listOf(p.primary.copy(alpha = 0.2f), p.primary.copy(alpha = 0.02f))))
        drawPath(line, p.primary, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (f in EqMath.BAND_HZ) {
            val c = Offset(xOf(f), yOf(EqMath.responseDb(specs, f)))
            drawCircle(Color.White, 5.dp.toPx(), c)
            drawCircle(p.primary, 5.dp.toPx(), c, style = Stroke(width = 2.dp.toPx()))
        }
    }
}
