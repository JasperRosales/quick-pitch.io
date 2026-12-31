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
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
import io.quickpitch.app.ui.OneLine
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
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.Feedback
import io.quickpitch.core.FeedbackEngine
import io.quickpitch.core.LEVELS_PER_SEC
import io.quickpitch.core.Library
import io.quickpitch.core.Material
import io.quickpitch.core.Metrics
import io.quickpitch.core.Modes
import io.quickpitch.core.PACE_WINDOW_SEC
import io.quickpitch.core.Score
import io.quickpitch.core.ScoreNames
import io.quickpitch.core.Session
import io.quickpitch.core.Slip
import io.quickpitch.core.SlipKind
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
    val playback = rememberPlayback(app, session)

    Page {
        TopBar(Modes.byId(session.take.modeId).name, onBack = app::back, icon = if (fresh) Icons.Close else Icons.Back) {
            DeleteButton("Delete this pitch") { app.delete(session) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val side = session.take.stance?.let { "$it, " }.orEmpty()
            Result(session, "$side${app.platform.formatDate(session.createdAt)}", previous?.feedback?.takeIf { it.rules == feedback.rules }?.overall, animate)
            if (feedback.strengths.isNotEmpty()) Reveal(2, animate) { Strengths(feedback.strengths, skinOf(session.take.modeId)) }
            Reveal(3, animate) { NextStep(feedback) }
            Reveal(5, animate) { Scores(feedback, animate) }
            if (feedback.metrics.slips.isNotEmpty()) Reveal(6, animate) { Slips(feedback.metrics.slips, playback) }
            if (feedback.metrics.pace.size >= 3) Reveal(7, animate) { Pace(feedback.metrics, animate) }
            materials.firstOrNull { it.id == session.materialId }?.let { Reveal(8, animate) { SlideTimes(session, it) } }
            if (session.talk.isNotEmpty()) Reveal(8, animate) { TalkLines(session, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) }
            if (session.take.words.isNotEmpty() || session.hasAudio) Reveal(9, animate) { Transcript(session, playback) }
            if (session.talk.isEmpty()) Reveal(10, animate) { Questions(app, session) }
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
                if (overall != null) Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Score $overall out of 100" }) {
                    // Big enough for anyone already. With larger text on top of that, it wouldn't fit beside Spout.
                    val (tall, line) = with(LocalDensity.current) { (if (overall == 100) 64.dp else 92.dp).toSp() to 100.dp.toSp() }
                    Text(count.value.roundToInt().toString(), style = Look.type.poster.copy(fontSize = tall, lineHeight = line, letterSpacing = (-.04).em), maxLines = 1, color = skin.on)
                    Text("out of 100", style = Look.type.small, color = skin.on)
                }
                Text(feedback.headline, Modifier.padding(top = 6.dp), style = Look.type.heading, color = skin.on)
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
        feedback.scores.firstOrNull { it.tip == feedback.focus }?.let { Text(it.finding, Modifier.padding(top = 12.dp), color = colors.paper.copy(alpha = .75f)) }
        Text(feedback.focus, Modifier.padding(top = 8.dp), style = Look.type.heading, color = colors.paper)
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
        for ((why, names) in missing.groupBy({ it.finding }, { it.name.lowercase() })) {
            Text("$why Not scored: ${names.joinToString()}.", Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), color = Look.colors.soft)
        }
        val metrics = feedback.metrics
        if (metrics.words >= FeedbackEngine.MIN_WORDS && metrics.unsure * 8 >= metrics.words) {
            Text(
                "About ${metrics.unsure * 100 / metrics.words}% of the words were hard to make out, so take this as a rough guide. It helps to hold the phone closer, or to find a quieter room.",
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
                OneLine(score.name, Modifier.weight(1f))
                Text("$value/10", Modifier.padding(start = 8.dp), style = Look.type.strong)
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

/** The recording, shared by everything on the page that can play a part of it. */
private class Playback(private val player: AudioPlayer) {
    var loaded by mutableStateOf(false)
    var playing by mutableStateOf(false)
        private set
    var position by mutableFloatStateOf(0f)
        private set
    private var until = Float.MAX_VALUE

    /** Jumps to [from] and plays on to the end, or only as far as [to]. */
    fun play(from: Float, to: Float = Float.MAX_VALUE) {
        player.seek(from)
        position = from
        resume(to)
    }

    fun resume(to: Float = Float.MAX_VALUE) {
        until = to
        player.play()
        playing = true
    }

    fun pause() {
        player.pause()
        playing = false
    }

    fun follow() {
        position = player.position
        if (position >= until) player.pause()
        if (!player.playing) playing = false
    }
}

@Composable
private fun rememberPlayback(app: AppState, session: Session): Playback {
    val player = app.platform.player
    val playback = remember(session.id) { Playback(player) }
    LaunchedEffect(playback) { if (session.hasAudio) playback.loaded = player.load(Library.audioKey(session.id)) }
    DisposableEffect(playback) { onDispose { player.release() } }
    DisposableEffect(playback.playing) {
        app.listening = playback.playing
        onDispose { app.listening = false }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { playback.pause() }
    LaunchedEffect(playback, playback.playing) { while (playback.playing) withFrameNanos { playback.follow() } }
    return playback
}

/** Everything that broke the flow and when, so nobody has to take the score's word for it. */
@Composable
private fun Slips(slips: List<Slip>, playback: Playback) {
    val groups = remember(slips) {
        val (told, fillers) = slips.partition { it.kind != SlipKind.Filler }
        val byKind = told.groupBy { it.kind }
        listOfNotNull(byKind[SlipKind.Sound]?.let { sounds -> sounds.map { it.text }.distinct().take(3).joinToString(" and ") { "\"$it\"" } to sounds }) +
            fillers.groupBy { "\"${it.text}\"" }.entries.sortedByDescending { it.value.size }.map { it.key to it.value } +
            listOfNotNull(
                byKind[SlipKind.Repeat]?.let { "Started over" to it },
                byKind[SlipKind.Hesitation]?.let { "Stopped mid-phrase" to it },
                byKind[SlipKind.Gap]?.let { "Long silence" to it },
            )
    }
    val colors = Look.colors
    Panel(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        PanelTitle(Icons.Mic, "Every slip")
        Text(if (playback.loaded) "Tap a time to hear it." else "When each one happened.", Modifier.padding(top = 8.dp), style = Look.type.small, color = colors.soft)
        for ((name, group) in groups) Column(Modifier.padding(top = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = Look.type.strong)
                Text("${group.size}", style = Look.type.strong)
            }
            // The words say which restart it was. An "uhh" is an "uhh".
            val detailed = group.first().kind in setOf(SlipKind.Repeat, SlipKind.Hesitation, SlipKind.Gap)
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (slip in group.take(MOST_TIMES)) Text(
                    clock(slip.start.toInt()) + if (detailed) "  ${slip.text}" else "",
                    (if (playback.loaded) Modifier.press(label = "Hear it") { playback.play((slip.start - 1.5f).coerceAtLeast(0f), slip.end + 1.5f) } else Modifier)
                        .clip(CircleShape).background(colors.paper).padding(horizontal = 14.dp, vertical = 10.dp),
                    style = Look.type.small,
                )
                if (group.size > MOST_TIMES) Text("and ${group.size - MOST_TIMES} more", Modifier.padding(vertical = 10.dp), style = Look.type.small, color = colors.soft)
            }
        }
    }
}

private const val MOST_TIMES = 12

/** A word in the transcript, or an "uhh" put back where it was. */
private class Piece(val text: String, val start: Float, val slip: Boolean, val unsure: Boolean)

/** Everything as it was heard, slips underlined and guesses faded. Tap a word to hear it. */
@Composable
private fun Transcript(session: Session, playback: Playback) {
    val colors = Look.colors
    val all = remember(session) {
        val marked = session.feedback.metrics.fillerIndices.toSet()
        val words = session.take.words.mapIndexed { i, word -> Piece(word.text, word.start, i in marked, word.unsure) }
        // Only the ones that aren't in the text already.
        val spoken = session.take.words.mapTo(mutableSetOf()) { it.start }
        val sounds = session.feedback.metrics.slips.filter { it.kind == SlipKind.Sound && it.start !in spoken }.map { Piece(it.text, it.start, slip = true, unsure = false) }
        (words + sounds).sortedBy { it.start }
    }
    val starts = remember(all) { all.runningFold(0) { at, word -> at + word.text.length + 1 } }
    val text = remember(all, colors) {
        buildAnnotatedString {
            for (word in all) {
                when {
                    word.slip -> withStyle(SpanStyle(color = colors.accent, textDecoration = TextDecoration.Underline)) { append(word.text) }
                    word.unsure -> withStyle(SpanStyle(color = colors.soft.copy(alpha = .6f))) { append(word.text) }
                    else -> append(word.text)
                }
                append(' ')
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Panel(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        PanelTitle(Icons.Chat, "What was heard") {
            if (playback.loaded) Text("${clock(playback.position.toInt())} / ${clock(session.take.elapsedSec.roundToInt())}", style = Look.type.small, color = colors.soft)
        }
        if (session.take.levels.size > 10) Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (playback.loaded) {
                val playing = playback.playing
                Box(
                    Modifier.padding(end = 14.dp).size(48.dp).press(label = if (playing) "Pause recording" else "Play recording") {
                        if (playing) playback.pause() else playback.resume()
                    }.semantics { contentDescription = if (playing) "Pause recording" else "Play recording" }.clip(CircleShape).background(colors.ink),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (playing) Icons.Pause else Icons.Play, null, tint = colors.paper) }
            }
            Voiceprint(session, { playback.position }, Modifier.weight(1f).height(48.dp), if (playback.loaded) { at -> playback.play(at) } else null)
        }
        if (session.take.words.isEmpty()) {
            Text("No words were recognized.", color = colors.soft)
            return@Panel
        }
        BasicText(
            text,
            Modifier.drawBehind {
                    val position = playback.position
                    if (position <= 0f) return@drawBehind
                    val i = all.indexOfLast { it.start <= position }.takeIf { it >= 0 } ?: return@drawBehind
                    layout?.let { drawPath(it.getPathForRange(starts[i], starts[i] + all[i].text.length), colors.line) }
                }
                .pointerInput(playback.loaded) {
                    if (playback.loaded) detectTapGestures { tap ->
                        val offset = layout?.getOffsetForPosition(tap) ?: return@detectTapGestures
                        val i = starts.indexOfLast { it <= offset }.coerceIn(all.indices)
                        playback.play(all[i].start)
                    }
                },
            style = Look.type.reading.copy(color = colors.ink),
            onTextLayout = { layout = it },
        )
        val key = listOfNotNull("Underlined: slips.".takeIf { all.any { it.slip } }, "Faded: words that were hard to make out.".takeIf { all.any { it.unsure } })
        if (key.isNotEmpty()) Text(key.joinToString(" "), Modifier.padding(top = 12.dp), style = Look.type.small, color = colors.soft)
    }
}

/** The whole pitch as sound: quiet and loud, with the slips marked. Tap or drag to jump around in it. */
@Composable
private fun Voiceprint(session: Session, position: () -> Float, modifier: Modifier, onSeek: ((Float) -> Unit)?) {
    val colors = Look.colors
    val levels = session.take.levels
    val seconds = levels.size / LEVELS_PER_SEC.toFloat()
    val slips = remember(session) {
        val metrics = session.feedback.metrics
        metrics.slips.filter { it.kind != SlipKind.Gap }.map { it.start }.ifEmpty { metrics.fillerIndices.mapNotNull { session.take.words.getOrNull(it)?.start } }
    }
    Canvas(
        modifier.graphicsLayer {}.semantics { contentDescription = "Recording, ${clock(seconds.roundToInt())}, ${slips.size} slips marked" }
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
                (if (session.talk.isEmpty()) "Sends the transcript, topic, timing and slip counts to Google." else "Sends the questions, your answers, the topic and slip counts to Google.") +
                    " The recording stays here.",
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
                if (score.quote.isNotEmpty()) Text("“${score.quote}”", Modifier.padding(top = 4.dp), style = Look.type.reading)
                if (score.finding.isNotEmpty()) Text(score.finding, Modifier.padding(top = 4.dp), color = Look.colors.soft)
                if (score.tip.isNotEmpty()) Text("Try this: ${score.tip}", Modifier.padding(top = 4.dp))
            }
        }
    }
}
