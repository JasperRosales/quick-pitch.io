package io.quickpitch.app.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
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
import io.quickpitch.app.sharedPoster
import io.quickpitch.app.sharedTopic
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.Inks
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.LocalPalette
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.RollingText
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.Skin
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.dark
import io.quickpitch.app.ui.fadeEdges
import io.quickpitch.app.ui.outfitOf
import io.quickpitch.app.ui.rememberPuppet
import io.quickpitch.app.ui.skinOf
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

/** The house lights go down whatever the theme, so the stage always wears the dark palette. */
@Composable
fun StageScreen(app: AppState, run: PitchRun) {
    CompositionLocalProvider(LocalPalette provides dark) { Stage(app, run) }
}

@Composable
private fun Stage(app: AppState, run: PitchRun) {
    // Written every frame and read only where pixels are drawn, so a running clock never recomposes the page.
    val elapsed = produceState(run.elapsed(), run.phase) {
        value = run.elapsed()
        while (run.phase == Phase.Live) withFrameNanos { value = run.elapsed() }
    }
    val raw = run.heard.collectAsState()
    val heard = remember(run) { derivedStateOf { run.ear.hear(raw.value) } }
    val focus = remember { FocusRequester() }

    KeepAwake()
    LaunchedEffect(run) {
        run.begin()
        focus.requestFocus()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { run.leave() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { run.comeBack() }

    val skin = skinOf(run.plan.modeId)
    val starting = run.phase == Phase.Opening || run.phase == Phase.Countdown
    // The poster fills the screen for the countdown, then closes in to become the spotlight.
    val flood = remember { Animatable(if (starting) 1f else 0f) }
    var spotlight by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(starting) { if (!starting) flood.animateTo(0f, tween(850, easing = Settle)) }

    Box(Modifier.fillMaxSize().background(Look.colors.paper)) {
        Box(
            Modifier.fillMaxSize().then(if (starting) Modifier.sharedPoster() else Modifier).drawBehind {
                if (flood.value >= 1f) drawRect(skin.ground)
                else if (flood.value > 0f) {
                    val from = spotlight.width / 2
                    val centre = if (spotlight == Rect.Zero) center else spotlight.center
                    drawCircle(skin.ground, from + (size.width + size.height - from) * flood.value, centre)
                }
            },
        )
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
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Icons.Close, "Leave without saving", tint = if (starting) skin.on else Look.colors.ink, onClick = app::back)
                if (!starting) Text(run.plan.topic, Modifier.weight(1f).padding(horizontal = 4.dp), style = Look.type.heading, maxLines = 1)
            }
            AnimatedContent(starting, Modifier.weight(1f), transitionSpec = { fadeIn(tween(320, 260)) togetherWith fadeOut(tween(160)) }) { waiting ->
                if (waiting) Countdown(run, skin) else Live(run, elapsed, heard, skin) { spotlight = it }
            }
        }
    }
}

@Composable
private fun Countdown(run: PitchRun, skin: Skin) {
    val puppet = rememberPuppet(Mood.Ready)
    LaunchedEffect(run.count, run.phase) { if (run.phase == Phase.Countdown) puppet.poke() }
    val number = @Composable { modifier: Modifier ->
        BoxWithConstraints(modifier, contentAlignment = Alignment.BottomCenter) {
            // As big as fits, whatever text size the phone is set to.
            val size = with(LocalDensity.current) { minOf(maxHeight * .9f, 150.dp).toSp() }
            if (run.phase == Phase.Opening) {
                Text("Opening the microphone", Modifier.padding(bottom = 24.dp), color = skin.on)
            } else {
                AnimatedContent(
                    run.count,
                    transitionSpec = { (scaleIn(tween(480, easing = Settle), 1.7f) + fadeIn(tween(160))) togetherWith (scaleOut(tween(260), .6f) + fadeOut(tween(160))) },
                ) { Text(it.toString(), style = Look.type.poster.copy(fontSize = size, lineHeight = size * 1.07f), color = skin.on) }
            }
        }
    }
    // Tipped to the brim, because none of the time has gone yet.
    val host = @Composable { modifier: Modifier -> Spout(Mood.Ready, modifier.padding(bottom = 12.dp), outfitOf(run.plan.modeId), skin.on, fill = { 1f }, puppet = puppet) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        val sideways = isSideways()
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(run.plan.topic, Modifier.fillMaxWidth().sharedTopic(run.plan.topic), style = Look.type.display, color = skin.on, maxLines = if (sideways) 2 else 4)
            run.plan.stance?.let { Text("Arguing ${it.lowercase()}", Modifier.fillMaxWidth().padding(top = 10.dp), style = Look.type.heading, color = skin.on) }
            if (sideways) Row(Modifier.weight(1f).fillMaxWidth()) {
                number(Modifier.weight(1f).fillMaxHeight())
                host(Modifier.weight(1f).fillMaxHeight())
            } else {
                number(Modifier.weight(1f).fillMaxWidth())
                host(Modifier.weight(1.5f).fillMaxWidth())
            }
        }
    }
}

