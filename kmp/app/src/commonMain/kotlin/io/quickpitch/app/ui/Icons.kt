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
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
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
    val Download = icon("M12 4 V15 M7 10.5 L12 15.5 L17 10.5 M5 20 H19")
    val Next = icon("M9 6 L15 12 L9 18")
    val Mic = icon("M9 6 C9 2 15 2 15 6 V11 C15 15 9 15 9 11 Z M5.5 11 C5.5 19.5 18.5 19.5 18.5 11 M12 17.5 V21")
    val Papers = icon("M8 4 H15 L19 8 V17 H8 Z M15 4 V8 H19 M5 8 V20 H15")
    val Trend = icon("M4 19 H20 M5.5 14.5 L10 9.5 L13.5 12.5 L19 5.5 M15 5.5 H19 V9.5")
    val Clock = icon("M12 3.5 C23.300 3.500 23.300 20.500 12 20.500 C0.700 20.500 0.700 3.500 12 3.500 Z M12 7.5 V12.300 L15.500 14.500")
    val Target = icon("M12 3.5 C23.300 3.500 23.300 20.500 12 20.500 C0.700 20.500 0.700 3.500 12 3.500 Z M12 8.500 C16.700 8.500 16.700 15.500 12 15.500 C7.300 15.500 7.300 8.500 12 8.500 Z")
    val Chat = icon("M4 5 H20 V16 H11 L7 20 V16 H4 Z")
    val Blocks = icon("M4 5 H20 V9 H4 Z M4 13 H11 V19 H4 Z M15 13 H20 V19 H15 Z")
    val Megaphone = icon("M4 10 V14 H8 L18 19 V5 L8 10 Z M8 14.500 V19 H11 V16")
    val Wave = icon("M4 10 V14 M8 6 V18 M12 9 V15 M16 4 V20 M20 10 V14")
    val Spark = icon("M12 3 C12.800 9 15 11.200 21 12 C15 12.800 12.800 15 12 21 C11.200 15 9 12.800 3 12 C9 11.200 11.200 9 12 3 Z")
    val Lock = icon("M6 11 H18 V20 H6 Z M8.500 11 V8 C8.500 3.500 15.500 3.500 15.500 8 V11")
    val Key = icon("M8 11 C13 11 13 19 8 19 C3 19 3 11 8 11 Z M11 12.500 L19 4.500 M16 7.500 L19 10.500")
    val Contrast = icon("M12 3.500 C23.300 3.500 23.300 20.500 12 20.500 C0.700 20.500 0.700 3.500 12 3.500 Z M12 3.500 V20.500 M15.500 6 V18")
}

@Composable
fun Icon(image: ImageVector, label: String?, modifier: Modifier = Modifier, tint: Color = Look.colors.ink, size: Dp = 22.dp) {
    Image(rememberVectorPainter(image), label, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
