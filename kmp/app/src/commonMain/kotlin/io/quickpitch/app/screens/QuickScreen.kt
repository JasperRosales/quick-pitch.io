package io.quickpitch.app.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Plan
import io.quickpitch.app.sharedTopic
import io.quickpitch.app.ui.Choices
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Label
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.fadeEdges
import io.quickpitch.core.Mode
import io.quickpitch.core.Modes
import io.quickpitch.core.Prompt
import io.quickpitch.core.clock
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val SPIN = 14
private val reelHeight = 168.dp
private val Brake = CubicBezierEasing(.1f, .7f, .1f, 1f)

private class Deal(val prompt: Prompt, val reel: List<String>)

private fun deal(app: AppState, modeId: String?): Deal {
    val mode = modeId?.let(Modes::byId) ?: Modes.all.random()
    val prompt = app.topics.draw(mode)
    return Deal(prompt, app.topics.decoys(mode, SPIN) + prompt.topic)
}

/** Deals a random topic, gives you a moment to think, then puts you on stage. */
@Composable
fun QuickScreen(app: AppState, modeId: String?) {
    val prepSeconds = app.library.settings.collectAsState().value.prepSeconds
    var deal by remember { mutableStateOf(deal(app, modeId)) }
    val mode = deal.prompt.mode
    var seconds by remember(mode) { mutableIntStateOf(mode.defaultDuration) }
    val spin = remember { Animatable(0f) }
    val prep = remember { Animatable(1f) }
    var landed by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    fun start() = app.perform(Plan(mode.id, deal.prompt.topic, deal.prompt.stance, seconds, quick = true), replacing = true)

    LaunchedEffect(Unit) { app.warmUp() }
    LaunchedEffect(deal) {
        landed = false
        prep.snapTo(1f)
        spin.snapTo(0f)
        spin.animateTo(SPIN.toFloat(), tween(1900, easing = Brake))
        landed = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (prepSeconds > 0) {
            prep.animateTo(0f, tween(prepSeconds * 1000, easing = LinearEasing))
            start()
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { spin.value.roundToInt() }.collect { if (it in 1 until SPIN) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }

    Page {
        TopBar(mode.name, onBack = app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            Reel(deal, spin, landed)
            Expand(landed) {
                Column {
                    deal.prompt.stance?.let { stance ->
                        Text("You're arguing ${stance.lowercase()} it.", Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp), style = Look.type.heading, color = Look.colors.accent)
                    }
                    Label("How long")
                    Choices(mode.durations, seconds, ::clock, Modifier.padding(top = 8.dp, bottom = 24.dp)) { seconds = it }
                    Label("A shape to lean on")
                    Outline(mode)
                }
            }
        }
        val left by remember(prepSeconds) { derivedStateOf { ceil(prep.value * prepSeconds).toInt() } }
        val colors = Look.colors
        Column(
            Modifier.padding(20.dp).drawBehind {
                if (prepSeconds > 0 && landed) drawRect(colors.accent, Offset(0f, -8.dp.toPx()), Size(size.width * prep.value, 2.dp.toPx()))
            },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LineButton("Another", Modifier.weight(1f), Icons.Shuffle) { deal = deal(app, modeId) }
                SolidButton(if (prepSeconds > 0 && landed) "Start (${clock(left)})" else "Start", Modifier.weight(1.4f), enabled = landed) { start() }
            }
        }
    }
}

/** Only the finished topic is announced; the ones flying past are decoration. */
@Composable
private fun Reel(deal: Deal, spin: Animatable<Float, *>, landed: Boolean) {
    Box(
        Modifier.fillMaxWidth().height(reelHeight).fadeEdges(Look.colors.paper, 20.dp, 20.dp).clipToBounds().padding(horizontal = 20.dp)
            .clearAndSetSemantics { contentDescription = if (landed) deal.prompt.topic else "Choosing a topic" },
    ) {
        deal.reel.forEachIndexed { i, topic ->
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val distance = i - spin.value
                    translationY = distance * size.height
                    // Off-screen rows cost nothing, and passing rows stay faint so the last one lands.
                    alpha = if (distance <= -1f || distance >= 1f) 0f else if (i == SPIN) 1f else .35f
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(topic, if (i == SPIN) Modifier.sharedTopic(topic) else Modifier, style = Look.type.display, maxLines = 4)
            }
        }
    }
}

@Composable
fun Outline(mode: Mode, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (section in mode.sections) Row {
            Text(section.name, Modifier.width(116.dp), style = Look.type.strong)
            Text(section.prompt, Modifier.weight(1f), color = Look.colors.soft)
        }
    }
}
