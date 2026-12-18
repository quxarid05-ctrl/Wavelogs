package com.pcphone.audio

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun MicPage(scroll: ScrollState, onRequestMic: () -> Unit) {
    val p = P
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        T("Microphone", 28, p.text, FontWeight.Bold, Modifier.padding(top = 12.dp, bottom = 4.dp), tracking = -0.5f)
        Reveal(0) { HeroCard() }
        Reveal(1) { TalkButton() }
        Reveal(2) { MonitorCard() }
        Reveal(3) { VoiceCard() }
        Reveal(4) { TestCard(onRequestMic) }
        Reveal(5) { EqLinkCard() }
        Reveal(6) { MemeCard() }
        Spacer(Modifier.height(112.dp).navigationBarsPadding())
    }
}

@Composable
private fun StatusPill(label: String, fg: Color, bg: Color, pulsing: Boolean) {
    val pulse by rememberInfiniteTransition().animateFloat(
        initialValue = 1f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse)
    )
    Row(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .graphicsLayer { alpha = if (pulsing) pulse else 1f }
                .background(fg, CircleShape)
        )
        Spacer(Modifier.width(7.dp))
        T(label, 11, fg, FontWeight.Bold, tracking = 0.8f)
    }
}

@Composable
private fun HeroCard() {
    val p = P
    val conn = Live.conn
    val transmit = Store.micTransmit()
    val label: String
    val fg: Color
    val bg: Color
    var pulsing = false
    when {
        conn == 0 -> { label = "STOPPED"; fg = p.sub; bg = p.chip }
        conn == 1 -> { label = "WAITING FOR PC"; fg = p.primary; bg = p.soft; pulsing = true }
        !Store.micOn -> { label = "MIC OFF"; fg = p.sub; bg = p.chip }
        Store.muted -> { label = "MUTED"; fg = p.sub; bg = p.chip }
        transmit -> { label = "LIVE"; fg = p.primary; bg = p.soft; pulsing = true }
        else -> { label = "READY"; fg = p.green; bg = p.green.copy(alpha = 0.14f); pulsing = true }
    }
    val live = conn == 2 && transmit
    val hold = Store.micMode == 0
    val title = when {
        transmit && hold && Store.holding -> "Transmitting…"
        transmit && !hold -> "Transmitting…"
        hold -> "Hold to talk"
        else -> "Tap to talk"
    }
    val sub = when {
        conn != 2 -> "Connect your PC to go live"
        hold -> "Mic mode: Hold · change it in Settings"
        else -> "Mic mode: Toggle · change it in Settings"
    }
    Card {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { StatusPill(label, fg, bg, pulsing) }
        Spacer(Modifier.height(10.dp))
        WaveformLive(level = { Live.micLevel }, dim = !live)
        Spacer(Modifier.height(8.dp))
        T(title, 22, p.text, FontWeight.Bold, Modifier.fillMaxWidth(), TextAlign.Center, tracking = -0.3f)
        Spacer(Modifier.height(4.dp))
        T(sub, 12, p.sub, FontWeight.Medium, Modifier.fillMaxWidth(), TextAlign.Center)
    }
}

/** Big button. Follows Settings: Hold = on while pressed, Toggle = tap to go live or stop. */
@Composable
private fun TalkButton() {
    val p = P
    val hold = Store.micMode == 0
    val transmit = Store.micTransmit()
    var pressed by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120))
    val c1 by animateColorAsState(if (transmit) p.green else p.primary, tween(260))
    val c2 by animateColorAsState(if (transmit) Color(0xFF059669) else p.primaryDeep, tween(260))
    val label = when {
        hold && pressed -> "Talking…"
        hold -> "Hold to talk"
        transmit -> "Tap to stop"
        else -> "Tap to talk"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(62.dp)
            .graphicsLayer {
                scaleX = s
                scaleY = s
            }
            .shadow(12.dp, CircleShape, ambientColor = c1.copy(alpha = 0.35f), spotColor = c1.copy(alpha = 0.5f))
            .clip(CircleShape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c2, c1)))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try {
                            if (Store.micMode == 0) {
                                Store.holdDown()
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    Store.holdUp()
                                }
                            } else {
                                tryAwaitRelease()
                            }
                        } finally {
                            pressed = false
                        }
                    },
                    onTap = { if (Store.micMode != 0) Store.micTap() }
                )
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Ico(if (Store.muted && !transmit) Ic.MIC_OFF else Ic.MIC, 22.dp, Color.White, 2.2f)
        Spacer(Modifier.width(10.dp))
        T(label, 16, Color.White, FontWeight.Bold)
    }
}

