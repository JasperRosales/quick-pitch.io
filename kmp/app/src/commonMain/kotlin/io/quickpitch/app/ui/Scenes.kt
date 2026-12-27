package io.quickpitch.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.quickpitch.app.ui.Emblem
import io.quickpitch.app.ui.EmptyArt
import io.quickpitch.app.ui.Inks
import io.quickpitch.app.ui.Look
import io.quickpitch.app.ui.Mood
import io.quickpitch.app.ui.Outfit
import io.quickpitch.app.ui.Scene
import io.quickpitch.app.ui.Shapes
import io.quickpitch.app.ui.Skin
import io.quickpitch.app.ui.Spout
import io.quickpitch.app.ui.Text
import io.quickpitch.app.ui.outfitOf
import io.quickpitch.app.ui.rememberPuppet
import io.quickpitch.app.ui.skinOf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * One poster per kind of pitch. Scenes are drawn in a square 100 units wide with the floor at the bottom,
 * and may run off its edges to fill the poster.
 */

/** What Spout is up to on each mode's poster. */
fun moodOf(modeId: String?): Mood = when (modeId) {
    "business", "sales" -> Mood.Present
    "debate" -> Mood.Spar
    "story" -> Mood.Tell
    null -> Mood.Excited
    else -> Mood.Idle
}

private val sketch = Path()

private fun DrawScope.shape(color: Color, vararg points: Float) {
    sketch.reset()
    sketch.moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) sketch.lineTo(points[i], points[i + 1])
    sketch.close()
    drawPath(sketch, color)
}

/** Scales to the smaller side, so nothing important is ever cut off. */
private inline fun DrawScope.scene(draw: DrawScope.() -> Unit) {
    val unit = min(size.width, size.height) / 100f
    withTransform({
        translate(size.width / 2, size.height)
        scale(unit, unit, Offset.Zero)
        translate(-50f, -100f)
    }) { draw() }
}

private inline fun DrawScope.actor(x: Float, feet: Float, height: Float, draw: DrawScope.() -> Unit) = withTransform({
    translate(x, feet)
    scale(height / 104f, height / 104f, Offset.Zero)
}) { draw() }

