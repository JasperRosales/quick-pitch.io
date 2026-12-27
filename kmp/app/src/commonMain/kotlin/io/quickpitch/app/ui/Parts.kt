package io.quickpitch.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Fast start, long settle. Used for everything that moves into place. */
val Settle = CubicBezierEasing(.16f, 1f, .3f, 1f)

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Look.type.body,
    color: Color = Look.colors.ink,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(text, modifier, style.merge(color = color, textAlign = align ?: TextAlign.Unspecified), overflow = TextOverflow.Ellipsis, maxLines = maxLines)
}

/** One line that gets smaller before it gets cut off, for labels that must stay whole with large text turned on. */
@Composable
fun OneLine(text: String, modifier: Modifier = Modifier, style: TextStyle = Look.type.strong, color: Color = Look.colors.ink) {
    BasicText(
        text, modifier, style.merge(color = color), overflow = TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
        autoSize = TextAutoSize.StepBased(style.fontSize * .5f, style.fontSize, .5.sp),
    )
}

/** Keeps the page readable on wide windows and clear of notches and keyboards. */
@Composable
fun Page(modifier: Modifier = Modifier, maxWidth: Int = 600, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxWidth.dp).fillMaxSize(), content = content)
    }
}

/** Gives under the finger instead of rippling, and shows a focus outline for keyboard users. */
fun Modifier.press(enabled: Boolean = true, label: String? = null, role: Role = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessMediumLow * 2))
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.focusRing(source).clickable(source, indication = null, enabled = enabled, onClickLabel = label, role = role, onClick = onClick)
}

private fun Modifier.focusRing(source: MutableInteractionSource): Modifier = composed {
    val focused by source.collectIsFocusedAsState()
    if (focused && LocalKeyboardInUse.current.value) border(2.dp, Look.colors.accent, Shapes.control) else this
}

/** True while someone is moving around with the keyboard. A click or touch turns the focus outline off again. */
val LocalKeyboardInUse = staticCompositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

fun Modifier.watchKeyboard(inUse: MutableState<Boolean>): Modifier = onPreviewKeyEvent {
    if (it.key == Key.Tab) inUse.value = true
    false
}.pointerInput(inUse) {
    awaitPointerEventScope {
        while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) inUse.value = false
    }
}

/** Lets moving text melt into the page instead of being cut off. */
fun Modifier.fadeEdges(paper: Color, top: Dp = 28.dp, bottom: Dp = 28.dp): Modifier = drawWithCache {
    val clear = paper.copy(alpha = 0f)
    val above = Brush.verticalGradient(listOf(paper, clear), 0f, top.toPx())
    val below = Brush.verticalGradient(listOf(clear, paper), size.height - bottom.toPx(), size.height)
    onDrawWithContent {
        drawContent()
        if (top > 0.dp) drawRect(above, size = Size(size.width, top.toPx()))
        if (bottom > 0.dp) drawRect(below, Offset(0f, size.height - bottom.toPx()), Size(size.width, bottom.toPx()))
    }
}

@Composable
fun SolidButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    fill: Color = Look.colors.ink,
    on: Color = Look.colors.paper,
    onClick: () -> Unit,
) {
    val alpha by animateFloatAsState(if (enabled) 1f else .35f)
    Row(
        modifier.press(enabled, onClick = onClick).graphicsLayer { this.alpha = alpha }.clip(Shapes.control).background(fill).heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = on, size = 20.dp)
        OneLine(text, Modifier.weight(1f, fill = false), color = on)
    }
}

@Composable
fun LineButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, fill: Color = Look.colors.wash, onClick: () -> Unit) {
    Row(
        modifier.press(onClick = onClick).clip(Shapes.control).background(fill).heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, size = 20.dp)
        OneLine(text, Modifier.weight(1f, fill = false))
    }
}

