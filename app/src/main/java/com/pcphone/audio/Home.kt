package com.pcphone.audio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private fun fmtClock(s: Int) = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"

@Composable
fun PrimaryButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = P
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .shadow(10.dp, CircleShape, ambientColor = p.primary.copy(alpha = 0.35f), spotColor = p.primary.copy(alpha = 0.45f))
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(p.primaryDeep, p.primary)))
            .tap(scaleTo = 0.98f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        T(label, 15, Color.White, FontWeight.Bold)
    }
}

@Composable
fun SheetTitle(title: String, sub: String? = null, onClose: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 26, p.text, FontWeight.Bold)
            if (sub != null) {
                Spacer(Modifier.height(2.dp))
                T(sub, 13, p.sub)
            }
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(p.chip)
                .tap(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Ico(Ic.CLOSE, 18.dp, p.text, 2.2f)
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
fun HomePage(scroll: ScrollState, onToggleService: () -> Unit) {
    val p = P
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico(Ic.WAVE, 30.dp, p.primary, 2.4f)
            Spacer(Modifier.width(8.dp))
            T("Wavelogs", 26, p.text, FontWeight.Bold, tracking = -0.5f)
        }
        Reveal(0) { ConnectionCard(onToggleService) }
        Reveal(1) { EarbudsCard() }
        Reveal(2) { MicCard() }
        Reveal(3) { LatencyCard() }
        T(
            "USB debugging must be on · Keep this app open · v3.0", 11, p.faint,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), align = TextAlign.Center
        )
        Spacer(Modifier.height(112.dp).navigationBarsPadding())
    }
}

@Composable
private fun ConnectionCard(onToggleService: () -> Unit) {
    val p = P
    val conn = Live.conn
    val running = conn != 0
    val title = when (conn) { 2 -> "PC connected"; 1 -> "Waiting for PC"; else -> "Stopped" }
    val dotColor by animateColorAsState(
        when (conn) { 2 -> p.green; 1 -> p.primary; else -> p.track }, tween(300)
    )
    val pulse by rememberInfiniteTransition().animateFloat(
        initialValue = 1f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse)
    )
    val desc: String
    var descColor = p.sub
    when (conn) {
        2 -> {
            val sec = ((Live.now - Live.connSince) / 1000L).toInt().coerceAtLeast(0)
            desc = "Active ${sec / 60}m ${(sec % 60).toString().padStart(2, '0')}s · USB"
            descColor = p.green
        }
        1 -> {
            if (Live.autoStopLeft >= 0) {
                desc = "Auto-stop in ${fmtClock(Live.autoStopLeft)}"
                descColor = p.primary
            } else desc = "Auto-stop is off"
        }
        else -> desc = "Tap Start, then plug in your PC"
    }
    val c1 by animateColorAsState(if (running) Color(0xFF2B2B30) else p.primaryDeep, tween(300))
    val c2 by animateColorAsState(if (running) Color(0xFF101012) else p.primary, tween(300))
    val shape = RoundedCornerShape(26.dp)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Connection", 13, p.sub, FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .graphicsLayer { alpha = if (conn == 0) 1f else pulse }
                            .background(dotColor, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    T(title, 21, p.text, FontWeight.Bold, tracking = -0.3f)
                }
                Spacer(Modifier.height(6.dp))
                T(desc, 12, descColor, FontWeight.Medium, tnum = true)
            }
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier
                    .size(78.dp)
                    .then(
                        if (running) Modifier.shadow(8.dp, shape)
                        else Modifier.shadow(
                            14.dp, shape,
                            ambientColor = p.primary.copy(alpha = 0.4f), spotColor = p.primary.copy(alpha = 0.55f)
                        )
                    )
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(c1, c2)))
                    .tap(scaleTo = 0.94f, onClick = onToggleService),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Ico(if (running) Ic.STOP else Ic.PLAY, 24.dp, Color.White)
                Spacer(Modifier.height(3.dp))
                T(if (running) "Stop" else "Start", 12, Color.White, FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DirectionCard(
    icon: String,
    title: String,
    subtitle: String,
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    volume: Float,
    onVolume: (Float) -> Unit,
    level: Float,
    lively: Boolean,
    actionLabel: String,
    actionIcon: String,
    actionAccent: Boolean,
    actionDanger: Boolean,
    onAction: () -> Unit,
    holdMode: Boolean = false,
) {
    val p = P
    val usable = on && Live.conn == 2
    val a by animateFloatAsState(if (lively) 1f else 0.55f, tween(320))
    Card(Modifier.graphicsLayer { alpha = a }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(icon, on)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(title, 17, p.text, FontWeight.Bold)
                T(subtitle, 12, p.sub)
            }
            Toggle(on, onToggle)
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            T("Volume", 13, p.sub, FontWeight.Medium)
            T("${volume.roundToInt()}", 13, p.text, FontWeight.Bold, tnum = true)
        }
        RangeSlider(volume, onVolume, onDone = { Store.save() }, enabled = usable)
        Spacer(Modifier.height(4.dp))
        LevelDots(level, on && Live.conn == 2 && Store.levelDots && !Live.powerSave)
        Spacer(Modifier.height(14.dp))
        if (holdMode) HoldPill(usable)
        else PillButton(actionLabel, actionIcon, accent = actionAccent, danger = actionDanger, enabled = usable, onClick = onAction)
    }
}

