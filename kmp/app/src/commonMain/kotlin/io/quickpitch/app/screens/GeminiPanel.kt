package io.quickpitch.app.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.quickpitch.app.AppState
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.PanelTitle
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.core.GeminiKey

private enum class Step { Start, Waiting, Checking, Connected }

/** Gets the speaker connected to Gemini with as little typing as Google allows: one tap out, one copy, and back. */
@Composable
fun GeminiPanel(app: AppState, modifier: Modifier = Modifier) {
    val link = app.gemini
    val key = app.library.settings.collectAsState().value.geminiKey
    val browser = LocalUriHandler.current
    val window = LocalWindowInfo.current
    // An iPhone keeps its window focused while another app is in front, so ask the lifecycle as well.
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(window) { snapshotFlow { window.isWindowFocused && state == Lifecycle.State.RESUMED }.collect(link::focus) }

    fun openPage() {
        if (runCatching { browser.openUri(GeminiKey.PAGE) }.isSuccess) link.opened() else link.failedToOpen()
    }

    val step = when {
        link.checking -> Step.Checking
        key.isNotBlank() -> Step.Connected
        link.waiting -> Step.Waiting
        else -> Step.Start
    }
    Panel(modifier) {
        PanelTitle(Icons.Key, "Gemini")
        AnimatedContent(step, transitionSpec = { fadeIn(tween(260, 120)) togetherWith fadeOut(tween(120)) }) { now ->
            Column {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text(
                            when (now) {
                                Step.Start -> "Get your free key"
                                Step.Waiting -> "Waiting for your key"
                                Step.Checking -> "Checking your key"
                                Step.Connected -> "Connected"
                            },
                            style = Look.type.heading,
                        )
                        Text(
                            when (now) {
                                Step.Start -> link.note ?: "Google's AI gives you written feedback and new topics, whenever you ask."
                                Step.Waiting -> link.note ?: "Copy it on Google's page, then come back. I'll pick it up for you."
                                Step.Checking -> "Asking Google if it works."
                                Step.Connected -> "Your key ending in ${key.takeLast(4)} is saved on this device, without encryption."
                            },
                            Modifier.padding(top = 4.dp), color = Look.colors.soft,
                        )
                    }
                    Spout(
                        when (now) {
                            Step.Start -> Mood.Idle
                            Step.Waiting -> Mood.Listen
                            Step.Checking -> Mood.Think
                            Step.Connected -> Mood.Cheer
                        },
                        Modifier.size(84.dp, 100.dp), fill = { if (now == Step.Connected) .9f else .45f },
                    )
                }
                if (now == Step.Start && !link.typing) Steps()
                if (link.typing && now != Step.Connected) TypedKey(enabled = now != Step.Checking, onConnect = link::connect)
                when (now) {
                    Step.Start -> {
                        SolidButton("Get my free key", Modifier.fillMaxWidth().padding(top = 16.dp), Icons.Key, onClick = ::openPage)
                        LineButton("I already have one", Modifier.fillMaxWidth().padding(top = 8.dp), fill = Look.colors.paper) { link.pickUp(asked = true) }
                        Text(
                            "Opens Google AI Studio, which is for ages 18 and up. If your school account is blocked, use a personal one.",
                            Modifier.padding(top = 12.dp), style = Look.type.small, color = Look.colors.soft,
                        )
                    }
                    Step.Waiting -> {
                        SolidButton("Paste my key", Modifier.fillMaxWidth().padding(top = 16.dp)) { link.pickUp(asked = true) }
                        LineButton("Open the page again", Modifier.fillMaxWidth().padding(top = 8.dp), fill = Look.colors.paper, onClick = ::openPage)
                    }
                    Step.Checking -> Unit
                    Step.Connected -> LineButton("Disconnect", Modifier.fillMaxWidth().padding(top = 16.dp), fill = Look.colors.paper, onClick = link::disconnect)
                }
            }
        }
    }
}

@Composable
private fun Steps() {
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((i, text) in listOf("Sign in with Google", "Copy your key", "Come back here").withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(Look.colors.paper), contentAlignment = Alignment.Center) { Text("${i + 1}", style = Look.type.strong) }
            Text(text, Modifier.padding(start = 12.dp))
        }
    }
}

/** For keys that can't be picked up from the clipboard. */
@Composable
private fun TypedKey(enabled: Boolean, onConnect: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(
            typed, { typed = it }, "Your key", Modifier.weight(1f).padding(end = 12.dp),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        )
        SolidButton("Connect", enabled = enabled && typed.isNotBlank()) { onConnect(typed) }
    }
}
