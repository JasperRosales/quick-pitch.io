package io.quickpitch.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Settle
import io.quickpitch.app.ui.Text
import kotlin.math.roundToInt

/**
 * One line, one axis. The caption reads out the latest value, or whichever point is under the finger or
 * cursor. [band] shades a target range.
 */
@Composable
fun LineChart(
    values: List<Int>,
    range: IntRange,
    description: String,
    caption: (Int?) -> String,
    modifier: Modifier = Modifier,
    band: IntRange? = null,
    animate: Boolean = true,
) {
    val colors = Look.colors
    var touched by remember(values) { mutableStateOf<Int?>(null) }
    val drawn = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(1100, 250, Settle)) }

    Column(modifier) {
        Text(caption(touched), style = Look.type.small, color = colors.soft)
        Box(
            Modifier.fillMaxWidth().padding(top = 8.dp).height(96.dp).semantics { contentDescription = description }
                .pointerInput(values) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.first()
                            // A finger must be down; a mouse only has to hover.
                            val gone = event.type == PointerEventType.Exit || event.type == PointerEventType.Release
                            touched = if (gone || values.size < 2) null else {
                                ((change.position.x / size.width) * (values.size - 1)).roundToInt().coerceIn(values.indices)
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                val dot = 5.dp.toPx()
                val width = size.width - dot * 2
                fun y(value: Int) = dot + (size.height - dot * 2) * (1 - (value.coerceIn(range) - range.first).toFloat() / (range.last - range.first))
                fun point(i: Int) = Offset(dot + if (values.size == 1) width else width * i / (values.size - 1), y(values[i]))

                if (band != null) drawRoundRect(colors.line, Offset(0f, y(band.last)), Size(size.width, y(band.first) - y(band.last)), CornerRadius(6.dp.toPx()))
                else drawRect(colors.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))

                val line = Path().apply { values.indices.forEach { i -> point(i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
                val visible = if (drawn.value >= 1f) line else Path().also { part ->
                    PathMeasure().run { setPath(line, false); getSegment(0f, length * drawn.value, part) }
                }
                drawPath(visible, colors.ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

                val focus = touched ?: values.lastIndex.takeIf { drawn.value >= 1f } ?: return@Canvas
                val at = point(focus)
                if (touched != null) drawLine(colors.soft, Offset(at.x, 0f), Offset(at.x, size.height), 1.dp.toPx())
                drawCircle(colors.wash, dot + 3.dp.toPx(), at)
                drawCircle(colors.ink, dot, at)
            }
        }
    }
}
