package io.quickpitch.app.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.quickpitch.app.AppState
import io.quickpitch.app.KeepAwake
import io.quickpitch.app.PitchRun
import io.quickpitch.app.PitchRun.Phase
import io.quickpitch.app.sharedTopic
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.RollingText
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.fadeEdges
import io.quickpitch.core.Heard
import io.quickpitch.core.Material
import io.quickpitch.core.MaterialKind
import io.quickpitch.core.Mode
import io.quickpitch.core.ScriptFollower
import io.quickpitch.core.Section
import io.quickpitch.core.clock
import io.quickpitch.core.findFillers
import io.quickpitch.core.normalize
import io.quickpitch.core.recentPace
import io.quickpitch.core.tokens
import kotlin.math.ceil
import kotlin.math.exp
import kotlinx.coroutines.launch

@Composable
fun StageScreen(app: AppState, run: PitchRun) {
    // Written every frame and read only where pixels are drawn, so a running clock never recomposes the page.
    val elapsed = produceState(run.elapsed(), run.phase) {
        value = run.elapsed()
        while (run.phase == Phase.Live) withFrameNanos { value = run.elapsed() }
    }
    val heard = run.heard.collectAsState()
    val focus = remember { FocusRequester() }

    KeepAwake()
    LaunchedEffect(run) {
        run.begin()
        focus.requestFocus()
    }
    // A phone cuts the microphone off in the background, so stop the clock too.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { run.pause() }

    Page(
        Modifier.focusRequester(focus).focusable().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.Spacebar -> run.toggle()
                Key.DirectionRight, Key.PageDown -> run.showSlide(run.slide + 1)
                Key.DirectionLeft, Key.PageUp -> run.showSlide(run.slide - 1)
                else -> return@onPreviewKeyEvent false
            }
            true
        },
        maxWidth = 760,
    ) {
        val starting = run.phase == Phase.Opening || run.phase == Phase.Countdown
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Close, "Leave without saving", onClick = app::back)
            if (!starting) Text(run.plan.topic, Modifier.weight(1f).padding(horizontal = 4.dp), style = Look.type.heading, maxLines = 1)
        }
        Crossfade(starting, Modifier.weight(1f), tween(300)) { waiting ->
            if (waiting) Countdown(run) else Live(run, elapsed, heard)
        }
    }
}

@Composable
private fun Countdown(run: PitchRun) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text(run.plan.topic, Modifier.sharedTopic(run.plan.topic), style = Look.type.display, maxLines = 5)
        run.plan.stance?.let { Text("Arguing ${it.lowercase()}", Modifier.padding(top = 12.dp), style = Look.type.heading, color = Look.colors.accent) }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (run.phase == Phase.Opening) {
                Text("Opening the microphone", color = Look.colors.soft)
            } else {
                AnimatedContent(
                    run.count,
                    transitionSpec = { (scaleIn(tween(500, easing = Settle), 1.6f) + fadeIn(tween(200))) togetherWith (scaleOut(tween(300), .7f) + fadeOut(tween(200))) },
                ) { Text(it.toString(), style = Look.type.digits.copy(fontSize = 140.sp, lineHeight = 160.sp)) }
            }
        }
    }
}

@Composable
private fun Live(run: PitchRun, elapsed: State<Float>, heard: State<Heard>) {
    val paused = run.phase == Phase.Paused
    val dim = animateFloatAsState(if (paused) .3f else 1f, tween(250))
    val section by remember(run) { derivedStateOf { sectionAt(run.mode, elapsed.value / run.plan.seconds) } }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(run) {
        var last = 0
        snapshotFlow { section }.collect { if (it != last) haptics.performHapticFeedback(HapticFeedbackType.LongPress); last = it }
    }

    Column(Modifier.fillMaxSize()) {
        SectionBar(run.mode, elapsed, run.plan.seconds)
        Timer(run, elapsed)
        Status(run, heard)
        Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = dim.value }) {
            val material = run.plan.material
            when {
                material == null -> SectionPrompt(run.mode, section)
                material.kind == MaterialKind.Slides -> Slides(run, material)
                else -> Prompter(material, elapsed, heard, run)
            }
        }
        if (run.problem == null) Voice(heard, run.phase == Phase.Live)
        Controls(run)
    }
}

private fun sectionAt(mode: Mode, progress: Float): Int {
    var end = 0f
    mode.sections.forEachIndexed { i, section ->
        end += section.share
        if (progress < end) return i
    }
    return mode.sections.lastIndex
}