@Composable
private fun MonitorCard() {
    val p = P
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Ic.HEADPHONES, Store.monitorOn)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Mic monitor", 17, p.text, FontWeight.Bold)
                T("Hear your own voice in your earbuds", 12, p.sub)
            }
            Toggle(Store.monitorOn) { Store.monitorOn = it; Store.save() }
        }
        AnimatedVisibility(
            visible = Store.monitorOn,
            enter = expandVertically(tween(260)) + fadeIn(tween(260)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(160))
        ) {
            Column {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    T("Monitor volume", 13, p.sub, FontWeight.Medium)
                    T("${Store.monitorVol.roundToInt()}", 13, p.text, FontWeight.Bold, tnum = true)
                }
                RangeSlider(Store.monitorVol, { Store.monitorVol = it }, onDone = { Store.save() })
            }
        }
        Spacer(Modifier.height(10.dp))
        T("Use earbuds, otherwise you will hear an echo.", 11, p.faint)
    }
}

@Composable
private fun VoiceCard() {
    val p = P
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Ic.VOICE, true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Voice changer", 17, p.text, FontWeight.Bold)
                T("Real-time voice tone", 12, p.sub)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(p.chip)
                .tap(scaleTo = 0.98f) { Ui.voiceOpen = true }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            T("Voice", 14, p.sub, FontWeight.Medium, Modifier.weight(1f))
            T("Off (Normal)", 14, p.text, FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Ico(Ic.CHEVRON, 16.dp, p.faint, 2.4f)
        }
    }
}

@Composable
fun VoiceSheet() {
    val p = P
    Sheet(visible = Ui.voiceOpen, onDismiss = { Ui.voiceOpen = false }) {
        SheetTitle("Voice changer", "Pick how your voice sounds on the PC.") { Ui.voiceOpen = false }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(p.card)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                T("Off (Normal)", 15, p.text, FontWeight.SemiBold)
                T("Your natural voice, no delay added", 12, p.sub)
            }
            Ico(Ic.CHECK, 20.dp, p.primary, 2.6f)
        }
        Spacer(Modifier.height(12.dp))
        T("More voices are coming in a later update.", 12, p.faint)
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Done") { Ui.voiceOpen = false }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Ring(progress: Float, busy: Boolean, label: String) {
    val p = P
    Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(58.dp)) {
            val w = 5.dp.toPx()
            val inset = w / 2
            val sz = Size(size.width - w, size.height - w)
            drawArc(p.track, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            drawArc(
                p.primary, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), sz,
                style = Stroke(w, cap = StrokeCap.Round)
            )
        }
        T(label, 13, if (busy) p.primary else p.sub, FontWeight.Bold, tnum = true)
    }
}

@Composable
private fun TestCard(onRequestMic: () -> Unit) {
    val p = P
    val ctx = LocalContext.current
    val st = Live.testState
    val busy = st != 0
    val prog = Live.testProgress
    val heading = when (st) {
        1 -> "Recording…"
        2 -> "Playing back…"
        else -> if (Live.testHas) "Your last test" else "Check how you sound"
    }
    val sub = when {
        st == 1 -> "Speak normally for 5 seconds."
        st == 2 -> "This is what the PC hears."
        Store.conn == 2 && Store.micArmed() -> "Mute the live mic first to run a test."
        else -> "Records 5 s with your EQ and gate, then plays it back."
    }
    val ringLabel = if (busy) "${ceil((1f - prog) * 5f).toInt().coerceIn(0, 5)}s" else "5s"
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(if (busy) prog else 0f, busy, ringLabel)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                T(heading, 17, p.text, FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                T(sub, 12, p.sub)
            }
        }
        AnimatedVisibility(
            visible = busy || Live.testHas,
            enter = expandVertically(tween(260)) + fadeIn(tween(260)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(160))
        ) {
            Column {
                Spacer(Modifier.height(12.dp))
                WaveformStatic(Live.testLevels)
            }
        }
        Spacer(Modifier.height(14.dp))
        val a by animateFloatAsState(if (busy) 0.5f else 1f, tween(200))
        Box(Modifier.graphicsLayer { alpha = a }) {
            PillButton(
                if (busy) "Working…" else if (Live.testHas) "Record again" else "Record 5 s & play back",
                Ic.MIC, accent = true
            ) {
                if (Live.testState != 0) {
                    // already running
                } else if (Store.conn == 2 && Store.micArmed()) {
                    Store.toast("Mute the live mic first.")
                } else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    onRequestMic()
                } else {
                    MicTest.start()
                }
            }
        }
    }
}

@Composable
private fun EqLinkCard() {
    val p = P
    Card(Modifier.tap(scaleTo = 0.98f) { Ui.openEq(1) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(Ic.SLIDERS, true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T("Equalizer", 17, p.text, FontWeight.Bold)
                T("Earbuds & mic frequency tuning", 12, p.sub)
            }
            Ico(Ic.CHEVRON, 18.dp, p.faint, 2.4f)
        }
    }
}
