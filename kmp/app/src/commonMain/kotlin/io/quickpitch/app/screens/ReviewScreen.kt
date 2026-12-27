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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.quickpitch.app.AppState
import io.quickpitch.app.Plan
import io.quickpitch.app.Screen
import io.quickpitch.app.Tab
import io.quickpitch.app.sharedPoster
import io.quickpitch.app.sharedTopic
import io.quickpitch.app.ui.DeleteButton
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Inks
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.LineChart
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Outfit
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.PanelTitle
import io.quickpitch.app.ui.Reveal
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.Shapes
import io.quickpitch.app.ui.Skin
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.outfitOf
import io.quickpitch.app.ui.press
import io.quickpitch.app.ui.skinOf
import io.quickpitch.core.Feedback
import io.quickpitch.core.LEVELS_PER_SEC
import io.quickpitch.core.Library
import io.quickpitch.core.Material
import io.quickpitch.core.Metrics
import io.quickpitch.core.Modes
import io.quickpitch.core.PACE_WINDOW_SEC
import io.quickpitch.core.Score
import io.quickpitch.core.ScoreNames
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
            val side = session.take.stance?.let { "$it, " }.orEmpty()
            Result(session, "$side${app.platform.formatDate(session.createdAt)}", previous?.feedback?.overall, animate)
            if (feedback.strengths.isNotEmpty()) Reveal(2, animate) { Strengths(feedback.strengths, skinOf(session.take.modeId)) }
            Reveal(3, animate) { NextStep(feedback) }
            Reveal(5, animate) { Scores(feedback, animate) }
            if (feedback.metrics.pace.size >= 3) Reveal(7, animate) { Pace(feedback.metrics, animate) }
            materials.firstOrNull { it.id == session.materialId }?.let { Reveal(8, animate) { SlideTimes(session, it) } }
            if (session.take.words.isNotEmpty() || session.hasAudio) Reveal(9, animate) { Transcript(app, session) }
            Reveal(10, animate) { Questions(app, session) }
            if (session.take.words.isNotEmpty()) Reveal(11, animate) { Coach(app, session, settings.geminiKey.isNotBlank()) }
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (session.quick) LineButton("New topic", Modifier.weight(1f), Icons.Shuffle) { app.replace(Screen.Quick(session.take.modeId)) }
            else LineButton("History", Modifier.weight(1f)) { app.home(Tab.History) }
            SolidButton("Go again", Modifier.weight(1.2f)) { app.repeat(session) }
        }
    }
}

/** The poster comes back with your score on it, and Spout filled to match. */
@Composable
private fun Result(session: Session, about: String, before: Int?, animate: Boolean) {
    val feedback = session.feedback
    val overall = feedback.overall
    val skin = skinOf(session.take.modeId)
    val count = remember { Animatable(if (animate || overall == null) 0f else overall.toFloat()) }
    LaunchedEffect(overall) { if (overall != null) count.animateTo(overall.toFloat(), tween(1500, 350, Settle)) }
    val mood = when {
        overall == null -> Mood.Idle
        overall >= 75 -> Mood.Cheer
        overall >= 60 -> Mood.Proud
        else -> Mood.Encourage
    }
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().sharedPoster().clip(Shapes.poster).background(skin.ground).padding(top = 22.dp)) {
        Text(session.take.topic, Modifier.padding(horizontal = 24.dp).sharedTopic(session.take.topic), style = Look.type.title, color = skin.on)
        Text(about, Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp), style = Look.type.small, color = skin.on)
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 6.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(bottom = 22.dp)) {
                if (overall != null) Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Score $overall out of 100" }) {
                    Text(count.value.roundToInt().toString(), Modifier.alignByBaseline(), style = Look.type.poster.copy(fontSize = if (overall == 100) 64.sp else 92.sp, lineHeight = 100.sp, letterSpacing = (-4).sp), maxLines = 1, color = skin.on)
                    Text("/100", Modifier.alignByBaseline().padding(start = 8.dp), color = skin.on, maxLines = 1)
                }
                Text(feedback.headline, style = Look.type.heading, color = skin.on)
                if (overall != null && before != null) {
                    val change = overall - before
                    Text(
                        if (change > 0) "Up $change from last time" else if (change < 0) "Down ${-change} from last time" else "Same as last time",
                        Modifier.padding(top = 10.dp).clip(CircleShape).background(skin.on).padding(horizontal = 12.dp, vertical = 5.dp), style = Look.type.small, color = skin.ground,
                    )
                }
            }
            // No room for the megaphone beside a three-digit score.
            val outfit = outfitOf(session.take.modeId).takeIf { it != Outfit.Megaphone } ?: Outfit.None
            Spout(mood, Modifier.padding(bottom = 8.dp).size(138.dp, 172.dp), outfit, skin.on, fill = { if (overall == null) .5f else count.value / 100f })
        }
    }
}