/** The scenery. [up] runs from 0 to 1 as the poster comes to the front, and puts the set together. */
private fun DrawScope.scenery(modeId: String?, skin: Skin, up: Float) {
    when (modeId) {
        "business" -> {
            val heights = floatArrayOf(20f, 31f, 45f, 62f, 84f)
            for (i in heights.indices) {
                val grown = heights[i] * ((up * 1.6f - i * .15f).coerceIn(0f, 1f))
                val x = 4f + i * 20f
                drawRoundRect(if (i == 4) Inks.juice else skin.tone, Offset(x, 100f - grown), Size(15f, grown + 6f), CornerRadius(2.5f))
            }
            drawLine(skin.on, Offset(-80f, 99.3f), Offset(180f, 99.3f), 1.4f)
        }
        "debate" -> {
            val gap = (1 - up) * 40f
            drawCircle(skin.tone, 52f, Offset(-6f - gap, 58f))
            drawCircle(Color(0xFF3F60F0), 52f, Offset(106f + gap, 58f))
            withTransform({ translate(0f, (1 - up) * -40f) }) {
                shape(Inks.sun, 55f, 6f, 43f, 24f, 50f, 24f, 45f, 40f, 59f, 20f, 51.5f, 20f)
            }
            drawRect(Color(0xFF16298A), Offset(-80f, 93f), Size(260f, 20f))
        }
        "elevator" -> {
            drawRoundRect(skin.tone, Offset(20f, 0f), Size(60f, 140f), CornerRadius(8f))
            for (i in 0..2) {
                val y = 6f + i * 40f
                drawLine(skin.on.copy(alpha = .35f), Offset(-80f, y), Offset(20f, y), 1.2f)
                drawLine(skin.on.copy(alpha = .35f), Offset(80f, y), Offset(180f, y), 1.2f)
            }
            val lift = (1 - up) * 55f
            drawLine(skin.on, Offset(44f, 5f), Offset(44f, 14f + lift), 1.2f)
            drawLine(skin.on, Offset(56f, 5f), Offset(56f, 14f + lift), 1.2f)
            for (x in intArrayOf(44, 56)) drawCircle(skin.on, 2.8f, Offset(x.toFloat(), 5f))
            drawRoundRect(skin.on, Offset(24f, 10f + lift), Size(52f, 82f), CornerRadius(3f))
            drawRoundRect(Inks.cream, Offset(27f, 20f + lift), Size(46f, 69f), CornerRadius(1.5f))
            shape(Inks.juice, 50f, 11.8f + lift, 54.5f, 17.6f + lift, 45.5f, 17.6f + lift)
            // The car's floor
            drawRect(Color(0xFFE6D9CB), Offset(27f, 81f + lift), Size(46f, 8f))
        }
        "sales" -> {
            rotate(up * 24f, Offset(50f, 52f)) {
                sketch.reset()
                for (i in 0 until 32) {
                    val radius = if (i % 2 == 0) 51f else 41f
                    val angle = i * PI.toFloat() / 16
                    val x = 50f + cos(angle) * radius
                    val y = 52f + sin(angle) * radius
                    if (i == 0) sketch.moveTo(x, y) else sketch.lineTo(x, y)
                }
                sketch.close()
                drawPath(sketch, Inks.sun)
            }
            drawRect(skin.tone, Offset(-80f, 92f), Size(260f, 20f))
        }
        "academic" -> {
            drawCircle(skin.tone, 46f * (.6f + .4f * up), Offset(50f, 46f))
            val slide = (1 - up) * 50f
            book(12f - slide, 91f, 78f, 9f, Inks.juice)
            book(18f + slide, 82f, 66f, 9f, Inks.sun)
            book(15f - slide, 74f, 60f, 8f, Inks.rose)
        }
        "interview" -> {
            val drop = (1 - up) * -40f
            sketch.reset()
            sketch.moveTo(42f, 16f + drop); sketch.lineTo(58f, 16f + drop); sketch.lineTo(104f, 96f); sketch.lineTo(-4f, 96f); sketch.close()
            drawPath(sketch, Inks.cream, alpha = .45f * up)
            drawRect(skin.tone, Offset(-80f, 92f), Size(260f, 20f))
            drawOval(Inks.cream, Offset(-6f, 88f), Size(112f, 11f), alpha = .55f * up)
            drawLine(skin.tone, Offset(50f, -200f), Offset(50f, 6f + drop), 1.4f)
            shape(skin.on, 44f, 6f + drop, 56f, 6f + drop, 64f, 17f + drop, 36f, 17f + drop)
            drawCircle(Inks.sun, 3.4f, Offset(50f, 18f + drop))
            // An empty chair, waiting for the next question
            val seat = 66f + (1 - up) * 40f
            drawRoundRect(Inks.ink, Offset(seat + 21f, 44f), Size(4.4f, 34f), CornerRadius(2f))
            drawRoundRect(Inks.juice, Offset(seat, 71f), Size(25f, 6f), CornerRadius(2.5f))
            drawLine(Inks.ink, Offset(seat + 3f, 77f), Offset(seat + 1f, 93.5f), 2.6f, StrokeCap.Round)
            drawLine(Inks.ink, Offset(seat + 22f, 77f), Offset(seat + 24f, 93.5f), 2.6f, StrokeCap.Round)
        }
        "story" -> {
            drawCircle(Color(0xFFFFE08A), 12f, Offset(78f, 18f + (1 - up) * 46f))
            drawCircle(skin.ground, 10.5f, Offset(73f, 15.5f + (1 - up) * 46f))
            for (i in 0 until 14) {
                val x = -30f + (i * 47 % 160)
                drawCircle(Inks.cream, if (i % 3 == 0) .9f else .55f, Offset(x, -24f + (i * 29 % 62)), alpha = up)
            }
            drawCircle(skin.tone, 90f, Offset(96f, 146f + (1 - up) * 14f))
            drawCircle(Color(0xFF16104A), 120f, Offset(8f, 208f))
        }
        else -> {
            for (i in 0 until 12) rotate(i * 30f + up * 15f, Offset(50f, 56f)) { shape(skin.tone, 50f, 56f, 32f, -160f, 68f, -160f) }
            drawOval(skin.tone, Offset(-10f, 86f), Size(120f, 22f))
        }
    }
}

