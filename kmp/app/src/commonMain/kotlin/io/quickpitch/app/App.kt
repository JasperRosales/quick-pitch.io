package io.quickpitch.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.IntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.quickpitch.app.screens.EditorScreen
import io.quickpitch.app.screens.HistoryTab
import io.quickpitch.app.screens.MaterialScreen
import io.quickpitch.app.screens.MaterialsTab
import io.quickpitch.app.screens.PitchTab
import io.quickpitch.app.screens.QuickScreen
import io.quickpitch.app.screens.ReviewScreen
import io.quickpitch.app.screens.SettingsScreen
import io.quickpitch.app.screens.SetupScreen
import io.quickpitch.app.screens.SplashScreen
import io.quickpitch.app.screens.StageScreen
import io.quickpitch.app.screens.TalkScreen
import io.quickpitch.app.screens.TalkSetupScreen
import io.quickpitch.app.ui.Icon
import io.quickpitch.app.ui.Icons
import io.quickpitch.app.ui.LocalKeyboardInUse
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Notice
import io.quickpitch.app.ui.QuickPitchTheme
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.paperColor
import io.quickpitch.app.ui.watchKeyboard
import kotlinx.coroutines.delay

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
            // Topics ride on top of the poster they're printed on.
            zIndexInOverlay = 1f,
        )
    }
}

/**
 * Carries the poster itself: from the wall at home, to the card you prepare on, to the whole screen as you
 * walk on stage, and back to a card with your score.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedPoster(): Modifier {
    val (shared, visibility) = LocalShared.current ?: return this
    return with(shared) {
        this@sharedPoster.sharedBounds(
            rememberSharedContentState("poster"), visibility,
            enter = fadeIn(tween(320)), exit = fadeOut(tween(320)),
            boundsTransform = { _, _ -> tween(560, easing = Settle) },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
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
        val touches = remember { mutableIntStateOf(0) }
        StayAwake(app, touches)
        Box(Modifier.fillMaxSize().watchKeyboard(keyboard).onTouch { touches.intValue++ }.drawBehind { drawRect(paper) }) {
            if (app.ready || app.screen == Screen.Splash) SharedTransitionLayout {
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
                        var settled by remember { mutableStateOf(transition.currentState == EnterExitState.Visible) }
                        LaunchedEffect(Unit) {
                            delay(DOUBLE_TAP_MS)
                            settled = true
                        }
                        val leaving = transition.targetState == EnterExitState.PostExit
                        Box(if (leaving || !settled) Modifier.ignoreTouch() else Modifier) {
                            val name = "$depth ${key(screen)}"
                            keeper.SaveableStateProvider(name) { Show(app, screen) }
                            // Only screens you can go back to are remembered. A closed one starts afresh next time.
                            DisposableEffect(name) { onDispose { if (!app.holds(depth, screen)) keeper.removeState(name) } }
                        }
                    }
                }
            }
            // Below the top bar, so it never sits on the way back.
            Notice(app.notice, { app.notice = null }, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 56.dp))
        }
        OnBack(app.canGoBack) { app.back() }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { app.shown() }
    }
}

/** On its own, so that a touch doesn't draw the whole app again. */
@Composable
private fun StayAwake(app: AppState, touches: IntState) {
    LaunchedEffect(app.screen, touches.intValue) {
        app.idle = false
        delay(app.patience)
        app.idle = true
    }
    KeepAwake(app.awake)
}

private const val DOUBLE_TAP_MS = 250L

/** Hears about every touch and leaves it for whatever is underneath. */
private fun Modifier.onTouch(action: () -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) action() }
}

/** While one screen gives way to another, the second half of a double tap could land on either. */
private fun Modifier.ignoreTouch(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}

private fun key(screen: Screen): String = when (screen) {
    is Screen.Stage -> "Stage ${screen.run.hashCode()}"
    is Screen.Talk -> "Talk ${screen.run.hashCode()}"
    else -> screen.toString()
}

@Composable
private fun Show(app: AppState, screen: Screen) {
    when (screen) {
        Screen.Splash -> SplashScreen(app)
        Screen.Home -> Home(app)
        is Screen.Quick -> QuickScreen(app, screen.modeId)
        is Screen.Setup -> SetupScreen(app, screen.modeId, screen.materialId)
        is Screen.Stage -> StageScreen(app, screen.run)
        is Screen.TalkSetup -> TalkSetupScreen(app, screen.modeId, screen.topic)
        is Screen.Talk -> TalkScreen(app, screen.run)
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

private val Tab.icon get() = when (this) {
    Tab.Pitch -> Icons.Mic
    Tab.Materials -> Icons.Papers
    Tab.History -> Icons.Trend
}

@Composable
private fun Tabs(selected: Tab, onSelect: (Tab) -> Unit) {
    val colors = Look.colors
    val place by animateFloatAsState(selected.ordinal.toFloat(), spring(dampingRatio = .75f, stiffness = 380f))
    Box(
        Modifier.fillMaxWidth().background(colors.paper)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.widthIn(max = 600.dp).fillMaxWidth().drawBehind {
                val width = size.width / Tab.entries.size
                val pill = Size(60.dp.toPx(), 32.dp.toPx())
                drawRoundRect(colors.ink, Offset(width * (place + .5f) - pill.width / 2, 6.dp.toPx()), pill, CornerRadius(pill.height / 2))
            },
        ) {
            for (tab in Tab.entries) {
                val chosen = tab == selected
                Column(
                    Modifier.weight(1f).selectable(chosen, interactionSource = null, indication = null, role = Role.Tab) { onSelect(tab) }.padding(top = 11.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val tint by animateColorAsState(if (chosen) colors.paper else colors.soft, tween(200))
                    Icon(tab.icon, null, tint = tint)
                    Text(tab.name, Modifier.padding(top = 7.dp), style = if (chosen) Look.type.small.copy(fontWeight = FontWeight.SemiBold) else Look.type.small, color = if (chosen) colors.ink else colors.soft)
                }
            }
        }
    }
}
