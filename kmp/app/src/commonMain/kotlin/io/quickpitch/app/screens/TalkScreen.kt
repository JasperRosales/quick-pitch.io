package io.quickpitch.app.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.quickpitch.app.AppState
import io.quickpitch.app.TalkRun
import io.quickpitch.app.TalkRun.Phase
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Inks
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.LocalPalette
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.PanelTitle
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.dark
import io.quickpitch.app.ui.outfitOf
import io.quickpitch.app.ui.skinOf
import io.quickpitch.core.Modes
import io.quickpitch.core.Partners
import io.quickpitch.core.Session
import io.quickpitch.core.count
import io.quickpitch.core.textFrom

/** Face to face with the partner. It wears the dark palette, like the stage. */
@Composable
fun TalkScreen(app: AppState, run: TalkRun) {
    CompositionLocalProvider(LocalPalette provides dark) { Talk(app, run) }
}

@Composable
private fun Talk(app: AppState, run: TalkRun) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(run) {
        run.begin()
        focus.requestFocus()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { run.pause() }
    val skin = skinOf(run.plan.modeId)
    val partner = Partners.name(run.mode)

    Box(Modifier.fillMaxSize().background(Look.colors.paper)) {
        Page(
            Modifier.focusRequester(focus).focusable().onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Spacebar -> run.toggle()
                    Key.Enter -> run.done()
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
            maxWidth = 760,
        ) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Icons.Close, "Leave without saving", onClick = app::back)
                Text(run.plan.topic, Modifier.weight(1f).padding(horizontal = 4.dp), style = Look.type.heading, maxLines = 1)
                Text("${run.number} of ${run.plan.questions}", style = Look.type.small, color = Look.colors.soft)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxHeight < 400.dp && maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                    Host(run, partner, Modifier.weight(1f).fillMaxHeight())
                    Words(run, partner, Modifier.weight(1.4f).fillMaxHeight())
                } else Column(Modifier.fillMaxSize()) {
                    Host(run, partner, Modifier.weight(1f).fillMaxWidth())
                    Words(run, partner, Modifier.weight(1.3f).fillMaxWidth())
                }
            }
            if (run.phase == Phase.Blocked) {
                SolidButton("Go back", Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), fill = skin.bright, on = Inks.ink, onClick = app::back)
            } else Controls(run)
        }
    }
}

/** Spout plays the partner: talking, thinking or all ears. */
@Composable
private fun Host(run: TalkRun, partner: String, modifier: Modifier) {
    val skin = skinOf(run.plan.modeId)
    val heard = run.heard.collectAsState()
    val mood = when (run.phase) {
        Phase.Opening -> Mood.Ready
        Phase.Thinking -> Mood.Think
        Phase.Speaking -> Mood.Tell
        Phase.Listening -> Mood.Listen
        Phase.Paused -> Mood.Sleep
        Phase.Blocked -> Mood.Worry
        Phase.Saving -> Mood.Proud
    }
    Column(modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            val size = minOf(maxWidth, maxHeight, 280.dp)
            Box(Modifier.size(size).clip(CircleShape).background(skin.ground), contentAlignment = Alignment.Center) {
                Spout(
                    mood, Modifier.size(size * .58f, size * .68f), outfitOf(run.plan.modeId), skin.on,
                    fill = { run.number / run.plan.questions.toFloat() },
                    voice = { if (run.phase == Phase.Listening) loudness(heard.value) else 0f },
                )
            }
        }
        Text(
            when (run.phase) {
                Phase.Opening -> "Opening the microphone"
                Phase.Thinking -> "$partner is thinking"
                Phase.Speaking -> "$partner is talking"
                Phase.Listening -> "Your turn. Take your time."
                Phase.Paused -> "Paused"
                Phase.Blocked -> "A live Q&A needs your voice"
                Phase.Saving -> "Working out your feedback"
            },
            Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Look.type.small, color = Look.colors.soft, align = TextAlign.Center,
        )
    }
}

/** The question, and underneath it your answer as it is heard. */
@Composable
private fun Words(run: TalkRun, partner: String, modifier: Modifier) {
    val heard = run.heard.collectAsState()
    val answer by remember(run) { derivedStateOf { if (run.lines.lastOrNull()?.partner == true) heard.value.textFrom(run.from) else run.lines.lastOrNull()?.text.orEmpty() } }
    val question = run.problem?.message ?: run.lines.lastOrNull { it.partner }?.text.orEmpty()
    val scroll = rememberScrollState()
    LaunchedEffect(answer) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.verticalScroll(scroll).padding(horizontal = 24.dp)) {
        AnimatedContent(question, transitionSpec = { fadeIn(tween(320, 120)) togetherWith fadeOut(tween(140)) }) { text ->
            Column {
                if (text.isNotEmpty() && run.problem == null) Text(partner, style = Look.type.small, color = skinOf(run.plan.modeId).bright)
                Text(text, Modifier.fillMaxWidth().padding(top = 4.dp), style = Look.type.title)
            }
        }
        if (answer.isNotBlank()) {
            Text("You", Modifier.padding(top = 20.dp), style = Look.type.small, color = Look.colors.soft)
            Text(answer, Modifier.padding(top = 4.dp, bottom = 12.dp), style = Look.type.reading)
        }
    }
}

@Composable
private fun Controls(run: TalkRun) {
    val skin = skinOf(run.plan.modeId)
    val heard = run.heard.collectAsState()
    val started by remember(run) { derivedStateOf { heard.value.count > run.from } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (run.phase == Phase.Paused) LineButton("Resume", Modifier.weight(1f)) { run.resume() }
        else LineButton("Pause", Modifier.weight(1f), Icons.Pause) { run.pause() }
        if (run.phase == Phase.Listening && started) SolidButton("That's it", Modifier.weight(1f), fill = skin.bright, on = Inks.ink) { run.done() }
        else SolidButton(if (run.phase == Phase.Saving) "Saving" else "Finish", Modifier.weight(1f), enabled = run.phase != Phase.Saving && run.phase != Phase.Opening, fill = skin.bright, on = Inks.ink) { run.finish() }
    }
}

/** The whole conversation, for the feedback page. */
@Composable
internal fun TalkLines(session: Session, modifier: Modifier = Modifier) {
    val partner = Partners.name(Modes.byId(session.take.modeId))
    Panel(modifier) {
        PanelTitle(Icons.Chat, "The conversation")
        for (line in session.talk) {
            Text(if (line.partner) partner else "You", Modifier.padding(top = 14.dp), style = Look.type.small, color = Look.colors.soft)
            Text(line.text, Modifier.padding(top = 2.dp), style = if (line.partner) Look.type.strong else Look.type.body)
        }
    }
}
