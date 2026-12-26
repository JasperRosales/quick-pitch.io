package io.quickpitch.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.quickpitch.app.res.Res
import io.quickpitch.app.res.jetbrainsmono_regular
import io.quickpitch.app.res.jetbrainsmono_semibold
import io.quickpitch.app.res.merriweather_bold
import io.quickpitch.app.res.merriweather_regular
import io.quickpitch.core.Theme
import org.jetbrains.compose.resources.Font

/** The web app's warm stone greys, with its orange kept for one thing per screen. */
@Immutable
data class Palette(
    val paper: Color,
    val ink: Color,
    val soft: Color,
    val line: Color,
    val wash: Color,
    val accent: Color,
    val danger: Color,
    val dark: Boolean,
)

private val light = Palette(
    paper = Color(0xFFFFFFFF), ink = Color(0xFF0C0A09), soft = Color(0xFF736560), line = Color(0xFFE8E4E3),
    wash = Color(0xFFF3F1F1), accent = Color(0xFFF54900), danger = Color(0xFFE7000B), dark = false,
)
private val dark = Palette(
    paper = Color(0xFF0C0A09), ink = Color(0xFFFBFAF9), soft = Color(0xFFABA09C), line = Color(0xFF2C2927),
    wash = Color(0xFF1D1816), accent = Color(0xFFFF6900), danger = Color(0xFFFF6467), dark = true,
)

@Immutable
class Type(serif: FontFamily, mono: FontFamily) {
    val display = TextStyle(fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 42.sp, letterSpacing = (-0.4).sp)
    val title = TextStyle(fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp)
    val heading = TextStyle(fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp)
    val reading = TextStyle(fontFamily = serif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 28.sp)
    val body = TextStyle(fontFamily = mono, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontFamily = mono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp)
    val digits = TextStyle(fontFamily = mono, fontWeight = FontWeight.SemiBold, fontSize = 72.sp, lineHeight = 80.sp, letterSpacing = (-3).sp)
}

val LocalPalette = staticCompositionLocalOf { light }
val LocalType = staticCompositionLocalOf<Type> { error("No theme") }

object Look {
    val colors: Palette @Composable get() = LocalPalette.current
    val type: Type @Composable get() = LocalType.current
}

@Composable
fun QuickPitchTheme(theme: Theme, content: @Composable () -> Unit) {
    val isDark = when (theme) {
        Theme.System -> isSystemInDarkTheme()
        Theme.Light -> false
        Theme.Dark -> true
    }
    val serif = FontFamily(Font(Res.font.merriweather_regular, FontWeight.Normal), Font(Res.font.merriweather_bold, FontWeight.Bold))
    val mono = FontFamily(Font(Res.font.jetbrainsmono_regular, FontWeight.Normal), Font(Res.font.jetbrainsmono_semibold, FontWeight.SemiBold))
    CompositionLocalProvider(
        LocalPalette provides if (isDark) dark else light,
        LocalType provides remember(serif, mono) { Type(serif, mono) },
        content = content,
    )
}

/** The page colour, easing between light and dark. */
@Composable
fun paperColor(): Color {
    val color by animateColorAsState(Look.colors.paper, tween(300))
    return color
}