/** The clock, cut into the parts of this kind of pitch. */
@Composable
private fun SectionBar(mode: Mode, elapsed: State<Float>, target: Int) {
    val colors = Look.colors
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(4.dp).clearAndSetSemantics {}) {
        val gap = 3.dp.toPx()
        val width = size.width - gap * (mode.sections.size - 1)
        val progress = elapsed.value / target
        var from = 0f
        var x = 0f
        for (section in mode.sections) {
            val length = width * section.share
            val filled = ((progress - from) / section.share).coerceIn(0f, 1f)
            drawRect(colors.line, Offset(x, 0f), Size(length, size.height))
            drawRect(if (progress > 1f) colors.danger else colors.ink, Offset(x, 0f), Size(length * filled, size.height))
            from += section.share
            x += length + gap
        }
    }
}

@Composable
private fun Timer(run: PitchRun, elapsed: State<Float>) {
    val left by remember(run) { derivedStateOf { ceil(run.plan.seconds - elapsed.value).toInt() } }
    val colors = Look.colors
    val color = when {
        run.phase == Phase.Paused -> colors.soft
        left < 0 -> colors.danger
        left <= 10 -> colors.accent
        else -> colors.ink
    }
    Box(Modifier.fillMaxWidth().padding(top = 20.dp), contentAlignment = Alignment.Center) {
        RollingText(if (left < 0) "+${clock(-left)}" else clock(left), Look.type.digits, color)
    }
}

/** One quiet line: pace and fillers while live, or why nothing is being heard. */
@Composable
private fun Status(run: PitchRun, heard: State<Heard>) {
    val line by remember(run) {
        derivedStateOf {
            val problem = run.problem
            val words = heard.value.words
            val pace = recentPace(words)
            when {
                run.phase == Phase.Paused -> "Paused"
                problem != null -> "${problem.message} Timing only."
                pace == null -> "Listening"
                else -> {
                    val advice = if (pace > 175) ", ease off" else if (pace < 105) ", pick it up" else ""
                    val fillers = findFillers(words.map { normalize(it.text) }).counts.values.sum()
                    "$pace words a minute$advice" + if (fillers > 0) ", $fillers filler${if (fillers == 1) "" else "s"}" else ""
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 36.dp), contentAlignment = Alignment.TopCenter) {
        Text(line, style = Look.type.small, color = Look.colors.soft)
    }
}

@Composable
private fun SectionPrompt(mode: Mode, current: Int) {
    AnimatedContent(
        current, Modifier.fillMaxSize(),
        transitionSpec = {
            (slideInVertically(tween(500, easing = Settle)) { it / 6 } + fadeIn(tween(300, 80))) togetherWith (slideOutVertically(tween(300)) { -it / 8 } + fadeOut(tween(160)))
        },
    ) { index ->
        val section: Section = mode.sections[index]
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.Center) {
            Text(section.name, style = Look.type.display)
            Text(section.prompt, Modifier.padding(top = 10.dp), style = Look.type.reading)
            mode.sections.getOrNull(index + 1)?.let { Text("Next: ${it.name.lowercase()}", Modifier.padding(top = 24.dp), color = Look.colors.soft) }
        }
    }
}

@Composable
private fun Slides(run: PitchRun, material: Material) {
    val pager = rememberPagerState(run.slide) { material.segments.size }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect(run::showSlide) }
    // Arrow keys move the slide first, and the pager follows.
    LaunchedEffect(run.slide) { if (pager.settledPage != run.slide) pager.animateScrollToPage(run.slide, animationSpec = tween(380, easing = Settle)) }
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1) { page ->
            val slide = material.segments[page]
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (slide.title.isNotBlank()) Text(slide.title, style = Look.type.title)
                if (slide.body.isNotBlank()) Text(slide.body, style = if (slide.notes.isBlank()) Look.type.reading else Look.type.body, color = if (slide.notes.isBlank()) Look.colors.ink else Look.colors.soft)
                if (slide.notes.isNotBlank()) Text(slide.notes, style = Look.type.reading.copy(fontSize = 20.sp, lineHeight = 34.sp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val scope = rememberCoroutineScope()
            fun go(to: Int) { if (to in material.segments.indices) scope.launch { pager.animateScrollToPage(to, animationSpec = tween(380, easing = Settle)) } }
            IconButton(Icons.Back, "Previous slide", tint = if (run.slide > 0) Look.colors.ink else Look.colors.line) { go(run.slide - 1) }
            Text("${run.slide + 1} of ${material.segments.size}", Modifier.weight(1f), align = TextAlign.Center, color = Look.colors.soft)
            IconButton(Icons.Next, "Next slide", tint = if (run.slide < material.segments.lastIndex) Look.colors.ink else Look.colors.line) { go(run.slide + 1) }
        }
    }
}

private class Paragraph(val text: String, val title: Boolean, val firstWord: Int, val ends: List<Int>)

/** Splits a script for display, remembering where each spoken word ends inside its paragraph. */
private fun paragraphs(material: Material): List<Paragraph> {
    var count = 0
    return material.segments.flatMap { segment ->
        val title = if (segment.title.isBlank()) emptyList() else listOf(segment.title to true)
        title + segment.spoken.removePrefix(segment.title).lines().filter { it.isNotBlank() }.map { it.trim() to false }
    }.map { (text, isTitle) ->
        val ends = mutableListOf<Int>()
        // Headings are signposts for the eye, not lines to say.
        if (!isTitle) Regex("\\S+").findAll(text).forEach { match -> repeat(tokens(match.value).size) { ends += match.range.last + 1 } }
        Paragraph(text, isTitle, count, ends).also { count += ends.size }
    }
}

