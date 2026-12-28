package io.quickpitch.app.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.quickpitch.app.AppState
import io.quickpitch.app.Plan
import io.quickpitch.app.Screen
import io.quickpitch.app.sharedPoster
import io.quickpitch.app.sharedTopic
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.Field
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Panel
import io.quickpitch.app.ui.PanelTitle
import io.quickpitch.app.ui.Segments
import io.quickpitch.app.ui.Shapes
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.fadeEdges
import io.quickpitch.app.ui.outfitOf
import io.quickpitch.app.ui.press
import io.quickpitch.app.ui.skinOf
import io.quickpitch.core.AiCoach
import io.quickpitch.core.Mode
import io.quickpitch.core.Modes
import io.quickpitch.core.Prompt
import io.quickpitch.core.Section
import io.quickpitch.core.clock
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val SPIN = 14
private val reelHeight = 208.dp
private val Brake = CubicBezierEasing(.1f, .7f, .1f, 1f)

private class Deal(val prompt: Prompt, val reel: List<String>)

private fun deal(app: AppState, modeId: String?): Deal {
    // Gemini's topics come first, whatever mode they were made for.
    val mode = modeId?.let(Modes::byId) ?: app.topics.ordered ?: Modes.all.random()
    val prompt = app.topics.draw(mode)
    return Deal(prompt, app.topics.decoys(mode, SPIN) + prompt.topic)
}