private fun DrawScope.book(x: Float, y: Float, width: Float, height: Float, color: Color) {
    drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(1.8f))
    drawRect(Inks.cream, Offset(x + width - 13f, y + 1.8f), Size(13f, height - 3.6f))
    drawRect(Inks.ink, Offset(x + 7f, y), Size(2f, height), alpha = .5f)
}

/** Spout, and whatever stands in front of it. */
private fun DrawScope.cast(modeId: String?, skin: Skin, puppet: Puppet, up: Float, fill: Float) {
    val t = puppet.time
    val outfit = outfitOf(modeId)
    when (modeId) {
        "business" -> actor(35f, 98f, 62f) { spout(puppet, fill, skin.on, outfit) }
        "debate" -> {
            val gap = (1 - up) * 22f
            actor(29f - gap, 91f, 41f) { spout(puppet, fill, skin.on, outfit) }
            actor(71f + gap, 91f, 41f) { spout(puppet, fill, skin.on, outfit, mirrored = true, juice = Inks.rose, foam = Color(0xFFFFB4CB)) }
            lectern(27f - gap)
            lectern(73f + gap)
        }
        "elevator" -> actor(50f, 86.5f + (1 - up) * 55f, 50f) { spout(puppet, fill, Inks.ink, outfit) }
        "sales" -> actor(44f, 95f, 68f) { spout(puppet, fill, skin.on, outfit) }
        "academic" -> actor(46f, 74.5f, 58f) { spout(puppet, fill, skin.on, outfit) }
        "interview" -> actor(33f, 94f, 62f) { spout(puppet, fill, skin.on, outfit) }
        "story" -> {
            actor(36f, 92f, 58f) { spout(puppet, fill, skin.on, outfit) }
            campfire(t)
        }
        else -> {
            actor(50f, 96f, 62f) { spout(puppet, fill, skin.on, outfit) }
            // Three dice, juggled in an arc overhead
            for (i in 0..2) {
                val turn = (t * .55f + i / 3f) % 1f
                val angle = PI.toFloat() * (1 - turn)
                die(Offset(50f + cos(angle) * 40f, 62f - sin(angle) * 54f), 8f, t * 160f + i * 40f, i * 2 + 1)
            }
        }
    }
}

private fun DrawScope.lectern(x: Float) {
    shape(Inks.ink, x - 12f, 77f, x + 12f, 77f, x + 9.5f, 82f, x - 9.5f, 82f)
    shape(Color(0xFF8A4B20), x - 8.5f, 82f, x + 8.5f, 82f, x + 7f, 97f, x - 7f, 97f)
    drawRect(Inks.ink, Offset(x - 9.5f, 96f), Size(19f, 3f))
}

private fun DrawScope.campfire(t: Float) {
    val x = 78f
    drawCircle(Inks.juice, 19f + sin(t * 7f) * 1.2f, Offset(x, 82f), alpha = .22f)
    fun flame(color: Color, width: Float, height: Float, phase: Float) {
        val sway = sin(t * 6f + phase) * 1.8f
        val tall = height + sin(t * 9f + phase) * 2f
        sketch.reset()
        sketch.moveTo(x - width, 88f)
        sketch.cubicTo(x - width * 1.3f, 88f - tall * .5f, x - width * .1f + sway, 88f - tall * .55f, x + sway, 88f - tall)
        sketch.cubicTo(x + width * .3f + sway, 88f - tall * .5f, x + width * 1.4f, 88f - tall * .45f, x + width, 88f)
        sketch.close()
        drawPath(sketch, color)
    }
    flame(Inks.juice, 8f, 26f, 0f)
    flame(Inks.sun, 4.6f, 15f, 1.4f)
    drawLine(Color(0xFF8A4B20), Offset(x - 11f, 91.5f), Offset(x + 11f, 87f), 3.6f, StrokeCap.Round)
    drawLine(Color(0xFF6B3613), Offset(x - 11f, 87f), Offset(x + 11f, 91.5f), 3.6f, StrokeCap.Round)
}