@Composable
fun IconButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = Look.colors.ink, onClick: () -> Unit) {
    Box(modifier.size(48.dp).press(label = label, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint)
    }
}

/** Asks once more in place, instead of opening a dialog. */
@Composable
fun DeleteButton(label: String, onDelete: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(3000)
            armed = false
        }
    }
    AnimatedContent(armed, transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) }, contentAlignment = Alignment.CenterEnd) { asking ->
        if (asking) {
            Box(Modifier.heightIn(min = 48.dp).press(onClick = onDelete).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text("Delete?", style = Look.type.strong, color = Look.colors.danger)
            }
        } else {
            IconButton(Icons.Trash, label, tint = Look.colors.soft) { armed = true }
        }
    }
}

@Composable
fun TopBar(title: String = "", onBack: (() -> Unit)? = null, icon: ImageVector = Icons.Back, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(icon, if (icon == Icons.Close) "Close" else "Back", onClick = onBack) else Spacer(Modifier.size(8.dp))
        Text(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, style = Look.type.heading, maxLines = 1)
        actions()
    }
}

/** A row of choices with a mark that slides under the chosen one. */
@Composable
fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp), onSelect: (T) -> Unit) {
    val colors = Look.colors
    Row(modifier.horizontalScroll(rememberScrollState()).padding(contentPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) {
            val chosen = option == selected
            val fill by animateFloatAsState(if (chosen) 1f else 0f, tween(280, easing = Settle))
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier.focusRing(source)
                    .selectable(chosen, source, indication = null, role = Role.RadioButton) { onSelect(option) }
                    .clip(CircleShape).background(lerp(colors.wash, colors.ink, fill))
                    .heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), color = if (chosen) colors.paper else colors.ink, maxLines = 1)
            }
        }
    }
}

/** A few equal choices side by side, with a thumb that slides to the chosen one. */
@Composable
fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, fill: Color = Look.colors.ink, on: Color = Look.colors.paper, track: Color = Look.colors.wash, onSelect: (T) -> Unit) {
    val place by animateFloatAsState(options.indexOf(selected).coerceAtLeast(0).toFloat(), spring(dampingRatio = .8f, stiffness = 420f))
    val thumb by animateColorAsState(fill, tween(300))
    Row(
        modifier.fillMaxWidth().clip(Shapes.control).background(track).padding(4.dp).drawBehind {
            val width = size.width / options.size
            drawRoundRect(thumb, Offset(width * place, 0f), Size(width, size.height), CornerRadius(12.dp.toPx()))
        },
    ) {
        for (option in options) {
            val chosen = option == selected
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier.weight(1f).focusRing(source).selectable(chosen, source, indication = null, role = Role.RadioButton) { onSelect(option) }.heightIn(min = 44.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label(option), style = if (chosen) Look.type.strong else Look.type.body, color = if (chosen) on else Look.colors.ink, maxLines = 1) }
        }
    }
}

/** A quiet surface that groups one thing. */
@Composable
fun Panel(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(20.dp), content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Shapes.panel).background(Look.colors.wash).padding(padding), content = content)
}

/** The name of a panel, with a small picture of what it's about. */
@Composable
fun PanelTitle(icon: ImageVector, text: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, size = 20.dp)
        Text(text, Modifier.weight(1f).padding(start = 10.dp).semantics { heading() }, style = Look.type.strong, maxLines = 1)
        actions()
    }
}

/** A score as a ring that closes at 100. */
@Composable
fun ScoreRing(score: Int, modifier: Modifier = Modifier) {
    val colors = Look.colors
    Box(
        modifier.size(48.dp).drawBehind {
            val width = 4.dp.toPx()
            val inset = Offset(width / 2, width / 2)
            val ring = Size(size.width - width, size.height - width)
            drawArc(colors.line, 0f, 360f, false, inset, ring, style = Stroke(width))
            drawArc(colors.ink, -90f, 3.6f * score, false, inset, ring, style = Stroke(width, cap = StrokeCap.Round))
        }.semantics(mergeDescendants = true) { contentDescription = "Score $score" },
        contentAlignment = Alignment.Center,
    ) { Text(score.toString(), style = Look.type.strong) }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 20.dp).semantics { heading() }, style = Look.type.small, color = Look.colors.soft)
}