/** A phone on its side has no height to stack things in, so they go next to each other. */
private fun BoxWithConstraintsScope.isSideways() = maxHeight < 400.dp && maxWidth > maxHeight

@Composable
private fun Live(run: PitchRun, elapsed: State<Float>, heard: State<Heard>, skin: Skin, onSpotlight: (Rect) -> Unit) {
    val paused = run.phase == Phase.Paused
    val dim = animateFloatAsState(if (paused) .3f else 1f, tween(250))
    val section by remember(run) { derivedStateOf { sectionAt(run.mode, elapsed.value / run.plan.seconds) } }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(run) {
        var last = 0
        snapshotFlow { section }.collect { if (it != last) haptics.performHapticFeedback(HapticFeedbackType.LongPress); last = it }
    }
    val material = run.plan.material
    val big = @Composable { modifier: Modifier ->
        BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            val size = minOf(maxWidth, maxHeight, 420.dp)
            val digits = with(LocalDensity.current) { Look.type.digits.copy(fontSize = (size * .17f).toSp(), lineHeight = (size * .2f).toSp(), letterSpacing = (size * -.005f).toSp()) }
            Spotlight(run, elapsed, heard, skin, Modifier.size(size).onGloballyPositioned { onSpotlight(it.boundsInRoot()) }) {
                Column(Modifier.fillMaxSize().padding(size * .11f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Performer(run, elapsed, heard, skin, Modifier.size(size * .4f, size * .42f))
                    Timer(run, elapsed, digits, skin.on)
                }
            }
        }
    }
    val guide = @Composable { modifier: Modifier ->
        Box(modifier.fillMaxWidth().graphicsLayer { alpha = dim.value }) {
            when {
                material == null -> SectionPrompt(run.mode, section, skin)
                material.kind == MaterialKind.Slides -> Slides(run, material, skin)
                else -> Prompter(material, elapsed, heard, run)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) { if (isSideways()) Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            big(Modifier.weight(1f))
            Status(run, heard, skin)
        }
        Column(Modifier.weight(1.3f)) {
            guide(Modifier.weight(1f))
            if (run.problem == null) Voice(heard, run.phase == Phase.Live, skin.bright)
            Controls(run, skin)
        }
    } else Column(Modifier.fillMaxSize()) {
        if (material == null) big(Modifier.weight(1.25f)) else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Spotlight(run, elapsed, heard, skin, Modifier.size(104.dp).onGloballyPositioned { onSpotlight(it.boundsInRoot()) }) {
                    Performer(run, elapsed, heard, skin, Modifier.align(Alignment.Center).size(62.dp, 70.dp))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Timer(run, elapsed, with(LocalDensity.current) { Look.type.digits.copy(fontSize = 60.dp.toSp(), lineHeight = 66.dp.toSp()) }, Look.colors.ink) }
            }
        }
        Status(run, heard, skin)
        guide(Modifier.weight(1f))
        if (run.problem == null) Voice(heard, run.phase == Phase.Live, skin.bright)
        Controls(run, skin)
    } }
}

private fun loudness(heard: Heard): Float = heard.levels.lastOrNull()?.let { ((it - 25) / 65f).coerceIn(0f, 1f) } ?: 0f

