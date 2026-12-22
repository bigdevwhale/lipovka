package app.lipovka.ui

import androidx.activity.compose.LocalActivity
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lipovka.R
import app.lipovka.ui.art.EveningScene
import app.lipovka.ui.art.PixelView
import app.lipovka.ui.theme.C
import app.lipovka.ui.theme.T
import kotlinx.coroutines.delay

/** Listening to the post office before sleep: until [until] (by the phone's running clock), then [over] and silent. */
data class Sleep(val until: Long, val over: Boolean = false) {
    companion object {
        /** The stretches offered, in minutes. */
        val MINUTES = listOf(15, 30, 60)

        fun of(minutes: Int) = Sleep(SystemClock.elapsedRealtime() + minutes * 60_000L)
    }
}

/** The last stretch of the listening, over which the sounds die away. */
private const val FADE_MS = 60_000L

/**
 * The night screen: the evening table with the lamp out, almost black, while the clock ticks and the stove crackles.
 * Android plays on only for an app in sight, so the screen is kept on at its lowest light until the time is up;
 * then the sounds have died away, the screen is let go, and the phone falls asleep by itself. A tap wakes the village.
 */
@Composable
fun SleepScreen(home: Home, sleep: Sleep, onEnd: () -> Unit, onWake: () -> Unit) {
    var left by remember(sleep.until) { mutableIntStateOf(minutesLeft(sleep.until)) }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(sleep) {
        while (!sleep.over) {
            val ms = sleep.until - SystemClock.elapsedRealtime()
            Ambience.volume = (ms.toFloat() / FADE_MS).coerceIn(0f, 1f)
            left = minutesLeft(sleep.until)
            if (ms <= 0) { end(); break }
            delay(minOf(ms, 1_000L))
        }
    }
    val window = LocalActivity.current?.window
    DisposableEffect(window, sleep.over) {
        if (!sleep.over) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(window) {
        fun light(v: Float) = window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = v } }
        light(.01f)
        onDispose { light(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    }
    BackHandler(onBack = onWake)
    val scene = remember(home.env) { EveningScene(home.env, lit = false) }
    Column(
        Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, null, onClick = onWake),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        if (!sleep.over) {
            PixelView(scene, Modifier.fillMaxWidth().alpha(.35f))
            Text(pluralStringResource(R.plurals.sleep_left, left, left), style = T.Sub.copy(color = C.muted))
            Text(stringResource(R.string.sleep_wake), style = T.Small.copy(color = C.muted, textAlign = TextAlign.Center), modifier = Modifier.padding(horizontal = 24.dp))
        }
    }
}

private fun minutesLeft(until: Long): Int = ((until - SystemClock.elapsedRealtime() + 59_999) / 60_000).toInt().coerceAtLeast(0)
