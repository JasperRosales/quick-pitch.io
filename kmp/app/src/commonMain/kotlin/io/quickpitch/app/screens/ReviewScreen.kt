package io.quickpitch.app.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.quickpitch.app.AppState
import io.quickpitch.app.Plan
import io.quickpitch.app.Screen
import io.quickpitch.app.Tab
import io.quickpitch.app.sharedTopic
import io.quickpitch.app.ui.DeleteButton
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Label
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.LineChart
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Reveal
import io.quickpitch.app.ui.Rule
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.press
import io.quickpitch.core.Feedback
import io.quickpitch.core.Library
import io.quickpitch.core.Material
import io.quickpitch.core.Metrics
import io.quickpitch.core.Modes
import io.quickpitch.core.PACE_WINDOW_SEC
import io.quickpitch.core.Score
import io.quickpitch.core.Session
import io.quickpitch.core.clock
import kotlin.math.roundToInt

private const val QUESTION_SECONDS = 45

@Composable
fun ReviewScreen(app: AppState, sessionId: String, fresh: Boolean) {
    val sessions by app.library.sessions.collectAsState()
    val session = sessions.firstOrNull { it.id == sessionId } ?: return
    val settings by app.library.settings.collectAsState()
    val materials by app.library.materials.collectAsState()
    val feedback = session.feedback
    val previous = remember(sessions, session) { app.library.previous(session) }
    // The entrance plays once, not again after a rotation or on the way back.
    val animate = rememberSaveable { fresh }

    Page {
        TopBar(Modes.byId(session.take.modeId).name, onBack = app::back, icon = if (fresh) Icons.Close else Icons.Back) {
            DeleteButton("Delete this pitch") { app.delete(session) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(session.take.topic, Modifier.sharedTopic(session.take.topic), style = Look.type.title)
                val side = session.take.stance?.let { "$it, " }.orEmpty()
                Text("$side${app.platform.formatDate(session.createdAt)}", Modifier.padding(top = 6.dp), style = Look.type.small, color = Look.colors.soft)
            }
            Reveal(1, animate) { Overall(feedback, previous?.feedback?.overall, animate) }
            Reveal(3, animate) { NextStep(feedback) }
            Reveal(5, animate) { Scores(feedback, animate) }
            if (feedback.metrics.pace.size >= 3) Reveal(7, animate) { Pace(feedback.metrics, animate) }
            materials.firstOrNull { it.id == session.materialId }?.let { Reveal(8, animate) { SlideTimes(session, it) } }
            if (session.take.words.isNotEmpty() || session.hasAudio) Reveal(9, animate) { Transcript(app, session) }
            Reveal(10, animate) { Questions(app, session) }
            if (session.take.words.isNotEmpty()) Reveal(11, animate) { Coach(app, session, settings.geminiKey.isNotBlank()) }
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (session.quick) LineButton("New topic", Modifier.weight(1f), Icons.Shuffle) { app.replace(Screen.Quick(session.take.modeId)) }
            else LineButton("History", Modifier.weight(1f)) { app.home(Tab.History) }
            SolidButton("Go again", Modifier.weight(1.2f)) { app.repeat(session) }
        }
    }
}

@Composable
private fun Overall(feedback: Feedback, before: Int?, animate: Boolean) {
    val overall = feedback.overall
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        if (overall != null) {
            val count = remember { Animatable(if (animate) 0f else overall.toFloat()) }
            LaunchedEffect(overall) { count.animateTo(overall.toFloat(), tween(1300, 200, Settle)) }
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Score $overall out of 100" }) {
                Text(count.value.roundToInt().toString(), Modifier.alignByBaseline(), style = Look.type.digits.copy(fontSize = 96.sp, lineHeight = 104.sp, letterSpacing = (-5).sp))
                Text("/100", Modifier.alignByBaseline().padding(start = 10.dp), color = Look.colors.soft)
            }
        }
        Text(feedback.headline, style = Look.type.heading)
        if (overall != null && before != null) {
            val change = overall - before
            Text(
                if (change > 0) "Up $change from last time" else if (change < 0) "Down ${-change} from last time" else "Same score as last time",
                Modifier.padding(top = 4.dp), color = Look.colors.soft,
            )
        }
        for (strength in feedback.strengths) Row(Modifier.padding(top = 10.dp)) {
            Icon(Icons.Check, null, size = 20.dp)
            Text(strength, Modifier.padding(start = 10.dp))
        }
    }
}