/** Spout holds your remaining time, keeps up with your voice, dozes when you pause and frets near the end. */
@Composable
private fun Performer(run: PitchRun, elapsed: State<Float>, heard: State<Heard>, skin: Skin, modifier: Modifier) {
    val mood by remember(run) {
        derivedStateOf {
            val left = run.plan.seconds - elapsed.value
            when {
                run.phase == Phase.Paused -> Mood.Sleep
                run.phase == Phase.Saving -> Mood.Proud
                left < 0 -> Mood.Empty
                left <= 10 -> Mood.Worry
                else -> Mood.Listen
            }
        }
    }
    Spout(mood, modifier, outfitOf(run.plan.modeId), skin.on, fill = { 1f - elapsed.value / run.plan.seconds }, voice = { if (run.phase == Phase.Live) loudness(heard.value) else 0f })
}

/** A pool of light in the poster's colour that swells with your voice, ringed by the parts of the pitch. */
@Composable
private fun Spotlight(run: PitchRun, elapsed: State<Float>, heard: State<Heard>, skin: Skin, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val colors = Look.colors
    var swell by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(run.phase) {
        var last = withFrameNanos { it }
        while (run.phase == Phase.Live || swell > .01f) withFrameNanos { now ->
            val goal = if (run.phase == Phase.Live) loudness(heard.value) else 0f
            swell += (goal - swell) * (1 - exp(-(now - last) / 110_000_000f))
            last = now
        }
    }
    val lit by animateFloatAsState(if (run.phase == Phase.Paused) .55f else 1f, tween(300))
    Box(modifier) {
        Canvas(Modifier.matchParentSize().graphicsLayer {}.clearAndSetSemantics {}) {
            val width = (size.minDimension * .028f).coerceAtLeast(4.dp.toPx())
            val ring = Size(size.width - width, size.height - width)
            val corner = Offset(width / 2, width / 2)
            val radius = size.minDimension / 2 - width
            drawCircle(skin.ground, radius * (.9f + swell * .07f), alpha = .28f * lit)
            drawCircle(skin.ground, radius * (.88f + swell * .02f), alpha = lit)
            val sections = run.mode.sections
            val gap = 5f
            val sweep = 360f - gap * sections.size
            val progress = elapsed.value / run.plan.seconds
            var from = 0f
            var angle = -90f + gap / 2
            for (section in sections) {
                val arc = sweep * section.share
                val filled = ((progress - from) / section.share).coerceIn(0f, 1f)
                drawArc(colors.line, angle, arc, false, corner, ring, style = Stroke(width, cap = StrokeCap.Round))
                if (filled > 0f) drawArc(if (progress > 1f) colors.danger else skin.bright, angle, arc * filled, false, corner, ring, style = Stroke(width, cap = StrokeCap.Round))
                from += section.share
                angle += arc + gap
            }
        }
        content()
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

@Composable
private fun Timer(run: PitchRun, elapsed: State<Float>, style: TextStyle, color: Color) {
    val left by remember(run) { derivedStateOf { ceil(run.plan.seconds - elapsed.value).toInt() } }
    RollingText(if (left < 0) "+${clock(-left)}" else clock(left), style, color)
}

/** Pace and fillers while live, or why nothing is being heard. The dot belongs in the bright stretch. */
@Composable
private fun Status(run: PitchRun, heard: State<Heard>, skin: Skin) {
    val pace by remember(run) { derivedStateOf { if (run.phase == Phase.Live && run.problem == null) recentPace(heard.value.words) else null } }
    val place by animateFloatAsState(((pace ?: 145) - 90) / 110f, tween(700, easing = Settle))
    val shown by animateFloatAsState(if (pace == null) 0f else 1f, tween(300))
    val colors = Look.colors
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(line, style = Look.type.small, color = colors.soft, align = TextAlign.Center)
        if (run.problem == null) Canvas(Modifier.padding(top = 10.dp).widthIn(max = 320.dp).fillMaxWidth().height(12.dp).clearAndSetSemantics {}) {
            val tall = 4.dp.toPx()
            val y = (size.height - tall) / 2
            val round = CornerRadius(tall / 2)
            drawRoundRect(colors.line, Offset(0f, y), Size(size.width, tall), round)
            drawRoundRect(skin.bright, Offset(size.width * 40 / 110, y), Size(size.width * 30 / 110, tall), round, alpha = .35f + .3f * shown)
            val x = size.width * place.coerceIn(0f, 1f)
            drawCircle(colors.paper, 8.dp.toPx() * shown, Offset(x, size.height / 2))
            drawCircle(skin.bright, 6.dp.toPx() * shown, Offset(x, size.height / 2))
        }
    }
}

@Composable
private fun SectionPrompt(mode: Mode, current: Int, skin: Skin) {
    AnimatedContent(
        current, Modifier.fillMaxSize(),
        transitionSpec = {
            (slideInVertically(tween(500, easing = Settle)) { it / 6 } + fadeIn(tween(300, 80))) togetherWith (slideOutVertically(tween(300)) { -it / 8 } + fadeOut(tween(160)))
        },
    ) { index ->
        val section: Section = mode.sections[index]
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(section.name, style = Look.type.poster.copy(fontSize = 36.sp, lineHeight = 42.sp), color = skin.bright, align = TextAlign.Center)
            Text(section.prompt, Modifier.padding(top = 6.dp), style = Look.type.reading.copy(fontSize = 18.sp), align = TextAlign.Center)
            mode.sections.getOrNull(index + 1)?.let { Text("Next: ${it.name.lowercase()}", Modifier.padding(top = 12.dp), style = Look.type.small, color = Look.colors.soft) }
        }
    }
}

