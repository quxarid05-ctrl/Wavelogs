package com.pcphone.audio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ------------------------------------------------------------------ small pieces

@Composable
fun IconCircle(icon: String, active: Boolean = true, size: Dp = 40.dp) {
    val p = P
    val bg by animateColorAsState(if (active) p.iconBg else p.chip, tween(220))
    val fg by animateColorAsState(if (active) p.primary else p.sub, tween(220))
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Ico(icon, size * 0.5f, fg, 2.2f)
    }
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = P
    val bg by animateColorAsState(if (checked) p.primary else p.track, tween(200))
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, tween(220, easing = FastOutSlowInEasing))
    Box(
        Modifier
            .size(48.dp, 28.dp)
            .clip(CircleShape)
            .background(bg)
            .plainClick { onChange(!checked) }
            .padding(4.dp)
    ) {
        Box(
            Modifier
                .offset(x = x)
                .size(20.dp)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}

/** Soft grey pill button. [accent] makes it peach (active), [danger] makes it red. */
@Composable
fun PillButton(
    label: String,
    icon: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val p = P
    val bg by animateColorAsState(
        if (danger) p.redSoft else if (accent) p.soft else p.chip, tween(220)
    )
    val fg by animateColorAsState(
        if (danger) p.red else if (accent) p.primary else p.text, tween(220)
    )
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(bg)
            .tap(enabled = enabled, scaleTo = 0.98f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        Ico(icon, 17.dp, fg, 2f)
        Spacer(Modifier.width(8.dp))
        T(label, 13, fg, FontWeight.SemiBold)
    }
}

@Composable
fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = P
    val bg by animateColorAsState(if (selected) p.primary else p.chip, tween(200))
    val fg by animateColorAsState(if (selected) Color.White else p.text, tween(200))
    Box(
        modifier
            .clip(CircleShape)
            .background(bg)
            .tap(scaleTo = 0.95f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        T(label, 12, fg, if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

/** Equal-width segmented control with a sliding indicator. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
) {
    val p = P
    BoxWithConstraints(
        modifier
            .height(height)
            .clip(CircleShape)
            .background(p.chip)
    ) {
        val segW = (maxWidth - 6.dp) / options.size
        val x by animateDpAsState(
            segW * selected,
            tween(280, easing = CubicBezierEasing(0.34f, 1.2f, 0.64f, 1f))
        )
        Box(Modifier.fillMaxSize().padding(3.dp)) {
            Box(
                Modifier
                    .offset(x = x)
                    .width(segW)
                    .fillMaxHeight()
                    .shadow(if (p.dark) 0.dp else 2.dp, CircleShape)
                    .background(p.chipSel, CircleShape)
            )
            Row(Modifier.fillMaxSize()) {
                options.forEachIndexed { i, t ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .plainClick { onSelect(i) },
                        contentAlignment = Alignment.Center
                    ) {
                        T(
                            t, 13,
                            if (i == selected) p.text else p.sub,
                            if (i == selected) FontWeight.Bold else FontWeight.SemiBold,
                            align = TextAlign.Center, maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** Row of small dots that light up with the sound level (0..1). */
@Composable
fun LevelDots(level: Float, active: Boolean, modifier: Modifier = Modifier) {
    val p = P
    val n = 22
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val lit = if (active) (level.coerceIn(0f, 1f) * n).roundToInt() else 0
        val r = 4.dp.toPx()
        val span = size.width - 2 * r
        for (i in 0 until n) {
            val c = Offset(r + span * i / (n - 1), size.height / 2)
            if (i < lit) {
                val col = if (i >= (n * 0.82f).toInt()) p.peach else p.primary
                drawCircle(col, r, c)
            } else {
                drawCircle(p.track, r, c)
            }
        }
    }
}

// ------------------------------------------------------------------ sliders

/** Horizontal slider: orange fill, white thumb with an orange ring. */
@Composable
fun RangeSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    min: Float = 0f,
    max: Float = 100f,
    step: Float = 1f,
    enabled: Boolean = true,
    onDone: () -> Unit = {},
) {
    val p = P
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(30.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .pointerInput(enabled, min, max, step) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val th = 11.dp.toPx()
                    fun at(x: Float): Float {
                        val raw = ((x - th) / (size.width - 2 * th)).coerceIn(0f, 1f)
                        val v = min + raw * (max - min)
                        return ((v / step).roundToInt() * step).coerceIn(min, max)
                    }
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Only a sideways drag moves the slider. Scrolling up/down or a first touch never does.
                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                    if (slop != null) {
                        change(at(slop.position.x))
                        horizontalDrag(slop.id) { c ->
                            change(at(c.position.x))
                            c.consume()
                        }
                        done()
                    } else {
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && up.changedToUp() && !up.isConsumed) {   // a clean tap
                            change(at(down.position.x))
                            done()
                        }
                    }
                }
            }
    ) {
        val th = 11.dp.toPx()
        val tr = 3.dp.toPx()
        val cy = size.height / 2
        drawRoundRect(p.track, Offset(0f, cy - tr), Size(size.width, tr * 2), CornerRadius(tr, tr))
        val cx = th + frac * (size.width - 2 * th)
        drawRoundRect(p.primary, Offset(0f, cy - tr), Size(cx, tr * 2), CornerRadius(tr, tr))
        drawCircle(Color.Black.copy(alpha = 0.14f), th, Offset(cx, cy + 1.5.dp.toPx()))
        drawCircle(p.primary, th, Offset(cx, cy))
        drawCircle(Color.White, th - 3.dp.toPx(), Offset(cx, cy))
    }
}

