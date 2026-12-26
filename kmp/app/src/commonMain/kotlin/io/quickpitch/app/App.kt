package io.quickpitch.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.quickpitch.app.screens.EditorScreen
import io.quickpitch.app.screens.HistoryTab
import io.quickpitch.app.screens.MaterialScreen
import io.quickpitch.app.screens.MaterialsTab
import io.quickpitch.app.screens.PitchTab
import io.quickpitch.app.screens.QuickScreen
import io.quickpitch.app.screens.ReviewScreen
import io.quickpitch.app.screens.SettingsScreen
import io.quickpitch.app.screens.SetupScreen
import io.quickpitch.app.screens.StageScreen
import io.quickpitch.app.ui.LocalKeyboardInUse
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Notice
import io.quickpitch.app.ui.QuickPitchTheme
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.paperColor
import io.quickpitch.app.ui.watchKeyboard

@OptIn(ExperimentalSharedTransitionApi::class)
private val LocalShared = compositionLocalOf<Pair<SharedTransitionScope, AnimatedVisibilityScope>?> { null }

/** Carries a topic from screen to screen, so the words you were dealt are the words you walk on with. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedTopic(topic: String): Modifier {
    val (shared, visibility) = LocalShared.current ?: return this
    return with(shared) {
        this@sharedTopic.sharedBounds(
            rememberSharedContentState("topic $topic"), visibility,
            enter = fadeIn(tween(250)), exit = fadeOut(tween(250)),
            boundsTransform = { _, _ -> tween(520, easing = Settle) },
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun App(app: AppState) {
    val settings by app.library.settings.collectAsState()
    QuickPitchTheme(settings.theme) {
        val paper = paperColor()
        val keyboard = LocalKeyboardInUse.current
        Box(Modifier.fillMaxSize().watchKeyboard(keyboard).drawBehind { drawRect(paper) }) {
            if (app.ready) SharedTransitionLayout {
                val keeper = rememberSaveableStateHolder()
                AnimatedContent(
                    targetState = app.depth to app.screen,
                    transitionSpec = {
                        val forward = targetState.first >= initialState.first
                        val side = if (forward) 1 else -1
                        (slideInHorizontally(tween(420, easing = Settle)) { side * it / 10 } + fadeIn(tween(260, 40)))
                            .togetherWith(slideOutHorizontally(tween(420, easing = Settle)) { -side * it / 16 } + fadeOut(tween(140)))
                    },
                    contentKey = { (depth, screen) -> depth to key(screen) },
                ) { (depth, screen) ->
                    CompositionLocalProvider(LocalShared provides (this@SharedTransitionLayout to this@AnimatedContent)) {
                        keeper.SaveableStateProvider("$depth ${key(screen)}") { Show(app, screen) }
                    }
                }
            }
            Notice(app.notice, { app.notice = null }, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing))
        }
        OnBack(app.canGoBack) { app.back() }
    }
}

private fun key(screen: Screen): String = when (screen) {
    is Screen.Stage -> "Stage ${screen.run.hashCode()}"
    else -> screen.toString()
}

@Composable
private fun Show(app: AppState, screen: Screen) {
    when (screen) {
        Screen.Home -> Home(app)
        is Screen.Quick -> QuickScreen(app, screen.modeId)
        is Screen.Setup -> SetupScreen(app, screen.modeId, screen.materialId)
        is Screen.Stage -> StageScreen(app, screen.run)
        is Screen.Review -> ReviewScreen(app, screen.sessionId, screen.fresh)
        is Screen.MaterialView -> MaterialScreen(app, screen.id)
        is Screen.Editor -> EditorScreen(app, screen.id)
        Screen.Preferences -> SettingsScreen(app)
    }
}

@Composable
private fun Home(app: AppState) {
    val keeper = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        AnimatedContent(
            // The tab bar already clears the gesture area, so the pages above it must not clear it again.
            app.tab, Modifier.weight(1f).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
            transitionSpec = {
                val side = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (slideInHorizontally(tween(380, easing = Settle)) { side * it / 14 } + fadeIn(tween(220, 40))) togetherWith fadeOut(tween(110))
            },
        ) { tab ->
            keeper.SaveableStateProvider(tab.name) {
                when (tab) {
                    Tab.Pitch -> PitchTab(app)
                    Tab.Materials -> MaterialsTab(app)
                    Tab.History -> HistoryTab(app)
                }
            }
        }
        Tabs(app.tab) { app.tab = it }
    }
}

@Composable
private fun Tabs(selected: Tab, onSelect: (Tab) -> Unit) {
    val colors = Look.colors
    val place by animateFloatAsState(selected.ordinal.toFloat(), tween(380, easing = Settle))
    Box(
        Modifier.fillMaxWidth().background(colors.paper)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth().drawBehind {
                drawRect(colors.line, size = Size(size.width, 1.dp.toPx()))
                val width = size.width / Tab.entries.size
                drawRect(colors.ink, Offset(width * place, 0f), Size(width, 2.dp.toPx()))
            },
        ) {
            for (tab in Tab.entries) {
                Box(
                    Modifier.weight(1f).selectable(tab == selected, interactionSource = null, indication = null, role = Role.Tab) { onSelect(tab) }.heightIn(min = 56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tab.name, style = if (tab == selected) Look.type.strong else Look.type.body, color = if (tab == selected) colors.ink else colors.soft)
                }
            }
        }
    }
}
