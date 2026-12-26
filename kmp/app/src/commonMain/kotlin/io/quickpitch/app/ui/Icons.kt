package io.quickpitch.app.ui

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size

private fun icon(path: String, filled: Boolean = false): ImageVector = ImageVector.Builder(
    defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = addPathNodes(path),
    fill = if (filled) SolidColor(Color.Black) else null,
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 1.6f,
    strokeLineCap = StrokeCap.Square,
    strokeLineJoin = StrokeJoin.Miter,
).build()

object Icons {
    val Back = icon("M19 12 H5 M11 6 L5 12 L11 18")
    val Close = icon("M6 6 L18 18 M18 6 L6 18")
    val Settings = icon("M4 8 H13 M19 8 H20 M4 16 H5 M11 16 H20 M13 5 H19 V11 H13 Z M5 13 H11 V19 H5 Z")
    val Shuffle = icon("M4 7 H8 L16 17 H20 M17 14 L20 17 L17 20 M4 17 H8 L10 14.5 M14 9.5 L16 7 H20 M17 4 L20 7 L17 10")
    val Pause = icon("M8 6 V18 M16 6 V18")
    val Play = icon("M8 5.5 L18 12 L8 18.5 Z", filled = true)
    val Check = icon("M5 12.5 L10 17.5 L19 7")
    val Trash = icon("M5 7 H19 M10 7 V4 H14 V7 M7 7 L8 20 H16 L17 7")
    val Edit = icon("M5 19 V15.5 L15.5 5 L19 8.5 L8.5 19 Z")
    val Plus = icon("M12 5 V19 M5 12 H19")
    val Down = icon("M6 9.5 L12 15.5 L18 9.5")
    val Next = icon("M9 6 L15 12 L9 18")
}

@Composable
fun Icon(image: ImageVector, label: String?, modifier: Modifier = Modifier, tint: Color = Look.colors.ink, size: Dp = 22.dp) {
    Image(rememberVectorPainter(image), label, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
