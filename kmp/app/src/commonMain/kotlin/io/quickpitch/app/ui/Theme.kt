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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.quickpitch.app.res.Res
import io.quickpitch.app.res.jetbrainsmono_regular
import io.quickpitch.app.res.jetbrainsmono_semibold
import io.quickpitch.app.res.merriweather_black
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
/** Also worn by the stage in either theme: the house lights go down when a pitch starts. */
val dark = Palette(
    paper = Color(0xFF0C0A09), ink = Color(0xFFFBFAF9), soft = Color(0xFFABA09C), line = Color(0xFF2C2927),
    wash = Color(0xFF1D1816), accent = Color(0xFFFF6900), danger = Color(0xFFFF6467), dark = true,
)

/** The inks everything is printed in: posters, props and the mascot. */
object Inks {
    val ink = Color(0xFF16100C)
    val cream = Color(0xFFFFF6EC)
    val juice = Color(0xFFFF7A1A)
    val foam = Color(0xFFFFA04D)
    val sun = Color(0xFFFFD23F)
    val rose = Color(0xFFFF8FB1)
    val cobalt = Color(0xFF2B4BDB)
}

/** The colours of one kind of pitch. [tone] is a step darker than [ground] for scenery, and [bright] reads on black. */
@Immutable
class Skin(val ground: Color, val on: Color, val tone: Color, val bright: Color)

private val skins = mapOf(
    "business" to Skin(Color(0xFFFFC93C), Inks.ink, Color(0xFFF5B31B), Color(0xFFFFC93C)),
    "debate" to Skin(Inks.cobalt, Inks.cream, Color(0xFF1E38B4), Color(0xFF93A7FF)),
    "elevator" to Skin(Color(0xFF8FD3F0), Inks.ink, Color(0xFF6CBADB), Color(0xFF8FD3F0)),
    "sales" to Skin(Color(0xFFFFA6C1), Inks.ink, Color(0xFFF988AB), Color(0xFFFFA6C1)),
    "academic" to Skin(Color(0xFF0F7553), Inks.cream, Color(0xFF0B5D42), Color(0xFF62D6A8)),
    "interview" to Skin(Color(0xFFC5B4FF), Inks.ink, Color(0xFFAC97F5), Color(0xFFC5B4FF)),
    "story" to Skin(Color(0xFF251E66), Inks.cream, Color(0xFF352C8C), Color(0xFFFFE08A)),
)
private val surprise = Skin(Color(0xFFFF6B2C), Inks.ink, Color(0xFFF2571A), Color(0xFFFF8A55))

/** Null is the "Surprise me" poster. */
fun skinOf(modeId: String?): Skin = skins[modeId] ?: surprise

object Shapes {
    val poster = RoundedCornerShape(28.dp)
    val panel = RoundedCornerShape(20.dp)
    val control = RoundedCornerShape(16.dp)
}

@Immutable
class Type(serif: FontFamily, mono: FontFamily) {
    val poster = TextStyle(fontFamily = serif, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1).sp)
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
    val serif = FontFamily(Font(Res.font.merriweather_regular, FontWeight.Normal), Font(Res.font.merriweather_bold, FontWeight.Bold), Font(Res.font.merriweather_black, FontWeight.Black))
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