/** Vertical slider for the equalizer bands (top = max). */
@Composable
fun VSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    min: Float = -12f,
    max: Float = 12f,
    step: Float = 0.5f,
    onDone: () -> Unit = {},
) {
    val p = P
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
    Canvas(
        modifier
            .width(30.dp)
            .height(132.dp)
            .pointerInput(min, max, step) {
                awaitEachGesture {
                    val th = 11.dp.toPx()
                    fun at(y: Float): Float {
                        val raw = 1f - ((y - th) / (size.height - 2 * th)).coerceIn(0f, 1f)
                        val v = min + raw * (max - min)
                        return ((v / step).roundToInt() * step).coerceIn(min, max)
                    }
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val slop = awaitVerticalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                    if (slop != null) {
                        change(at(slop.position.y))
                        verticalDrag(slop.id) { c ->
                            change(at(c.position.y))
                            c.consume()
                        }
                        done()
                    } else {
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && up.changedToUp() && !up.isConsumed) {
                            change(at(down.position.y))
                            done()
                        }
                    }
                }
            }
    ) {
        val th = 11.dp.toPx()
        val tr = 3.dp.toPx()
        val cx = size.width / 2
        val cy = th + (1f - frac) * (size.height - 2 * th)
        drawRoundRect(p.track, Offset(cx - tr, 0f), Size(tr * 2, size.height), CornerRadius(tr, tr))
        drawRoundRect(p.primary, Offset(cx - tr, cy), Size(tr * 2, size.height - cy), CornerRadius(tr, tr))
        drawCircle(Color.Black.copy(alpha = 0.14f), th, Offset(cx, cy + 1.5.dp.toPx()))
        drawCircle(p.primary, th, Offset(cx, cy))
        drawCircle(Color.White, th - 3.dp.toPx(), Offset(cx, cy))
    }
}

// ------------------------------------------------------------------ sheets and dialogs