/** The one inverted block on the page, because it is the one thing to act on. */
@Composable
private fun NextStep(feedback: Feedback) {
    val colors = Look.colors
    Column(Modifier.padding(20.dp).fillMaxWidth().background(colors.ink).padding(20.dp)) {
        Text("Fix this next", style = Look.type.small, color = colors.paper.copy(alpha = .7f))
        Text(feedback.focus, Modifier.padding(top = 8.dp), style = Look.type.heading, color = colors.paper)
        Text("Drill: ${feedback.drill}", Modifier.padding(top = 14.dp), color = colors.paper.copy(alpha = .85f))
    }
}

@Composable
private fun Scores(feedback: Feedback, animate: Boolean) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Label("Scores")
        val (measured, missing) = feedback.scores.partition { it.value != null }
        measured.forEachIndexed { i, score -> ScoreRow(score, score.value!!, i, animate, focus = score.tip.isNotEmpty() && score.tip == feedback.focus) }
        if (missing.isNotEmpty()) {
            Text(
                "Not enough speech to score ${missing.joinToString { it.name.lowercase() }}.",
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = Look.colors.soft,
            )
        }
    }
}

@Composable
private fun ScoreRow(score: Score, value: Int, order: Int, animate: Boolean, focus: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = Look.colors
    val filled = remember { Animatable(if (animate) 0f else value / 10f) }
    LaunchedEffect(value) { filled.animateTo(value / 10f, tween(900, if (animate) 500 + order * 70 else 0, Settle)) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(300, easing = Settle))
    Column(
        Modifier.fillMaxWidth().then(if (score.tip.isEmpty()) Modifier else Modifier.press { open = !open }).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(score.name, Modifier.weight(1f), style = Look.type.strong)
            Text("$value/10", style = Look.type.strong)
            if (score.tip.isNotEmpty()) Icon(Icons.Down, if (open) "Hide advice" else "Show advice", Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = turn }, tint = colors.soft, size = 18.dp)
        }
        Canvas(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(4.dp)) {
            drawRect(colors.line)
            drawRect(if (focus) colors.accent else colors.ink, size = Size(size.width * filled.value, size.height))
        }
        Text(score.finding, color = colors.soft)
        Expand(open) { Text(score.tip, Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun Pace(metrics: Metrics, animate: Boolean) {
    Column(Modifier.padding(vertical = 16.dp)) {
        Label("Pace")
        LineChart(
            values = metrics.pace,
            range = 90..200,
            band = 130..160,
            description = "Pace from ${metrics.pace.min()} to ${metrics.pace.max()} words a minute, averaging ${metrics.wpm}",
            caption = { i -> if (i == null) "Shaded: 130 to 160 words a minute" else "${clock(i * PACE_WINDOW_SEC)}: ${metrics.pace[i]} words a minute" },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            animate = animate,
        )
    }
}

@Composable
private fun SlideTimes(session: Session, material: Material) {
    val metrics = session.feedback.metrics
    val seconds = metrics.segmentSeconds
    val colors = Look.colors
    Column(Modifier.padding(vertical = 16.dp)) {
        Label(material.title)
        metrics.scriptCoverage?.let { Text("You said about $it% of what's written.", Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
        if (seconds.size != material.segments.size) return@Column
        val longest = seconds.max().coerceAtLeast(1f)
        material.segments.forEachIndexed { i, segment ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", Modifier.width(28.dp), color = colors.soft)
                Column(Modifier.weight(1f)) {
                    Text(segment.title.ifBlank { segment.body.lineSequence().firstOrNull().orEmpty() }, maxLines = 1)
                    Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp)) { drawRect(colors.ink, size = Size(size.width * (seconds[i] / longest), size.height)) }
                }
                Text(if (seconds[i] < .5f) "skipped" else clock(seconds[i].roundToInt()), Modifier.padding(start = 12.dp), color = colors.soft)
            }
        }
    }
}

/** Every word as it was heard. Fillers are underlined; tap a word to hear it. */
@Composable
private fun Transcript(app: AppState, session: Session) {
    val player = app.platform.player
    val colors = Look.colors
    var loaded by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(session.id) { if (session.hasAudio) loaded = player.load(Library.audioKey(session.id)) }
    DisposableEffect(session.id) { onDispose { player.release() } }
    LaunchedEffect(playing) {
        while (playing) withFrameNanos {
            position = player.position
            if (!player.playing) playing = false
        }
    }

    val words = session.take.words
    val starts = remember(words) { words.runningFold(0) { at, word -> at + word.text.length + 1 } }
    val fillers = remember(session) { session.feedback.metrics.fillerIndices.toSet() }
    val text = remember(words, fillers, colors) {
        buildAnnotatedString {
            words.forEachIndexed { i, word ->
                if (i in fillers) withStyle(SpanStyle(color = colors.accent, textDecoration = TextDecoration.Underline)) { append(word.text) } else append(word.text)
                append(' ')
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Column(Modifier.padding(vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("What was heard", Modifier.weight(1f))
            if (loaded) {
                Text(clock(position.toInt()), style = Look.type.small, color = colors.soft)
                IconButton(if (playing) Icons.Pause else Icons.Play, if (playing) "Pause recording" else "Play recording") {
                    if (playing) player.pause() else player.play()
                    playing = !playing
                }
            }
        }
        if (words.isEmpty()) {
            Text("No words were recognised.", Modifier.padding(horizontal = 20.dp), color = colors.soft)
            return@Column
        }
        BasicText(
            text,
            Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                .drawBehind {
                    if (position <= 0f) return@drawBehind
                    val i = words.indexOfLast { it.start <= position }.takeIf { it >= 0 } ?: return@drawBehind
                    layout?.let { drawPath(it.getPathForRange(starts[i], starts[i] + words[i].text.length), colors.line) }
                }
                .pointerInput(loaded) {
                    if (loaded) detectTapGestures { tap ->
                        val offset = layout?.getOffsetForPosition(tap) ?: return@detectTapGestures
                        val i = starts.indexOfLast { it <= offset }.coerceIn(words.indices)
                        player.seek(words[i].start)
                        position = words[i].start
                        player.play()
                        playing = true
                    }
                },
            style = Look.type.reading.copy(color = colors.ink),
            onTextLayout = { layout = it },
        )
    }
}

@Composable
private fun Questions(app: AppState, session: Session) {
    Column(Modifier.padding(vertical = 16.dp)) {
        Label("They might ask. Tap one to answer it in $QUESTION_SECONDS seconds.")
        Column(Modifier.padding(horizontal = 20.dp)) {
            for (question in session.feedback.questions) {
                Row(
                    Modifier.fillMaxWidth().press {
                        app.perform(Plan(session.take.modeId, question, null, QUESTION_SECONDS, quick = true))
                    }.heightIn(min = 56.dp).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(question, Modifier.weight(1f))
                    Icon(Icons.Next, null, tint = Look.colors.soft)
                }
                Rule()
            }
        }
    }
}

@Composable
private fun Coach(app: AppState, session: Session, hasKey: Boolean) {
    val ai = session.ai
    val waiting = app.coaching == session.id
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        if (ai == null) {
            LineButton(if (waiting) "Gemini is reading" else if (hasKey) "Ask Gemini for a second opinion" else "Add a Gemini key", Modifier.fillMaxWidth()) {
                if (hasKey) app.askCoach(session) else app.open(Screen.Preferences)
            }
            Text(
                if (hasKey) "Sends this transcript to Google. The recording stays here." else "Optional. For written feedback from Google's AI.",
                Modifier.padding(top = 8.dp), style = Look.type.small, color = Look.colors.soft,
            )
        } else {
            Text("Gemini's opinion", style = Look.type.small, color = Look.colors.soft)
            Text(ai.summary, Modifier.padding(top = 8.dp), style = Look.type.reading)
            for (score in ai.scores) Column(Modifier.padding(top = 16.dp)) {
                Row {
                    Text(score.name, Modifier.weight(1f), style = Look.type.strong)
                    score.value?.let { Text("$it/10", style = Look.type.strong) }
                }
                Text(score.finding, Modifier.padding(top = 4.dp), color = Look.colors.soft)
            }
        }
    }
}