private fun DrawScope.die(centre: Offset, half: Float, turn: Float, dots: Int) = rotate(turn, centre) {
    drawRoundRect(Inks.ink, Offset(centre.x - half - .9f, centre.y - half - .9f), Size(half * 2 + 1.8f, half * 2 + 1.8f), CornerRadius(3.4f))
    drawRoundRect(Inks.cream, Offset(centre.x - half, centre.y - half), Size(half * 2, half * 2), CornerRadius(2.6f))
    val far = half * .5f
    fun dot(x: Float, y: Float) = drawCircle(Inks.ink, half * .17f, Offset(centre.x + x, centre.y + y))
    if (dots % 2 == 1) dot(0f, 0f)
    if (dots > 1) { dot(-far, -far); dot(far, far) }
    if (dots > 3) { dot(far, -far); dot(-far, far) }
}

/** A mode's poster art, filling whatever space it's given. [up] is read only while drawing. */
@Composable
fun Scene(modeId: String?, puppet: Puppet, modifier: Modifier = Modifier, fill: () -> Float = { .7f }, up: () -> Float = { 1f }) {
    val skin = skinOf(modeId)
    Box(modifier.clearAndSetSemantics {}) {
        // Two layers, so the still scenery isn't redrawn every time Spout breathes.
        Canvas(Modifier.matchParentSize().graphicsLayer {}) { scene { scenery(modeId, skin, up()) } }
        Canvas(Modifier.matchParentSize().graphicsLayer {}) { scene { cast(modeId, skin, puppet, up(), fill()) } }
    }
}

/** The big card for one mode. */
@Composable
fun Poster(
    modeId: String?,
    name: String,
    tagline: String,
    alive: Boolean,
    modifier: Modifier = Modifier,
    title: TextStyle = Look.type.poster,
    up: () -> Float = { 1f },
    onTap: () -> Unit = {},
) {
    val skin = skinOf(modeId)
    val puppet = rememberPuppet(moodOf(modeId), alive)
    val tapped by rememberUpdatedState(onTap)
    Column(modifier.clip(Shapes.poster).background(skin.ground).pointerInput(puppet) { detectTapGestures { puppet.poke(); tapped() } }) {
        // Above the scenery, which is free to run up behind it.
        Column(Modifier.zIndex(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 10.dp)) {
            OneLine(name, style = title, color = skin.on)
            Text(tagline, Modifier.padding(top = 6.dp), color = skin.on)
        }
        Scene(modeId, puppet, Modifier.weight(1f).fillMaxWidth(), up = up)
    }
}

/** A mode at thumbnail size, where Spout would be too small to read. Drawn once and kept, since it never changes. */
@Composable
fun Emblem(modeId: String?, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val skin = skinOf(modeId)
    Spacer(
        modifier.size(size).clearAndSetSemantics {}.drawWithCache {
            val picture = ImageBitmap(this.size.width.roundToInt().coerceAtLeast(1), this.size.height.roundToInt().coerceAtLeast(1))
            val outline = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, this@drawWithCache.size), CornerRadius(this@drawWithCache.size.width * .28f))) }
            CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(picture), this.size) {
                clipPath(outline) {
                    drawRect(skin.ground)
                    scene { emblem(modeId, skin) }
                }
            }
            onDrawBehind { drawImage(picture) }
        },
    )
}

