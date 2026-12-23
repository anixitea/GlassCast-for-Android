package com.glasscast.app.ui.scenery

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.Background
import kotlinx.coroutines.delay

/**
 * What the pages have behind them, as the settings and the weather have it, or
 * null with nothing there. [dark] is the app's own choice of light or dark: a
 * sky has its own ([com.glasscast.app.data.Sky.dark]).
 *
 * The weather is looked at while the app is on the screen, and only when this
 * needs it. Until there's one to show there's no picture.
 */
@Composable
fun rememberBackground(app: GlassCastApp, dark: Boolean): Wish? {
    val background by app.settings.background.collectAsStateWithLifecycle()
    val real by app.settings.weatherReal.collectAsStateWithLifecycle()
    if (background == Background.NONE) return null
    if (background != Background.WEATHER) return Wish(background, null, real = false, dark = dark)
    val held by app.settings.weatherSky.collectAsStateWithLifecycle()
    val live by app.weather.sky.collectAsStateWithLifecycle()
    val screen = LocalLifecycleOwner.current
    LaunchedEffect(held == null, screen) {
        if (held == null) screen.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                app.weather.look()
                delay(60_000)
            }
        }
    }
    val sky = held ?: live ?: return null
    return Wish(Background.WEATHER, sky, real, sky.dark)
}

/** Whether the phone has asked for quiet: Battery Saver, or animations turned off. */
@Composable
internal fun rememberCalm(): Boolean {
    val context = LocalContext.current
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val heard = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                saving = power?.isPowerSaveMode == true
            }
        }
        context.registerReceiver(heard, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { runCatching { context.unregisterReceiver(heard) } }
    }
    return saving || !ValueAnimator.areAnimatorsEnabled()
}
