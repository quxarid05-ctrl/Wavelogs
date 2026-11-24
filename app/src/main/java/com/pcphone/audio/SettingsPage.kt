package com.pcphone.audio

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun SettingsPage(scroll: ScrollState) {
    val p = P
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        T("Settings", 28, p.text, FontWeight.Bold, Modifier.padding(top = 12.dp, bottom = 4.dp), tracking = -0.5f)

        Section("Microphone")
        Card(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Ic.MIC, true)
                Spacer(Modifier.width(12.dp))
                T("Mic mode", 15, p.text, FontWeight.SemiBold, Modifier.weight(1f))
                Segmented(
                    listOf("Hold", "Toggle"), Store.micMode,
                    {
                        Store.micMode = it
                        Store.holding = false
                        Store.settingsChanged()
                    },
                    Modifier.width(160.dp)
                )
            }
        }
        ClickRow(Ic.LIST, "Mic source", null, Store.SRC_LABELS[Store.micSrc]) { Ui.sourceOpen = true }
        ToggleRow(Ic.SHIELD, "Noise suppression", "90 Hz high-pass filter", Store.noiseSup) {
            Store.noiseSup = it; Store.settingsChanged()
        }
        Card(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Ic.ACTIVITY, true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    T("Noise gate", 15, p.text, FontWeight.SemiBold)
                    T("Silences quiet background sound", 12, p.sub)
                }
                T("${Store.gate.roundToInt()}", 15, p.text, FontWeight.Bold, tnum = true)
            }
            Spacer(Modifier.height(4.dp))
            RangeSlider(Store.gate, { Store.gate = it }, onDone = { Store.save() })
        }
        ToggleRow(Ic.VOLUME, "Auto gain control", null, Store.agc) {
            Store.agc = it; Store.settingsChanged()
        }

        Section("Connection")
        ClickRow(
            Ic.TIMER, "Auto-stop", "When PC is not connected",
            if (Store.autoStopMin == 0) "Off" else "${Store.autoStopMin} min"
        ) { Ui.stopOpen = true }
        Card(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Ic.GAUGE, true)
                Spacer(Modifier.width(12.dp))
                T("Latency mode", 15, p.text, FontWeight.SemiBold)
            }
            Spacer(Modifier.height(14.dp))
            Segmented(
                listOf("Low", "Balanced", "Safe"), Store.latMode,
                { Store.latMode = it; Store.save() },
                Modifier.fillMaxWidth(), height = 44.dp
            )
            Spacer(Modifier.height(10.dp))
            T(
                when (Store.latMode) {
                    0 -> "Smallest buffer, lowest delay. Can crackle if the phone or USB is busy."
                    1 -> "A bit more buffer. Safer, adds roughly 10–20 ms."
                    else -> "Biggest buffer. Smoothest sound, adds roughly 40 ms or more."
                },
                12, p.sub
            )
        }
        ToggleRow(Ic.BELL, "Sound on connect", "Sound or vibration when PC connects", Store.soundOnConnect) {
            Store.soundOnConnect = it; Store.save()
        }

        Section("Notification")
        ToggleRow(Ic.STOP, "Stop & Mute buttons", "Show them in the notification", Store.notifButtons) {
            Store.notifButtons = it; Store.save()
        }
        ToggleRow(Ic.PHONE, "Keep screen on", "While connected", Store.keepScreen) {
            Store.keepScreen = it; Store.save()
        }

        Section("Appearance")
        Card(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Ic.SUN, true)
                Spacer(Modifier.width(12.dp))
                T("Theme", 15, p.text, FontWeight.SemiBold)
            }
            Spacer(Modifier.height(14.dp))
            Segmented(
                listOf("Light", "Dark", "Auto"), Store.theme,
                { Store.theme = it; Store.save() },
                Modifier.fillMaxWidth(), height = 44.dp
            )
        }
        ToggleRow(Ic.ACTIVITY, "Live level dots", "Dots under the volume sliders. Turns off by itself in battery saver", Store.levelDots) {
            Store.levelDots = it; Store.save()
        }
        Card(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Ic.ACTIVITY, true)
                Spacer(Modifier.width(12.dp))
                T("Latency graph", 15, p.text, FontWeight.SemiBold, Modifier.weight(1f))
                Segmented(
                    listOf("30 s", "60 s"), if (Store.graphWin == 30) 0 else 1,
                    { Store.graphWin = if (it == 0) 30 else 60; Store.save() },
                    Modifier.width(150.dp)
                )
            }
        }

        Section("About")
        ClickRow(Ic.RESET, "Reset all settings", null, null) { Ui.resetOpen = true }
        Card(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconCircle(Ic.INFO, true)
                Spacer(Modifier.width(12.dp))
                T("App version", 15, p.text, FontWeight.SemiBold, Modifier.weight(1f))
                T("3.0", 14, p.sub, FontWeight.Medium)
            }
        }
        Card(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(p.primary),
                    contentAlignment = Alignment.Center
                ) { Ico(Ic.WAVE, 24.dp, Color.White, 2.4f) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    T("Wavelogs", 16, p.text, FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    T("Ultra-low latency audio routing and studio-grade microphone control over USB.", 12, p.sub)
                }
            }
        }
        Spacer(Modifier.height(112.dp).navigationBarsPadding())
    }
}