/** A teleprompter that follows the voice. Without a microphone it keeps pace with the clock instead. */
@Composable
private fun Prompter(material: Material, elapsed: State<Float>, heard: State<Heard>, run: PitchRun) {
    val parts = remember(material) { paragraphs(material) }
    val total = remember(parts) { parts.sumOf { it.ends.size } }
    val follower = remember(material) {
        ScriptFollower(material.segments.flatMap { s -> s.spoken.removePrefix(s.title).lines().flatMap { tokens(it) } })
    }
    var place by remember { mutableIntStateOf(0) }
    val list = rememberLazyListState()
    val layouts = remember { mutableStateMapOf<Int, TextLayoutResult>() }
    val colors = Look.colors
    val style = Look.type.reading.copy(fontSize = 22.sp, lineHeight = 38.sp)

    LaunchedEffect(run) {
        snapshotFlow { heard.value }.collect { now ->
            if (run.problem == null) place = follower.update(now.words.map { it.text }, tokens(now.partial))
        }
    }
    LaunchedEffect(run) {
        snapshotFlow { (elapsed.value / run.plan.seconds * total).toInt().coerceAtMost(total) }.collect { if (run.problem != null) place = it }
    }
    val target by remember(parts) {
        derivedStateOf {
            val index = parts.indexOfLast { !it.title && it.firstWord <= place }.coerceAtLeast(0)
            val said = place - parts[index].firstWord
            val at = parts[index].ends.getOrNull(said) ?: parts[index].text.length
            index to (layouts[index]?.let { it.getLineTop(it.getLineForOffset(at.coerceAtMost(it.layoutInput.text.length))).toInt() } ?: 0)
        }
    }
    LaunchedEffect(target) {
        if (!list.isScrollInProgress && place > 0) list.animateScrollToItem(target.first, target.second - list.layoutInfo.viewportSize.height / 4)
    }

    LazyColumn(Modifier.fillMaxSize().fadeEdges(colors.paper), list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 320.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        items(parts.size) { i ->
            val part = parts[i]
            if (part.title) {
                Text(part.text, Modifier.padding(top = 12.dp), style = Look.type.strong, color = colors.soft)
                return@items
            }
            // Only the paragraph being read sees a changing value.
            val said by remember(part) { derivedStateOf { (place - part.firstWord).coerceIn(0, part.ends.size) } }
            val text = remember(part, said, colors) {
                val cut = if (said == 0) 0 else part.ends[said - 1]
                buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.soft.copy(alpha = .55f))) { append(part.text.substring(0, cut)) }
                    append(part.text.substring(cut))
                }
            }
            BasicText(text, style = style.copy(color = colors.ink), onTextLayout = { layouts[i] = it })
        }
    }
}

/** The last few seconds of your voice, sliding past. */
@Composable
private fun Voice(heard: State<Heard>, live: Boolean) {
    val colors = Look.colors
    var head by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(live) {
        var last = withFrameNanos { it }
        // Readings arrive ten times a second. Easing towards the newest one keeps the motion smooth at any frame rate.
        while (live) withFrameNanos { now ->
            head += (heard.value.levels.size - head) * (1 - exp(-(now - last) / 90_000_000f))
            last = now
        }
    }
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(44.dp).semantics { contentDescription = "Voice level" }) {
        val levels = heard.value.levels
        val step = 7.dp.toPx()
        val bar = 3.dp.toPx()
        var i = levels.lastIndex
        while (i >= 0) {
            val x = size.width - (head - i) * step
            if (x < 0f) break
            if (x <= size.width - bar) {
                val tall = ((levels[i] - 25) / 65f).coerceIn(.05f, 1f) * size.height
                drawRect(if (live) colors.ink else colors.soft, Offset(x, (size.height - tall) / 2), Size(bar, tall))
            }
            i--
        }
    }
}

@Composable
private fun Controls(run: PitchRun) {
    val paused = run.phase == Phase.Paused
    Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedContent(paused, Modifier.weight(1f), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }) { stopped ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (stopped) {
                    LineButton("Restart", Modifier.weight(1f)) { run.restart() }
                    LineButton("Resume", Modifier.weight(1f)) { run.resume() }
                } else {
                    LineButton("Pause", Modifier.weight(1f), Icons.Pause) { run.pause() }
                }
            }
        }
        SolidButton(if (run.phase == Phase.Saving) "Saving" else "Finish", Modifier.weight(if (paused) .7f else 1f), enabled = run.phase != Phase.Saving) { run.finish() }
    }
}