private fun DrawScope.emblem(modeId: String?, skin: Skin) {
    when (modeId) {
        "business" -> for (i in 0..2) {
            val tall = 26f + i * 17f
            drawRoundRect(if (i == 2) Inks.juice else skin.on, Offset(22f + i * 20f, 80f - tall), Size(15f, tall), CornerRadius(3f))
        }
        "debate" -> {
            drawArc(Inks.sun, -90f, 180f, true, Offset(-3f, 25f), Size(50f, 50f))
            drawArc(Inks.rose, 90f, 180f, true, Offset(53f, 25f), Size(50f, 50f))
        }
        "elevator" -> {
            drawRoundRect(skin.on, Offset(28f, 18f), Size(44f, 64f), CornerRadius(6f))
            shape(Inks.sun, 50f, 28f, 62f, 45f, 38f, 45f)
            shape(Inks.cream, 50f, 72f, 62f, 55f, 38f, 55f)
        }
        "sales" -> rotate(-18f, Offset(50f, 50f)) {
            shape(skin.on, 24f, 42f, 70f, 20f, 70f, 78f, 24f, 56f)
            drawRoundRect(Inks.juice, Offset(68f, 16f), Size(10f, 66f), CornerRadius(5f))
            drawRoundRect(skin.on, Offset(31f, 54f), Size(11f, 24f), CornerRadius(3f))
        }
        "academic" -> {
            shape(skin.on, 32f, 48f, 68f, 48f, 68f, 68f, 32f, 68f)
            shape(skin.on, 50f, 24f, 88f, 43f, 50f, 62f, 12f, 43f)
            drawLine(Inks.sun, Offset(50f, 43f), Offset(79f, 50f), 3.6f, StrokeCap.Round)
            drawLine(Inks.sun, Offset(79f, 50f), Offset(79f, 72f), 3.6f, StrokeCap.Round)
        }
        "interview" -> {
            drawRoundRect(skin.on, Offset(18f, 22f), Size(46f, 34f), CornerRadius(9f))
            shape(skin.on, 26f, 52f, 26f, 68f, 42f, 54f)
            drawRoundRect(Inks.juice, Offset(42f, 44f), Size(40f, 30f), CornerRadius(8f))
            shape(Inks.juice, 74f, 70f, 74f, 84f, 60f, 72f)
        }
        "story" -> {
            drawCircle(Color(0xFFFFE08A), 27f, Offset(48f, 50f))
            drawCircle(skin.ground, 23f, Offset(61f, 41f))
            drawCircle(Inks.cream, 3.4f, Offset(72f, 30f))
            drawCircle(Inks.cream, 2.4f, Offset(80f, 50f))
        }
        else -> die(Offset(50f, 50f), 24f, 12f, 5)
    }
}

/** Sheets of paper, for a script or a deck before anything has been added. */
@Composable
fun EmptyArt(mood: Mood, modifier: Modifier = Modifier, papers: Boolean = false) {
    val puppet = rememberPuppet(mood)
    val colors = Look.colors
    Canvas(modifier.graphicsLayer {}.clearAndSetSemantics {}) {
        scene {
            drawCircle(colors.wash, 48f, Offset(50f, 50f))
            if (papers) {
                sheet(Offset(20f, 40f + sin(puppet.time * 1.3f) * 1.5f), -14f, Inks.sun)
                sheet(Offset(82f, 34f + sin(puppet.time * 1.1f + 2f) * 1.5f), 12f, Inks.rose)
            }
            actor(50f, 92f, 66f) { spout(puppet, .7f, if (colors.dark) Inks.cream else Inks.ink, Outfit.None) }
        }
    }
}

private fun DrawScope.sheet(centre: Offset, turn: Float, color: Color) = rotate(turn, centre) {
    drawRoundRect(color, Offset(centre.x - 11f, centre.y - 14f), Size(22f, 28f), CornerRadius(2.5f))
    for (i in 0..3) drawLine(Inks.ink, Offset(centre.x - 7f, centre.y - 7.5f + i * 5f), Offset(centre.x + if (i % 2 == 0) 7f else 3f, centre.y - 7.5f + i * 5f), 1.5f, StrokeCap.Round)
}
