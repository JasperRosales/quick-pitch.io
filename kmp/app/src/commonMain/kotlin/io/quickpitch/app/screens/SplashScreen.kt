package io.quickpitch.app.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.sharedPoster
import io.quickpitch.app.ui.Inks
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.rememberPuppet
import io.quickpitch.app.ui.skinOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * About a second of Spout filling up, then the whole screen shrinks into the first poster. Spout stands where
 * Android's own launch screen draws the icon, so one turns into the other. A tap skips it.
 */
@Composable
fun SplashScreen(app: AppState) {
    val juice = remember { Animatable(.45f) }
    val name = remember { Animatable(0f) }
    var full by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val mood = if (full) Mood.Excited else Mood.Idle
    val puppet = rememberPuppet(mood)
    LaunchedEffect(Unit) {
        launch { name.animateTo(1f, tween(480, 180, Settle)) }
        juice.animateTo(.86f, tween(620, 120, Settle))
        full = true
        puppet.poke()
        delay(420)
        done = true
    }
    // Saved pitches usually load long before this, but home must not appear without them.
    LaunchedEffect(done, app.ready) { if (done && app.ready) app.enter() }

    Box(
        Modifier.fillMaxSize().sharedPoster().background(skinOf("business").ground).pointerInput(Unit) { detectTapGestures { done = true } },
        contentAlignment = Alignment.Center,
    ) {
        Spout(mood, Modifier.offset(12.4.dp, (-12).dp).size(167.dp, 200.dp), limb = Inks.ink, fill = { juice.value }, puppet = puppet)
        Text(
            "Quick Pitch", Modifier.offset(y = 145.dp).graphicsLayer {
                alpha = name.value
                translationY = (1 - name.value) * 18.dp.toPx()
            },
            style = Look.type.poster, color = Inks.ink,
        )
    }
}