/** Hold-to-talk button for the Microphone card (used when Mic mode is Hold). */
@Composable
private fun HoldPill(enabled: Boolean) {
    val p = P
    var pressed by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (pressed) p.green else p.soft, tween(160))
    val fg by animateColorAsState(if (pressed) Color.White else p.primary, tween(160))
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(CircleShape)
            .background(bg)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = {
                    pressed = true
                    Store.holdDown()
                    try {
                        tryAwaitRelease()
                    } finally {
                        Store.holdUp()
                        pressed = false
                    }
                })
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Ico(Ic.MIC, 17.dp, fg, 2f)
        Spacer(Modifier.width(8.dp))
        T(if (pressed) "Talking…" else "Hold to talk", 13, fg, FontWeight.SemiBold)
    }
}

@Composable
private fun EarbudsCard() {
    val label = Store.eqLabel(0)
    DirectionCard(
        icon = Ic.HEADPHONES,
        title = "Earbuds",
        subtitle = "PC sound in your earbuds",
        on = Store.earOn,
        onToggle = { Store.earOn = it; Store.save() },
        volume = Store.earVol,
        onVolume = { Store.earVol = it },
        level = Live.earLevel,
        lively = Live.conn == 2 && Store.earOn,
        actionLabel = if (label == "Flat") "Equalizer" else "Equalizer · $label",
        actionIcon = Ic.SLIDERS,
        actionAccent = label != "Flat",
        actionDanger = false,
        onAction = { Ui.openEq(0) }
    )
}

@Composable
private fun MicCard() {
    val muted = Store.muted
    DirectionCard(
        icon = Ic.MIC,
        title = "Microphone",
        subtitle = "Phone mic as a PC microphone",
        on = Store.micOn,
        onToggle = { Store.micOn = it; Store.save() },
        volume = Store.micGain,
        onVolume = { Store.micGain = it },
        level = Live.micLevel,
        lively = Live.conn == 2 && Store.micOn,
        holdMode = Store.micMode == 0,
        actionLabel = if (muted) "Muted · tap to unmute" else "Mute",
        actionIcon = Ic.MIC_OFF,
        actionAccent = false,
        actionDanger = muted,
        onAction = {
            if (Store.muted) { Store.muted = false; Store.micOn = true } else Store.muted = true
        }
    )
}

@Composable
private fun Legend(dashed: Boolean, label: String, value: Float?) {
    val p = P
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp, 4.dp)) {
            val y = size.height / 2
            if (dashed) {
                drawLine(
                    p.faint, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
                )
            } else {
                drawLine(p.primary, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
            }
        }
        Spacer(Modifier.width(7.dp))
        T(label, 11, p.text, FontWeight.Medium)
        Spacer(Modifier.width(6.dp))
        T(if (value == null) "—" else "${value.roundToInt()} ms", 11, p.sub, tnum = true)
    }
}

@Composable
private fun LatencyCard() {
    val p = P
    val win = Store.graphWin
    val data = Live.history.takeLast(win + 2)
    val lastPt = data.lastOrNull()
    val total = if (lastPt == null) null else (lastPt.measured + lastPt.estimated).roundToInt()
    Card {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                T("Latency", 13, p.sub, FontWeight.Medium)
                Row(verticalAlignment = Alignment.Bottom) {
                    T(total?.toString() ?: "—", 40, p.text, FontWeight.Bold, tracking = -1f, tnum = true)
                    Spacer(Modifier.width(4.dp))
                    T("ms", 16, p.sub, FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Legend(false, "Measured", lastPt?.measured)
                Legend(true, "Estimated", lastPt?.estimated)
            }
        }
        Spacer(Modifier.height(10.dp))
        LatencyChart(data, win)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            T("${win}s ago", 11, p.faint)
            T("now", 11, p.faint)
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(p.chip)
                .tap(scaleTo = 0.98f) { Ui.calOpen = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Ico(Ic.CLOCK, 18.dp, p.primary, 2.2f)
            Spacer(Modifier.width(10.dp))
            T("Calibration", 14, p.text, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val c = Store.calib.roundToInt()
            T((if (c > 0) "+" else "") + "$c ms", 13, p.sub, FontWeight.Medium, tnum = true)
            Spacer(Modifier.width(6.dp))
            Ico(Ic.CHEVRON, 16.dp, p.faint, 2.4f)
        }
    }
}

@Composable
fun CalibrationSheet() {
    val p = P
    Sheet(visible = Ui.calOpen, onDismiss = { Ui.calOpen = false }) {
        SheetTitle("Calibration", "Adjust after measuring the real delay once.") { Ui.calOpen = false }
        val c = Store.calib.roundToInt()
        Card(pad = 20.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Stepper("−5") { Store.calib = (Store.calib - 5f).coerceIn(-100f, 100f); Store.save() }
                Spacer(Modifier.width(8.dp))
                Stepper("−1") { Store.calib = (Store.calib - 1f).coerceIn(-100f, 100f); Store.save() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    T((if (c > 0) "+" else "") + "$c", 38, p.text, FontWeight.Bold, tnum = true)
                    T("ms", 12, p.sub)
                }
                Stepper("+1") { Store.calib = (Store.calib + 1f).coerceIn(-100f, 100f); Store.save() }
                Spacer(Modifier.width(8.dp))
                Stepper("+5") { Store.calib = (Store.calib + 5f).coerceIn(-100f, 100f); Store.save() }
            }
            Spacer(Modifier.height(12.dp))
            T(
                "This only moves the grey Estimated line (PC + phone hardware). The measured part always comes from the phone.",
                12, p.sub
            )
        }
        Spacer(Modifier.height(14.dp))
        PillButton("Reset to 0", Ic.RESET) { Store.calib = 0f; Store.save() }
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Done") { Ui.calOpen = false }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Stepper(label: String, onClick: () -> Unit) {
    val p = P
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(p.chip)
            .tap(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        T(label, 14, p.text, FontWeight.Bold)
    }
}