@Composable
private fun Strengths(strengths: List<String>, skin: Skin) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (strength in strengths) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(skin.ground), contentAlignment = Alignment.Center) { Icon(Icons.Check, null, tint = skin.on, size = 16.dp) }
            Text(strength, Modifier.padding(start = 12.dp))
        }
    }
}

/** The one inverted block on the page, because it is the one thing to act on. */
@Composable
private fun NextStep(feedback: Feedback) {
    val colors = Look.colors
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp).fillMaxWidth().clip(Shapes.panel).background(colors.ink).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Target, null, tint = colors.accent)
            Text("Fix this next", Modifier.padding(start = 10.dp), style = Look.type.strong, color = colors.paper)
        }
        Text(feedback.focus, Modifier.padding(top = 12.dp), style = Look.type.heading, color = colors.paper)
        Row(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.paper.copy(alpha = .1f)).padding(14.dp)) {
            Icon(Icons.Clock, null, tint = colors.paper, size = 20.dp)
            Text("Drill: ${feedback.drill}", Modifier.padding(start = 10.dp), color = colors.paper)
        }
    }
}

private fun iconOf(score: String) = when (score) {
    ScoreNames.PACE -> Icons.Wave
    ScoreNames.CLARITY -> Icons.Chat
    ScoreNames.STRUCTURE -> Icons.Blocks
    ScoreNames.PERSUASION -> Icons.Megaphone
    ScoreNames.DELIVERY -> Icons.Mic
    else -> Icons.Clock
}

@Composable
private fun Scores(feedback: Feedback, animate: Boolean) {
    Panel(Modifier.padding(horizontal = 20.dp), PaddingValues(vertical = 20.dp)) {
        PanelTitle(Icons.Trend, "Scores", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp))
        val (measured, missing) = feedback.scores.partition { it.value != null }
        measured.forEachIndexed { i, score -> ScoreRow(score, score.value!!, i, animate, focus = score.tip.isNotEmpty() && score.tip == feedback.focus) }
        if (missing.isNotEmpty()) {
            Text(
                "Not enough speech to score ${missing.joinToString { it.name.lowercase() }}.",
                Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), color = Look.colors.soft,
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
    Row(
        Modifier.fillMaxWidth().then(if (score.tip.isEmpty()) Modifier else Modifier.press { open = !open }).padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (focus) colors.accent else colors.paper), contentAlignment = Alignment.Center) {
            Icon(iconOf(score.name), null, tint = if (focus) Inks.ink else colors.ink, size = 20.dp)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(score.name, Modifier.weight(1f), style = Look.type.strong)
                Text("$value/10", style = Look.type.strong)
                if (score.tip.isNotEmpty()) Icon(Icons.Down, if (open) "Hide advice" else "Show advice", Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = turn }, tint = colors.soft, size = 18.dp)
            }
            Canvas(Modifier.fillMaxWidth().padding(vertical = 7.dp).height(8.dp)) {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(colors.paper, cornerRadius = round)
                drawRoundRect(if (focus) colors.accent else colors.ink, size = Size(size.width * filled.value, size.height), cornerRadius = round)
            }
            Text(score.finding, style = Look.type.small, color = colors.soft)
            Expand(open) { Text(score.tip, Modifier.padding(top = 8.dp)) }
        }
    }
}

@Composable
private fun Pace(metrics: Metrics, animate: Boolean) {
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        PanelTitle(Icons.Wave, "Pace")
        LineChart(
            values = metrics.pace,
            range = 90..200,
            band = 130..160,
            description = "Pace from ${metrics.pace.min()} to ${metrics.pace.max()} words a minute, averaging ${metrics.wpm}",
            caption = { i -> if (i == null) "Shaded: 130 to 160 words a minute" else "${clock(i * PACE_WINDOW_SEC)}: ${metrics.pace[i]} words a minute" },
            modifier = Modifier.padding(top = 10.dp),
            animate = animate,
        )
    }
}