/** Deals a random topic, gives you a moment to think, then puts you on stage. */
@Composable
fun QuickScreen(app: AppState, modeId: String?) {
    val settings by app.library.settings.collectAsState()
    val prepSeconds = settings.prepSeconds
    var deal by remember { mutableStateOf(deal(app, modeId)) }
    val mode = deal.prompt.mode
    var seconds by remember(mode) { mutableIntStateOf(mode.defaultDuration) }
    val spin = remember { Animatable(0f) }
    val prep = remember { Animatable(1f) }
    var landed by remember(deal) { mutableStateOf(false) }
    var ordering by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    // The thinking time keeps running while this screen slides away.
    fun start() = if (app.screen !is Screen.Quick) Unit else app.perform(Plan(mode.id, deal.prompt.topic, deal.prompt.stance, seconds, quick = true), replacing = true)

    LaunchedEffect(Unit) { app.warmUp() }
    LaunchedEffect(deal) {
        prep.snapTo(1f)
        spin.snapTo(0f)
        spin.animateTo(SPIN.toFloat(), tween(1900, easing = Brake))
        landed = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    // The clock waits while they ask Gemini for something else.
    LaunchedEffect(deal, landed, ordering) {
        if (landed && !ordering && prepSeconds > 0) {
            prep.animateTo(0f, tween((prep.value * prepSeconds * 1000).toInt(), easing = LinearEasing))
            start()
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { spin.value.roundToInt() }.collect { if (it in 1 until SPIN) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }

    val skin = skinOf(mode.id)
    val ground by animateColorAsState(skin.ground, tween(400))
    val left by remember(prepSeconds) { derivedStateOf { ceil(prep.value * prepSeconds).toInt() } }
    Page {
        TopBar(mode.name, onBack = app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Column(Modifier.fillMaxWidth().sharedPoster().clip(Shapes.poster).background(ground)) {
                Reel(deal, spin, landed, ground, skin.on)
                Row(Modifier.fillMaxWidth().height(148.dp).padding(start = 24.dp, end = 14.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(bottom = 20.dp)) {
                        if (landed) deal.prompt.stance?.let { stance ->
                            Text("Argue ${stance.lowercase()} it", Modifier.clip(CircleShape).background(skin.on).padding(horizontal = 14.dp, vertical = 7.dp), style = Look.type.strong, color = skin.ground)
                        }
                        if (prepSeconds > 0) {
                            Text(if (landed) clock(left) else " ", style = Look.type.poster, color = skin.on)
                            Text(if (landed) "to think" else "Picking a topic", style = Look.type.small, color = skin.on)
                        }
                    }
                    // The juice is the thinking time you have left.
                    Spout(if (landed) Mood.Think else Mood.Excited, Modifier.padding(bottom = 8.dp).fillMaxHeight().width(126.dp), outfitOf(mode.id), skin.on, fill = { .06f + .88f * prep.value })
                }
            }
            Spacer(Modifier.height(12.dp))
            OrderPanel(app, mode, settings.geminiKey.isNotBlank(), ordering, { ordering = it }) {
                ordering = false
                deal = deal(app, mode.id)
            }
            Spacer(Modifier.height(12.dp))
            TimePanel(mode, seconds) { seconds = it }
            Spacer(Modifier.height(12.dp))
            Panel {
                PanelTitle(Icons.Blocks, "A shape to lean on")
                Outline(mode, seconds)
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineButton("Another", Modifier.weight(1f), Icons.Shuffle) { deal = deal(app, modeId) }
            SolidButton("Start", Modifier.weight(1.4f), Icons.Mic, enabled = landed) { start() }
        }
    }
}

/** Topics made to order. It opens on a tap, so nobody has to read about Gemini to give a quick pitch. */
@Composable
private fun OrderPanel(app: AppState, mode: Mode, connected: Boolean, open: Boolean, onOpen: (Boolean) -> Unit, onReady: () -> Unit) {
    var subject by rememberSaveable { mutableStateOf("") }
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        // Once it has opened all the way, so the button at the bottom is on screen too.
        delay(350)
        view.bringIntoView()
    }
    Panel(Modifier.bringIntoViewRequester(view)) {
        Row(Modifier.fillMaxWidth().press { if (!app.inventing) onOpen(!open) }, verticalAlignment = Alignment.CenterVertically) {
            PanelTitle(Icons.Spark, "Topics from Gemini", Modifier.weight(1f))
            Icon(if (open) Icons.Close else Icons.Plus, if (open) "Close" else "Open")
        }
        Expand(open) {
            Column {
                Text(
                    if (connected) "Name a subject, or leave it empty for a surprise. Your thinking time is on hold."
                    else "Connect Gemini once, for free, and it writes topics about anything you like.",
                    Modifier.padding(top = 10.dp), color = Look.colors.soft,
                )
                if (connected) {
                    Field(subject, { subject = it.take(AiCoach.LONGEST_SUBJECT) }, "Food business, basketball, exams", Modifier.fillMaxWidth().padding(top = 14.dp))
                    SolidButton(if (app.inventing) "Writing topics" else "Write topics", Modifier.fillMaxWidth().padding(top = 16.dp), Icons.Spark, enabled = !app.inventing) {
                        app.inventTopics(mode, subject, onReady)
                    }
                } else SolidButton("Connect Gemini", Modifier.fillMaxWidth().padding(top = 16.dp), Icons.Key) { app.open(Screen.Preferences) }
            }
        }
    }
}

/** Only the finished topic is announced; the ones flying past are decoration. */
@Composable
private fun Reel(deal: Deal, spin: Animatable<Float, *>, landed: Boolean, ground: Color, on: Color) {
    Box(
        Modifier.fillMaxWidth().height(reelHeight).fadeEdges(ground, 20.dp, 20.dp).clipToBounds().padding(horizontal = 24.dp)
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
                Text(topic, if (i == SPIN) Modifier.sharedTopic(topic) else Modifier, style = Look.type.display, color = on, maxLines = 4)
            }
        }
    }
}

/** How long, and how that time splits across the parts of this kind of pitch. */
@Composable
fun TimePanel(mode: Mode, seconds: Int, onChange: (Int) -> Unit) {
    val skin = skinOf(mode.id)
    Panel {
        PanelTitle(Icons.Clock, "How long")
        Segments(mode.durations, seconds, ::clock, Modifier.padding(top = 14.dp, bottom = 12.dp), track = Look.colors.paper, onSelect = onChange)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (section in mode.sections) {
                Box(Modifier.weight(section.share).height(34.dp).background(skin.ground).semantics(mergeDescendants = true) { contentDescription = "${section.name}, ${clock(partSeconds(section, seconds))}" }, contentAlignment = Alignment.Center) {
                    Text(clock(partSeconds(section, seconds)), Modifier.clearAndSetSemantics {}, style = Look.type.small, color = skin.on, maxLines = 1)
                }
            }
        }
    }
}

private fun partSeconds(section: Section, total: Int) = (section.share * total).roundToInt()

/** The parts of a pitch, joined up in the order you'll say them. */
@Composable
fun Outline(mode: Mode, seconds: Int, modifier: Modifier = Modifier) {
    val skin = skinOf(mode.id)
    val line = Look.colors.line
    Column(modifier.padding(top = 18.dp)) {
        mode.sections.forEachIndexed { i, section ->
            val last = i == mode.sections.lastIndex
            Row(
                Modifier.fillMaxWidth().drawBehind {
                    if (!last) drawLine(line, Offset(14.dp.toPx(), 14.dp.toPx()), Offset(14.dp.toPx(), size.height + 14.dp.toPx()), 2.dp.toPx())
                }.padding(bottom = if (last) 0.dp else 18.dp),
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(skin.ground), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = Look.type.strong, color = skin.on)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp, top = 3.dp)) {
                    Row {
                        Text(section.name, Modifier.weight(1f), style = Look.type.strong)
                        Text(clock(partSeconds(section, seconds)), color = Look.colors.soft)
                    }
                    Text(section.prompt, color = Look.colors.soft)
                }
            }
        }
    }
}