/** Bottom sheet. Slides up, can be dragged down to close, dims the screen behind it. */
@Composable
fun Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = P
    var present by remember { mutableStateOf(false) }
    val prog = remember { Animatable(0f) }
    var drag by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(visible) {
        if (visible) {
            present = true
            drag = 0f
            prog.animateTo(1f, tween(360, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
        } else if (present) {
            prog.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
            present = false
            drag = 0f
        }
    }
    if (!present) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxH = maxHeight - WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - 6.dp
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = prog.value }
                .background(Color.Black.copy(alpha = 0.42f))
                .plainClick { onDismiss() }
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxH)
                .graphicsLayer { translationY = (1f - prog.value) * size.height + drag }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(p.sheet)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (drag > 120.dp.toPx()) {
                                    dismiss()
                                } else {
                                    val from = drag
                                    scope.launch { animate(from, 0f, animationSpec = tween(200)) { v, _ -> drag = v } }
                                }
                            },
                            onDragCancel = {
                                val from = drag
                                scope.launch { animate(from, 0f, animationSpec = tween(200)) { v, _ -> drag = v } }
                            },
                            onVerticalDrag = { _, dy -> drag = (drag + dy).coerceAtLeast(0f) }
                        )
                    }
                    .padding(top = 8.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(44.dp, 5.dp).background(p.track, CircleShape))
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
                    .navigationBarsPadding(),
                content = content
            )
        }
    }
}

/** Centered dialog with a dimmed background. */
@Composable
fun Overlay(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    var present by remember { mutableStateOf(false) }
    val prog = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            present = true
            prog.animateTo(1f, tween(220))
        } else if (present) {
            prog.animateTo(0f, tween(160))
            present = false
        }
    }
    if (!present) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = prog.value }
                .background(Color.Black.copy(alpha = 0.5f))
                .plainClick { onDismiss() }
        )
        Column(
            Modifier
                .padding(24.dp)
                .widthIn(max = 340.dp)
                .graphicsLayer {
                    alpha = prog.value
                    scaleX = 0.94f + 0.06f * prog.value
                    scaleY = 0.94f + 0.06f * prog.value
                }
                .clip(RoundedCornerShape(28.dp))
                .background(p.card)
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp),
            content = content
        )
    }
}

/** Floating message at the top of the screen. */
@Composable
fun ToastHost() {
    val tick = Store.toastTick
    val msg = Store.toastMsg
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        if (tick > 0 && msg != null) {
            shown = true
            kotlinx.coroutines.delay(2400)
            shown = false
        }
    }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(260))
    if (a < 0.01f || msg == null) return
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    alpha = a
                    translationY = (a - 1f) * 20.dp.toPx()
                }
                .shadow(10.dp, CircleShape)
                .background(Color(0xE6111827), CircleShape)
                .border(1.dp, Color(0x22FFFFFF), CircleShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Ico(Ic.CHECK, 14.dp, Color(0xFF34D399), 2.6f)
            Spacer(Modifier.width(8.dp))
            T(msg, 12, Color.White, FontWeight.Medium, maxLines = 2)
        }
    }
}

// ------------------------------------------------------------------ bottom navigation

/** Floating dark pill with three tabs and a white capsule that slides to the selected tab. */
@Composable
fun NavDock(tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = P
    val icons = listOf(Ic.HOME, Ic.MIC, Ic.SETTINGS)
    Box(
        modifier
            .shadow(16.dp, CircleShape, ambientColor = Color(0x59000000), spotColor = Color(0x59000000))
            .clip(CircleShape)
            .background(p.navBg)
            .border(1.dp, Color(0x14FFFFFF), CircleShape)
            .padding(6.dp)
    ) {
        val x by animateDpAsState(58.dp * tab, tween(320, easing = FastOutSlowInEasing))
        Box(
            Modifier
                .offset(x = x)
                .size(58.dp, 40.dp)
                .shadow(3.dp, CircleShape)
                .background(p.navChip, CircleShape)
        )
        Row {
            icons.forEachIndexed { i, ic ->
                val col by animateColorAsState(if (i == tab) p.navChipIcon else p.navIdle, tween(240))
                Box(
                    Modifier
                        .size(58.dp, 40.dp)
                        .plainClick { onTab(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Ico(ic, 20.dp, col, if (i == tab) 2.2f else 2f)
                }
            }
        }
    }
}