@Composable
private fun SlideTimes(session: Session, material: Material) {
    val metrics = session.feedback.metrics
    val seconds = metrics.segmentSeconds
    val colors = Look.colors
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        PanelTitle(Icons.Papers, material.title)
        metrics.scriptCoverage?.let { Text("You said about $it% of what's written.", Modifier.padding(top = 10.dp)) }
        if (seconds.size != material.segments.size) return@Panel
        val longest = seconds.max().coerceAtLeast(1f)
        material.segments.forEachIndexed { i, segment ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", Modifier.width(28.dp), color = colors.soft)
                Column(Modifier.weight(1f)) {
                    Text(segment.title.ifBlank { segment.body.lineSequence().firstOrNull().orEmpty() }, maxLines = 1)
                    Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp)) { drawRoundRect(colors.ink, size = Size(size.width * (seconds[i] / longest), size.height), cornerRadius = CornerRadius(size.height / 2)) }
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
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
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

    fun play(from: Float) {
        player.seek(from)
        position = from
        player.play()
        playing = true
    }

    Panel(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        PanelTitle(Icons.Chat, "What was heard") {
            if (loaded) Text("${clock(position.toInt())} / ${clock(session.take.elapsedSec.roundToInt())}", style = Look.type.small, color = colors.soft)
        }
        if (session.take.levels.size > 10) Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (loaded) {
                Box(
                    Modifier.padding(end = 14.dp).size(48.dp).press(label = if (playing) "Pause recording" else "Play recording") {
                        if (playing) player.pause() else player.play()
                        playing = !playing
                    }.semantics { contentDescription = if (playing) "Pause recording" else "Play recording" }.clip(CircleShape).background(colors.ink),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (playing) Icons.Pause else Icons.Play, null, tint = colors.paper) }
            }
            Voiceprint(session, { position }, Modifier.weight(1f).height(48.dp), if (loaded) ::play else null)
        }
        if (words.isEmpty()) {
            Text("No words were recognized.", color = colors.soft)
            return@Panel
        }
        BasicText(
            text,
            Modifier.drawBehind {
                    if (position <= 0f) return@drawBehind
                    val i = words.indexOfLast { it.start <= position }.takeIf { it >= 0 } ?: return@drawBehind
                    layout?.let { drawPath(it.getPathForRange(starts[i], starts[i] + words[i].text.length), colors.line) }
                }
                .pointerInput(loaded) {
                    if (loaded) detectTapGestures { tap ->
                        val offset = layout?.getOffsetForPosition(tap) ?: return@detectTapGestures
                        val i = starts.indexOfLast { it <= offset }.coerceIn(words.indices)
                        play(words[i].start)
                    }
                },
            style = Look.type.reading.copy(color = colors.ink),
            onTextLayout = { layout = it },
        )
    }
}

/** The whole pitch as sound: quiet and loud, with filler words marked. Tap or drag to jump around in it. */
@Composable
private fun Voiceprint(session: Session, position: () -> Float, modifier: Modifier, onSeek: ((Float) -> Unit)?) {
    val colors = Look.colors
    val levels = session.take.levels
    val seconds = levels.size / LEVELS_PER_SEC.toFloat()
    val slips = remember(session) { session.feedback.metrics.fillerIndices.mapNotNull { session.take.words.getOrNull(it)?.start } }
    Canvas(
        modifier.graphicsLayer {}.semantics { contentDescription = "Recording, ${clock(seconds.roundToInt())}, ${slips.size} filler words marked" }
            .pointerInput(onSeek) { if (onSeek != null) detectTapGestures { onSeek(it.x / size.width * seconds) } },
    ) {
        val step = 5.dp.toPx()
        val bar = 3.dp.toPx()
        val count = (size.width / step).toInt().coerceAtLeast(1)
        val now = position() / seconds
        for (i in 0 until count) {
            val from = i * levels.size / count
            val to = ((i + 1) * levels.size / count).coerceIn(from + 1, levels.size)
            var loud = 0
            for (k in from until to) loud = maxOf(loud, levels[k])
            val tall = ((loud - 25) / 65f).coerceIn(.08f, 1f) * size.height
            val slip = slips.any { it * LEVELS_PER_SEC >= from && it * LEVELS_PER_SEC < to }
            val color = if (slip) colors.accent else colors.ink
            val played = now <= 0f || i / count.toFloat() <= now
            drawRoundRect(color, Offset(i * step, (size.height - tall) / 2), Size(bar, tall), CornerRadius(bar / 2), alpha = if (played) 1f else .3f)
        }
    }
}

@Composable
private fun Questions(app: AppState, session: Session) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("They might ask", Modifier.semantics { heading() }, style = Look.type.title)
        Text("Tap one to answer it in $QUESTION_SECONDS seconds.", Modifier.padding(bottom = 4.dp), color = Look.colors.soft)
        for (question in session.feedback.questions) {
            Row(
                Modifier.fillMaxWidth().press {
                    app.perform(Plan(session.take.modeId, question, null, QUESTION_SECONDS, quick = true))
                }.clip(Shapes.control).background(Look.colors.wash).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Chat, null, size = 20.dp)
                Text(question, Modifier.weight(1f).padding(horizontal = 14.dp))
                Icon(Icons.Next, null, tint = Look.colors.soft, size = 20.dp)
            }
        }
    }
}

@Composable
private fun Coach(app: AppState, session: Session, hasKey: Boolean) {
    val ai = session.ai
    val waiting = app.coaching == session.id
    if (ai == null && !hasKey) return GeminiPanel(app, Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp))
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        if (ai == null) {
            LineButton(if (waiting) "Gemini is reading" else "Ask Gemini for a second opinion", Modifier.fillMaxWidth()) { app.askCoach(session) }
            Text(
                "Sends the transcript, topic and timing to Google. The recording stays here.",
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
