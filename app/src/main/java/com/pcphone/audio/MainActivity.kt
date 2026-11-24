package com.pcphone.audio

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var pendingStart = false

    private val permAll = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] == true) startSvc()
        else Store.toast("Microphone permission is needed")
    }
    private val permMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Store.toast("Microphone permission is needed")
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AColor.TRANSPARENT
        window.navigationBarColor = AColor.TRANSPARENT
        setContent { Root(onToggle = { toggle() }, onRequestMic = { requestMic() }) }
    }

    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toggle() {
        if (Store.conn != 0) {
            stopService(Intent(this, AudioService::class.java))
            Store.conn = 0
            return
        }
        if (!hasMic()) {
            permAll.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
            return
        }
        startSvc()
    }

    private fun requestMic() {
        if (!hasMic()) permMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startSvc() {
        startForegroundService(Intent(this, AudioService::class.java))
    }

    fun setKeepOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun Root(onToggle: () -> Unit, onRequestMic: () -> Unit) {
    val sysDark = isSystemInDarkTheme()
    val dark = when (Store.theme) { 0 -> false; 1 -> true; else -> sysDark }
    val pal = if (dark) DarkPal else LightPal

    LaunchedEffect(Unit) {
        while (true) {
            Live.pull()
            delay(50)
        }
    }

    val view = LocalView.current
    SideEffect {
        val w = (view.context as? ComponentActivity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
        (view.context as? MainActivity)?.setKeepOn(Store.keepScreen && Live.conn == 2)
    }

    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        val pm = ctx.getSystemService(PowerManager::class.java)
        Live.powerSave = pm?.isPowerSaveMode == true
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                Live.powerSave = pm?.isPowerSaveMode == true
            }
        }
        ctx.registerReceiver(r, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { ctx.unregisterReceiver(r) }
    }
    LaunchedEffect(Unit) {
        delay(1500)
        Ui.introDone = true
    }

    var tab by remember { mutableIntStateOf(0) }
    val homeScroll = rememberScrollState()
    val micScroll = rememberScrollState()
    val setScroll = rememberScrollState()

    BackHandler(enabled = Ui.anyOpen() || tab != 0) {
        if (!Ui.closeTop()) tab = 0
    }

    CompositionLocalProvider(LocalPal provides pal) {
        Box(Modifier.fillMaxSize().background(pal.bg)) {
            for (i in 0..2) {
                val a by animateFloatAsState(if (tab == i) 1f else 0f, tween(180), label = "pg$i")
                if (tab == i || a > 0.005f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = a }
                            .then(
                                if (tab == i) Modifier
                                else Modifier.pointerInput(Unit) {      // old page fades out and ignores touches
                                    awaitPointerEventScope {
                                        while (true) {
                                            val e = awaitPointerEvent(PointerEventPass.Initial)
                                            e.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            )
                    ) {
                        when (i) {
                            0 -> HomePage(homeScroll, onToggle)
                            1 -> MicPage(micScroll, onRequestMic)
                            else -> SettingsPage(setScroll)
                        }
                    }
                }
            }
            NavDock(
                tab, { tab = it },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)
            )
            EqSheet()
            CalibrationSheet()
            VoiceSheet()
            SourceSheet()
            StopSheet()
            SavePresetDialog()
            DeletePresetDialog()
            ResetDialog()
            ToastHost()
        }
    }
}