@Composable
private fun Slides(run: PitchRun, material: Material, skin: Skin) {
    val pager = rememberPagerState(run.slide) { material.segments.size }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect(run::showSlide) }
    // Arrow keys move the slide first, and the pager follows.
    LaunchedEffect(run.slide) { if (pager.settledPage != run.slide) pager.animateScrollToPage(run.slide, animationSpec = tween(380, easing = Settle)) }
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1) { page ->
            val slide = material.segments[page]
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Panel(Modifier.heightIn(min = 120.dp)) {
                    if (slide.title.isNotBlank()) Text(slide.title, style = Look.type.title, color = skin.bright)
                    if (slide.body.isNotBlank()) Text(slide.body, Modifier.padding(top = 10.dp), style = if (slide.notes.isBlank()) Look.type.reading else Look.type.body)
                }
                if (slide.notes.isNotBlank()) Text(slide.notes, style = Look.type.reading.copy(fontSize = 20.sp, lineHeight = 34.sp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val scope = rememberCoroutineScope()
            fun go(to: Int) { if (to in material.segments.indices) scope.launch { pager.animateScrollToPage(to, animationSpec = tween(380, easing = Settle)) } }
            IconButton(Icons.Back, "Previous slide", tint = if (run.slide > 0) Look.colors.ink else Look.colors.line) { go(pager.targetPage - 1) }
            Text("${run.slide + 1} of ${material.segments.size}", Modifier.weight(1f), align = TextAlign.Center, color = Look.colors.soft)
            IconButton(Icons.Next, "Next slide", tint = if (run.slide < material.segments.lastIndex) Look.colors.ink else Look.colors.line) { go(pager.targetPage + 1) }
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
private fun Voice(heard: State<Heard>, live: Boolean, color: Color) {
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
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(40.dp).graphicsLayer {}.semantics { contentDescription = "Voice level" }) {
        val levels = heard.value.levels
        val step = 7.dp.toPx()
        val bar = 4.dp.toPx()
        var i = levels.lastIndex
        while (i >= 0) {
            val x = size.width - (head - i) * step
            if (x < 0f) break
            if (x <= size.width - bar) {
                val tall = ((levels[i] - 25) / 65f).coerceIn(.05f, 1f) * size.height
                drawRoundRect(if (live) color else colors.soft, Offset(x, (size.height - tall) / 2), Size(bar, tall), CornerRadius(bar / 2))
            }
            i--
        }
    }
}

@Composable
private fun Controls(run: PitchRun, skin: Skin) {
    val paused = run.phase == Phase.Paused
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        SolidButton(if (run.phase == Phase.Saving) "Saving" else "Finish", Modifier.weight(if (paused) .7f else 1f), enabled = run.phase != Phase.Saving, fill = skin.bright, on = Inks.ink) { run.finish() }
    }
}
