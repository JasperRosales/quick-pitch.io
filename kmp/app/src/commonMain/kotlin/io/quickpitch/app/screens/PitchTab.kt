package io.quickpitch.app.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.quickpitch.app.AppState
import io.quickpitch.app.Screen
import io.quickpitch.app.sharedPoster
import io.quickpitch.app.ui.Emblem
import io.quickpitch.app.ui.Expand
import io.quickpitch.app.ui.IconButton
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LineButton
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Page
import io.quickpitch.app.ui.Poster
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.SolidButton
import io.quickpitch.app.ui.OneLine
import io.quickpitch.app.ui.TopBar
import io.quickpitch.app.ui.skinOf
import io.quickpitch.core.Modes
import kotlin.math.abs
import kotlinx.coroutines.launch

private const val ANY = "any"

private class Choice(val id: String, val name: String, val tagline: String) {
    val modeId: String? = id.takeIf { it != ANY }
}

private val choices = Modes.all.map { Choice(it.id, it.name, it.tagline) } + Choice(ANY, "Surprise me", "Any mode, any topic")

@Composable
fun PitchTab(app: AppState) {
    val settings by app.library.settings.collectAsState()
    var chosen by rememberSaveable { mutableStateOf(settings.lastMode) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 600.dp && maxWidth > maxHeight || maxWidth > 760.dp
        val low = maxHeight < 480.dp
        Page(maxWidth = if (wide) 1240 else 600) {
            TopBar("Quick Pitch.io") {
                IconButton(Icons.Settings, "Settings") { app.open(Screen.Preferences) }
            }
            Expand(app.updates.release != null && !app.updates.hidden) { UpdateBar(app, Modifier.widthIn(max = 600.dp).padding(start = 20.dp, end = 20.dp, bottom = 10.dp)) { app.updates.hide() } }
            if (wide) Wall(chosen, low) { chosen = it } else Deck(chosen) { chosen = it }
            val liveQa = @Composable { modifier: Modifier -> LineButton("Live Q&A", modifier, Icons.Chat) { app.open(Screen.TalkSetup(chosen.takeIf { it != ANY } ?: settings.lastMode)) } }
            // On a phone on its side, a second row of buttons would leave nothing of the posters.
            if (!low) liveQa(Modifier.widthIn(max = 600.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(start = 20.dp, end = 20.dp, top = 14.dp))
            Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(start = 20.dp, end = 20.dp, top = if (low) 14.dp else 10.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (low) liveQa(Modifier.weight(1f))
                LineButton("My topic", Modifier.weight(1f)) {
                    app.open(Screen.Setup(chosen.takeIf { it != ANY } ?: settings.lastMode))
                }
                SolidButton("Quick pitch", Modifier.weight(1.4f), Icons.Shuffle) { app.open(Screen.Quick(chosen.takeIf { it != ANY })) }
            }
        }
    }
}

/** One poster at a time, with the next one peeking in. Each set builds itself as you swipe to it. */
@Composable
private fun ColumnScope.Deck(chosen: String, onSelect: (String) -> Unit) {
    val pager = rememberPagerState(choices.indexOfFirst { it.id == chosen }.coerceAtLeast(0)) { choices.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onSelect(choices[it].id) } }
    fun show(page: Int) { scope.launch { pager.animateScrollToPage(page, animationSpec = tween(620, easing = Settle)) } }

    HorizontalPager(pager, Modifier.weight(1f).padding(top = 4.dp), contentPadding = PaddingValues(horizontal = 32.dp), pageSpacing = 12.dp, beyondViewportPageCount = 1) { page ->
        val front = page == pager.currentPage
        val choice = choices[page]
        fun away() = abs(pager.getOffsetDistanceInPages(page)).coerceAtMost(1f)
        Poster(
            choice.modeId, choice.name, choice.tagline, alive = front,
            modifier = Modifier.fillMaxSize().then(if (front) Modifier.sharedPoster() else Modifier).graphicsLayer {
                val scale = 1f - away() * .07f
                scaleX = scale
                scaleY = scale
            },
            up = { 1f - away() },
            onTap = { if (!front) show(page) },
        )
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEachIndexed { i, choice ->
            val picked = i == pager.currentPage
            val lift by animateFloatAsState(if (picked) 1f else 0f, spring(dampingRatio = .55f, stiffness = 420f))
            Box(
                Modifier.weight(1f).widthIn(max = 56.dp)
                    .selectable(picked, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { show(i) }
                    .semantics { contentDescription = choice.name }
                    .padding(vertical = 4.dp).aspectRatio(1f)
                    .graphicsLayer {
                        val scale = .84f + .2f * lift
                        scaleX = scale
                        scaleY = scale
                        translationY = -3.dp.toPx() * lift
                    },
                contentAlignment = Alignment.Center,
            ) { Emblem(choice.modeId, size = 44.dp) }
        }
    }
}

/** With room to spare, all the posters hang side by side. A phone on its side is too [low] for them, so it gets labels. */
@Composable
private fun ColumnScope.Wall(chosen: String, low: Boolean, onSelect: (String) -> Unit) {
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        for (row in choices.chunked(4)) Row(Modifier.weight(1f)) {
            for (choice in row) {
                val picked = choice.id == chosen
                val ring by animateFloatAsState(if (picked) 1f else 0f, tween(260, easing = Settle))
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(picked, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onSelect(choice.id) }
                        .semantics { contentDescription = choice.name }
                        .border(3.dp, Look.colors.ink.copy(alpha = ring), RoundedCornerShape(if (low) 24.dp else 34.dp)).padding(if (low) 5.dp else 7.dp),
                ) {
                    if (low) {
                        val skin = skinOf(choice.modeId)
                        Row(
                            Modifier.fillMaxSize().then(if (picked) Modifier.sharedPoster() else Modifier).clip(RoundedCornerShape(19.dp)).background(skin.ground).padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Emblem(choice.modeId, size = 34.dp)
                            OneLine(choice.name, Modifier.padding(start = 8.dp), Look.type.heading, skin.on)
                        }
                    } else Poster(
                        choice.modeId, choice.name, choice.tagline, alive = picked,
                        modifier = Modifier.fillMaxSize().then(if (picked) Modifier.sharedPoster() else Modifier),
                        title = Look.type.poster.copy(fontSize = 32.sp, lineHeight = 36.sp),
                        onTap = { onSelect(choice.id) },
                    )
                }
            }
        }
    }
}