@Composable
private fun Section(title: String) {
    T(title, 13, P.faint, FontWeight.SemiBold, Modifier.padding(start = 6.dp, top = 10.dp), tracking = 0.4f)
}

@Composable
private fun ToggleRow(icon: String, title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val p = P
    Card(pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(icon, true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(title, 15, p.text, FontWeight.SemiBold)
                if (sub != null) T(sub, 12, p.sub)
            }
            Toggle(on, onChange)
        }
    }
}

@Composable
private fun ClickRow(icon: String, title: String, sub: String?, value: String?, onClick: () -> Unit) {
    val p = P
    Card(Modifier.tap(scaleTo = 0.985f, onClick = onClick), pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(icon, true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(title, 15, p.text, FontWeight.SemiBold)
                if (sub != null) T(sub, 12, p.sub)
            }
            if (value != null) {
                T(value, 14, p.sub, FontWeight.Medium, maxLines = 1)
                Spacer(Modifier.width(6.dp))
            }
            Ico(Ic.CHEVRON, 16.dp, p.faint, 2.4f)
        }
    }
}

@Composable
private fun OptionRow(title: String, hint: String?, selected: Boolean, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) p.soft else p.card)
            .tap(scaleTo = 0.985f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            T(title, 15, if (selected) p.primary else p.text, FontWeight.SemiBold)
            if (hint != null) T(hint, 12, p.sub)
        }
        if (selected) Ico(Ic.CHECK, 20.dp, p.primary, 2.6f)
    }
}

@Composable
fun SourceSheet() {
    Sheet(visible = Ui.sourceOpen, onDismiss = { Ui.sourceOpen = false }) {
        SheetTitle("Mic source", "Pick the one that sounds best on your phone.") { Ui.sourceOpen = false }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in Store.SRC_LABELS.indices) {
                OptionRow(Store.SRC_LABELS[i], Store.SRC_HINTS[i], Store.micSrc == i) {
                    Store.micSrc = i
                    Store.settingsChanged()
                    Ui.sourceOpen = false
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun StopSheet() {
    Sheet(visible = Ui.stopOpen, onDismiss = { Ui.stopOpen = false }) {
        SheetTitle("Auto-stop", "Stop the app if no PC connects for this long.") { Ui.stopOpen = false }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in Store.STOP_OPTIONS) {
                OptionRow(if (m == 0) "Off" else "$m min", null, Store.autoStopMin == m) {
                    Store.autoStopMin = m
                    Store.save()
                    Ui.stopOpen = false
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun ResetDialog() {
    val p = P
    Overlay(visible = Ui.resetOpen, onDismiss = { Ui.resetOpen = false }) {
        T("Reset all settings?", 20, p.text, FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        T("Everything goes back to its default. Your saved EQ presets are kept.", 13, p.sub)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Cancel", Ic.CLOSE, Modifier.weight(1f)) { Ui.resetOpen = false }
            PillButton("Reset", Ic.RESET, Modifier.weight(1f), danger = true) {
                Store.resetAll()
                Ui.resetOpen = false
                Store.toast("Settings have been reset to default")
            }
        }
    }
}