@Composable
fun Rule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Look.colors.line))
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Look.type.body,
    singleLine: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    /** For writing on something other than the page. */
    color: Color = Color.Unspecified,
) {
    val colors = Look.colors
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val grow by animateFloatAsState(if (focused) 1f else 0f, tween(300, easing = Settle))
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = hint },
        textStyle = style.copy(color = color.takeOrElse { colors.ink }), singleLine = singleLine, keyboardOptions = keyboard,
        cursorBrush = SolidColor(color.takeOrElse { colors.accent }), interactionSource = source, visualTransformation = transformation,
        decorationBox = { field ->
            Box(
                Modifier.drawBehind {
                    if (!singleLine) return@drawBehind
                    val y = size.height - 1.dp.toPx()
                    drawRect(if (color.isSpecified) color.copy(alpha = .35f) else colors.line, Offset(0f, y), Size(size.width, 1.dp.toPx()))
                    drawRect(color.takeOrElse { colors.ink }, Offset(0f, y), Size(size.width * grow, 2.dp.toPx()))
                }.padding(vertical = 10.dp),
            ) {
                if (value.isEmpty()) Text(hint, style = style, color = if (color.isSpecified) color.copy(alpha = .72f) else colors.soft, maxLines = if (singleLine) 1 else Int.MAX_VALUE)
                field()
            }
        },
    )
}

/** Brings a block in after the ones above it. Used once, when results arrive. */
@Composable
fun Reveal(order: Int, animate: Boolean, content: @Composable () -> Unit) {
    val shown = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        delay(order * 90L)
        shown.animateTo(1f, tween(600, easing = Settle))
    }
    Box(
        Modifier.graphicsLayer {
            alpha = shown.value
            translationY = (1 - shown.value) * 28.dp.toPx()
        },
    ) { content() }
}

/** Digits that roll only where they change. */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = text }) {
        text.forEachIndexed { i, char ->
            // Columns are counted from the right, so 10:00 turning into 9:59 rolls the digits that changed.
            key(text.length - i) {
                AnimatedContent(
                    char,
                    transitionSpec = {
                        (slideInVertically(tween(320, easing = Settle)) { it / 2 } + fadeIn(tween(160)))
                            .togetherWith(slideOutVertically(tween(320, easing = Settle)) { -it / 2 } + fadeOut(tween(120)))
                            .using(SizeTransform(clip = false))
                    },
                ) { Text(it.toString(), style = style, color = color) }
            }
        }
    }
}

@Composable
fun Notice(message: String?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var last by remember { mutableStateOf("") }
    if (message != null) last = message
    LaunchedEffect(message) {
        if (message != null) {
            delay(6000)
            onDismiss()
        }
    }
    AnimatedVisibility(
        message != null, modifier,
        enter = slideInVertically(tween(350, easing = Settle)) { -it } + fadeIn(),
        exit = slideOutVertically(tween(200)) { -it / 2 } + fadeOut(tween(150)),
    ) {
        Row(Modifier.widthIn(max = 560.dp).padding(16.dp).clip(Shapes.control).background(Look.colors.ink).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(last, Modifier.weight(1f).padding(vertical = 12.dp), color = Look.colors.paper)
            IconButton(Icons.Close, "Dismiss", tint = Look.colors.paper, onClick = onDismiss)
        }
    }
}

@Composable
fun Expand(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = expandVertically(tween(320, easing = Settle)) + fadeIn(tween(250, 60)),
        exit = shrinkVertically(tween(220, easing = Settle)) + fadeOut(tween(100)),
    ) { content() }
}
