package com.pcphone.audio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EqSheet() {
    val p = P
    Sheet(visible = Ui.eqOpen, onDismiss = { Ui.eqOpen = false }) {
        val target = Ui.eqTarget
        val eq = Store.eqOf(target)
        SheetTitle("Equalizer", if (target == 0) "Shapes the sound of your PC in the earbuds." else "Shapes your voice on the PC.") {
            Ui.eqOpen = false
        }
        Segmented(
            listOf("Earbuds", "Microphone"), target,
            { Ui.eqTarget = it }, Modifier.fillMaxWidth(), height = 44.dp
        )
        Spacer(Modifier.height(14.dp))
        Card {
            Segmented(
                listOf("Simple", "Advanced"), if (eq.advanced) 1 else 0,
                { eq.advanced = it == 1; Store.save() }, Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                targetState = eq.advanced,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 140)) togetherWith fadeOut(tween(120)))
                        .using(SizeTransform(clip = true) { _, _ -> tween(300, delayMillis = 60) })
                },
                label = "eqmode"
            ) { adv ->
                if (!adv) SimpleEq(eq) else AdvancedEq(eq)
            }
        }
        Spacer(Modifier.height(12.dp))
        PresetCard(target)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SimpleEq(eq: Eq) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SimpleRow(Ic.BASS, "Bass", "Deep, punchy low sound", eq.bass) { eq.bass = it; Store.eqChanged() }
        SimpleRow(Ic.STEPS, "Footsteps", "Hear steps and small sounds", eq.steps) { eq.steps = it; Store.eqChanged() }
        SimpleRow(Ic.VOICE, "Voice", "Clearer talking", eq.voice) { eq.voice = it; Store.eqChanged() }
        SimpleRow(Ic.VOLUME, "Loudness", "Louder and fuller overall", eq.loud) { eq.loud = it; Store.eqChanged() }
    }
}

@Composable
private fun SimpleRow(icon: String, name: String, hint: String, value: Float, onChange: (Float) -> Unit) {
    val p = P
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(icon, true, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                T(name, 15, p.text, FontWeight.SemiBold)
                T(hint, 11, p.sub)
            }
            T("${value.roundToInt()}", 14, p.text, FontWeight.Bold, tnum = true)
        }
        RangeSlider(value, onChange, onDone = { Store.save() })
    }
}

@Composable
private fun AdvancedEq(eq: Eq) {
    val p = P
    Column {
        EqCurve(eq.snap())
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..4) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val db = eq.bands[i]
                    T(
                        String.format(Locale.US, "%+.1f", db.toDouble()), 11,
                        if (kotlin.math.abs(db) < 0.05f) p.sub else p.primary, FontWeight.Bold, tnum = true
                    )
                    Spacer(Modifier.height(6.dp))
                    VSlider(db, { eq.bands[i] = it; Store.eqChanged() }, onDone = { Store.save() })
                    Spacer(Modifier.height(6.dp))
                    T(Store.BAND_LABELS[i], 10, p.sub, FontWeight.Medium, align = TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        T("Hz sliders go from −12 dB (down) to +12 dB (up).", 11, p.faint)
    }
}

@Composable
private fun CustomChip(name: String, selected: Boolean, onTap: () -> Unit, onDelete: () -> Unit) {
    val p = P
    val tapS by rememberUpdatedState(onTap)
    val delS by rememberUpdatedState(onDelete)
    val bg by animateColorAsState(if (selected) p.primary else p.chip, tween(200))
    val fg by animateColorAsState(if (selected) Color.White else p.text, tween(200))
    Row(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { delS() }, onTap = { tapS() })
            }
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        T(name, 12, fg, if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(fg.copy(alpha = 0.18f))
                .plainClick { delS() },
            contentAlignment = Alignment.Center
        ) {
            Ico(Ic.CLOSE, 12.dp, fg, 2.6f)
        }
    }
}

@Composable
private fun PresetCard(target: Int) {
    val p = P
    val eq = Store.eqOf(target)
    val cur = eq.vals()
    Card {
        T("Presets", 16, p.text, FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (pr in Store.BUILT_IN) {
                Chip(pr.name, cur.same(pr.v)) { Store.applyPreset(target, pr.v) }
            }
            for (pr in Store.presetsOf(target)) {
                CustomChip(
                    pr.name, cur.same(pr.v),
                    onTap = { Store.applyPreset(target, pr.v) },
                    onDelete = { Ui.deleteName = pr.name; Ui.deleteId = pr.id }
                )
            }
        }
        if (Store.presetsOf(target).isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            T("Long-press a saved preset or tap its ✕ to delete it.", 11, p.faint)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Reset", Ic.RESET, Modifier.weight(1f)) { Store.applyPreset(target, Store.BUILT_IN[0].v) }
            PillButton("Save as preset", Ic.SAVE, Modifier.weight(1f), accent = true) { Ui.saveOpen = true }
        }
    }
}

@Composable
fun SavePresetDialog() {
    Overlay(visible = Ui.saveOpen, onDismiss = { Ui.saveOpen = false }) { SaveBody() }
}

@Composable
private fun SaveBody() {
    val p = P
    var name by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try { fr.requestFocus() } catch (_: Exception) {}
    }
    val save = {
        val n = name.trim()
        if (n.isNotEmpty()) {
            Store.addPreset(Ui.eqTarget, n)
            Store.toast("Saved “$n”")
            Ui.saveOpen = false
        }
    }
    Column(Modifier.imePadding()) {
        T("Save preset", 20, p.text, FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        T(if (Ui.eqTarget == 0) "Saved for Earbuds only." else "Saved for Microphone only.", 12, p.sub)
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            value = name,
            onValueChange = { if (it.length <= 24) name = it },
            singleLine = true,
            textStyle = TextStyle(color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(p.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.fillMaxWidth().focusRequester(fr),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.chip)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (name.isEmpty()) T("Preset name", 16, p.faint)
                    inner()
                }
            }
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Cancel", Ic.CLOSE, Modifier.weight(1f)) { Ui.saveOpen = false }
            PillButton("Save", Ic.CHECK, Modifier.weight(1f), accent = true) { save() }
        }
    }
}

@Composable
fun DeletePresetDialog() {
    val p = P
    Overlay(visible = Ui.deleteId != null, onDismiss = { Ui.deleteId = null }) {
        T("Delete preset?", 20, p.text, FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        T("“${Ui.deleteName}” will be removed. This can't be undone.", 13, p.sub)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Keep", Ic.CHECK, Modifier.weight(1f)) { Ui.deleteId = null }
            PillButton("Delete", Ic.TRASH, Modifier.weight(1f), danger = true) {
                val id = Ui.deleteId
                if (id != null) {
                    Store.deletePreset(Ui.eqTarget, id)
                    Store.toast("Deleted “${Ui.deleteName}”")
                }
                Ui.deleteId = null
            }
        }
    }
}
