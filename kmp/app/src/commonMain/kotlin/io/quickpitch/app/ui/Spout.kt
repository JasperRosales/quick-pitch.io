package io.quickpitch.app.ui

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/*
 * Spout is a pitcher, because this app is for pitchers. The juice is the point: it drains with the clock
 * on stage and fills to the score afterwards.
 *
 * Drawn entirely in code, in a space 104 wide and 118 tall with the feet at the bottom.
 */

enum class Mood { Idle, Present, Spar, Excited, Think, Ready, Listen, Sleep, Worry, Empty, Cheer, Proud, Encourage, Tell }

enum class Outfit { None, Tie, BellCap, Megaphone, Graduate, Briefcase, Nightcap, TopHat }

fun outfitOf(modeId: String?): Outfit = when (modeId) {
    "business" -> Outfit.Tie
    "elevator" -> Outfit.BellCap
    "sales" -> Outfit.Megaphone
    "academic" -> Outfit.Graduate
    "interview" -> Outfit.Briefcase
    "story" -> Outfit.Nightcap
    null -> Outfit.TopHat
    else -> Outfit.None
}

private const val HOP = 0
private const val LEAN = 1
private const val SQUASH = 2
private const val SHAKE = 3
private const val LEFT_X = 4
private const val LEFT_Y = 5
private const val RIGHT_X = 6
private const val RIGHT_Y = 7
private const val GAZE_X = 8
private const val GAZE_Y = 9
private const val SMILE = 10
private const val OPEN = 11
private const val BROW = 12
private const val LIDS = 13

/** Where every joint should be at [t] seconds. The puppet eases towards this, so moods blend into each other. */
private fun FloatArray.aim(mood: Mood, t: Float, voice: Float) {
    fill(0f)
    this[SQUASH] = sin(t * 2.4f) * .014f
    this[LEAN] = sin(t * 1.2f) * 1.3f
    this[LEFT_X] = 16f; this[LEFT_Y] = 90f
    this[RIGHT_X] = 90f; this[RIGHT_Y] = 90f
    this[SMILE] = .8f
    this[LIDS] = if (t % 3.7f in 2f..2.13f) 0f else 1f
    val glance = floor(t / 2.3f)
    this[GAZE_X] = sin(glance * 12.9f) * .7f
    this[GAZE_Y] = sin(glance * 7.3f) * .35f
    when (mood) {
        Mood.Idle -> if (t % 8f in .8f..2.6f) {
            this[RIGHT_X] = 99f; this[RIGHT_Y] = 48f + sin(t * 12f) * 5f
            this[GAZE_X] = 0f; this[SMILE] = 1f
        }
        Mood.Present -> {
            this[RIGHT_X] = 101f; this[RIGHT_Y] = 42f + sin(t * 2.2f) * 2.5f
            this[LEFT_X] = 10f; this[LEFT_Y] = 84f
            if (glance.toInt() % 2 == 0) { this[GAZE_X] = .9f; this[GAZE_Y] = -.7f }
        }
        Mood.Spar -> {
            val turn = floor(t / 1.5f).toInt() % 2 == 0
            this[RIGHT_X] = 102f; this[RIGHT_Y] = 58f + if (turn) sin(t * 9f) * 5f else 0f
            this[LEAN] = if (turn) 5f else -2f
            this[OPEN] = if (turn) (sin(t * 13f) + 1f) * .4f else 0f
            this[BROW] = 1f; this[GAZE_X] = .9f; this[GAZE_Y] = 0f; this[SMILE] = .3f
        }
        Mood.Excited -> {
            this[HOP] = abs(sin(t * 7f)) * 7f
            this[LEFT_X] = 4f; this[LEFT_Y] = 44f + sin(t * 9f) * 9f
            this[RIGHT_X] = 102f; this[RIGHT_Y] = 44f - sin(t * 9f) * 9f
            this[OPEN] = .7f; this[SMILE] = 1f; this[GAZE_X] = sin(t * 4.5f) * .8f; this[GAZE_Y] = -.8f
        }
        Mood.Think -> {
            this[RIGHT_X] = 67f; this[RIGHT_Y] = 84f + sin(t * 5f) * .9f
            this[LEAN] = -4f + sin(t * 1.1f) * 1.5f
            this[GAZE_X] = if (glance.toInt() % 2 == 0) .7f else -.5f; this[GAZE_Y] = -1f
            this[SMILE] = .15f
        }
        Mood.Ready -> {
            this[LEFT_X] = 15f; this[LEFT_Y] = 78f; this[RIGHT_X] = 91f; this[RIGHT_Y] = 78f
            this[GAZE_X] = 0f; this[GAZE_Y] = 0f; this[SMILE] = 1f; this[LIDS] = 1f
        }
        Mood.Listen -> {
            this[HOP] = voice * 4f
            this[SQUASH] = sin(t * 2.4f) * .014f - voice * .05f
            this[LEAN] = sin(t * 2.1f) * (1.5f + voice * 4f)
            this[OPEN] = voice * .35f; this[GAZE_X] *= .4f; this[SMILE] = .9f
        }
        Mood.Sleep -> {
            this[LIDS] = 0f; this[LEAN] = 7f; this[SQUASH] = sin(t * 1.5f) * .035f; this[SMILE] = .3f
        }
        Mood.Worry -> {
            this[SHAKE] = sin(t * 36f) * .8f; this[BROW] = -1f; this[OPEN] = .45f; this[SMILE] = -.2f
            this[LEFT_X] = 13f; this[LEFT_Y] = 58f; this[RIGHT_X] = 93f; this[RIGHT_Y] = 58f
            this[GAZE_X] = 0f; this[LIDS] = 1f
        }
        Mood.Empty -> {
            this[LEAN] = sin(t * 3f) * 6f; this[BROW] = -1f; this[SMILE] = -.7f; this[LIDS] = minOf(this[LIDS], .6f)
        }
        Mood.Cheer -> {
            val beat = abs(sin(t * 5.2f))
            this[HOP] = beat * 14f; this[SQUASH] = (.25f - beat).coerceAtLeast(0f) * .4f
            this[LEFT_X] = 3f; this[LEFT_Y] = 32f + sin(t * 10f) * 5f
            this[RIGHT_X] = 103f; this[RIGHT_Y] = 32f - sin(t * 10f) * 5f
            this[OPEN] = .9f; this[SMILE] = 1f; this[GAZE_X] = 0f; this[GAZE_Y] = -.3f
        }
        Mood.Proud -> {
            this[LEFT_X] = 12f; this[LEFT_Y] = 80f; this[RIGHT_X] = 100f; this[RIGHT_Y] = 52f + sin(t * 3f) * 2f
            this[SMILE] = 1f; this[LEAN] = 2f + sin(t * 2.4f) * 2.5f; this[GAZE_X] = 0f
        }
        Mood.Encourage -> {
            this[RIGHT_X] = 97f; this[RIGHT_Y] = 62f - abs(sin(t * 4f)) * 9f
            this[LEAN] = -3f + sin(t * 2f) * 2f; this[SMILE] = .9f; this[GAZE_X] = -.3f
        }
        Mood.Tell -> {
            this[LEFT_X] = 5f; this[LEFT_Y] = 62f + sin(t * 2f) * 11f
            this[RIGHT_X] = 101f; this[RIGHT_Y] = 58f - sin(t * 2.4f) * 11f
            this[OPEN] = (sin(t * 7f) + 1f) * .25f; this[SMILE] = 1f
        }
    }
}

/** The moving parts. Only [time] is snapshot state, and only drawing code reads it, so motion never recomposes anything. */
@Stable
class Puppet internal constructor(internal var mood: Mood) {
    var time by mutableFloatStateOf(0f)
        private set
    private val pose = FloatArray(14)
    private val goal = FloatArray(14)
    private var bounce = 0f
    private var speed = 0f

    init { pose.aim(mood, START, 0f) }

    internal operator fun get(joint: Int) = pose[joint] + when (joint) {
        HOP -> bounce.coerceAtLeast(0f) * 90f
        SQUASH -> -bounce * .9f
        else -> 0f
    }

    /** A little jump, for taps and for each beat of the countdown. */
    fun poke() { speed += 1.9f }

    internal fun change(next: Mood) {
        mood = next
        // Before the first frame there is nothing to ease from.
        if (time == 0f) pose.aim(next, START, 0f)
    }

    internal fun step(seconds: Float, voice: Float) {
        val dt = seconds.coerceAtMost(.05f)
        time += dt
        goal.aim(mood, time + START, voice)
        val ease = 1 - exp(-dt * 13f)
        val blink = 1 - exp(-dt * 45f)
        for (i in pose.indices) pose[i] += (goal[i] - pose[i]) * if (i == LIDS || i == SHAKE) blink else ease
        speed += (-190f * bounce - 13f * speed) * dt
        bounce += speed * dt
    }

    private companion object { const val START = 1.2f }
}

/** [alive] is off for anything out of view, which then costs nothing. */
@Composable
fun rememberPuppet(mood: Mood, alive: Boolean = true, voice: () -> Float = { 0f }): Puppet {
    val puppet = remember { Puppet(mood) }
    if (puppet.mood != mood) puppet.change(mood)
    val level by rememberUpdatedState(voice)
    if (alive) LaunchedEffect(puppet) {
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { now ->
            puppet.step((now - last) / 1e9f, level())
            last = now
        }
    }
    return puppet
}

/** Spout alone. [fill] is how much juice is left, 0..1. Tapping makes it jump. */
@Composable
fun Spout(
    mood: Mood,
    modifier: Modifier = Modifier,
    outfit: Outfit = Outfit.None,
    limb: Color = Look.colors.ink,
    fill: () -> Float = { .7f },
    voice: () -> Float = { 0f },
    puppet: Puppet = rememberPuppet(mood, voice = voice),
) {
    // Its own layer, so its neighbours aren't redrawn along with it.
    Canvas(modifier.graphicsLayer {}.pointerInput(puppet) { detectTapGestures(onPress = { puppet.poke() }) }.clearAndSetSemantics {}) {
        val unit = min(size.width / 112f, size.height / 134f)
        withTransform({
            translate(size.width / 2, size.height)
            scale(unit, unit, Offset.Zero)
        }) { spout(puppet, fill(), limb, outfit) }
    }
}

private val jug = Path().apply {
    moveTo(31f, 19f)
    cubicTo(31f, 31f, 34f, 37f, 27f, 47f)
    cubicTo(14f, 64f, 15f, 92f, 29f, 99f)
    quadraticTo(33f, 101f, 39f, 101f)
    lineTo(65f, 101f)
    quadraticTo(71f, 101f, 75f, 99f)
    cubicTo(89f, 92f, 90f, 64f, 77f, 47f)
    cubicTo(71f, 38f, 71f, 32f, 76f, 27f)
    lineTo(86f, 16f)
    quadraticTo(79f, 12f, 69f, 13f)
    lineTo(37f, 13f)
    quadraticTo(31f, 13f, 31f, 19f)
    close()
}
private val handle = Path().apply {
    moveTo(30f, 33f)
    cubicTo(6f, 27f, -1f, 62f, 20f, 72f)
}

// The inside of the glass, as the width at each height. Following it is far cheaper than masking the juice
// with the jug's outline on every frame. The outline hides the joins.
private const val TOP = 27f
private const val BOTTOM = 101f
private const val STEP = 2f
private val left = side(31f, 19f, 31f, 31f, 34f, 37f, 27f, 47f, 14f, 64f, 15f, 92f, 29f, 99f, 33f, 100.5f, 36f, 101f, 39f, 101.5f)
private val right = side(76f, 26.9f, 71f, 32f, 71f, 38f, 77f, 47f, 90f, 64f, 89f, 92f, 75f, 99f, 71f, 100.5f, 68f, 101f, 65f, 101.5f)

/** Walks a run of cubic curves downwards and notes x at every [STEP] of height. */
private fun side(vararg p: Float): FloatArray {
    val out = FloatArray(((BOTTOM - TOP) / STEP).toInt() + 1)
    var next = 0
    for (c in 0 until p.size - 2 step 6) for (n in 0..60) {
        val t = n / 60f
        val u = 1 - t
        fun along(k: Int) = u * u * u * p[c + k] + 3 * u * u * t * p[c + k + 2] + 3 * u * t * t * p[c + k + 4] + t * t * t * p[c + k + 6]
        while (next < out.size && along(1) >= TOP + next * STEP) out[next++] = along(0)
    }
    return out
}

private fun FloatArray.at(y: Float): Float {
    val place = ((y - TOP) / STEP).coerceIn(0f, size - 1.001f)
    val i = place.toInt()
    return this[i] + (this[i + 1] - this[i]) * (place - i)
}

private val wave = Path()
private val shape = Path()

private const val CENTRE = 53f
private const val FEET = 116f

/** Draws Spout standing at the current origin. [limb] has to show against what's behind. [mirrored] turns it to face left. */
fun DrawScope.spout(puppet: Puppet, fill: Float, limb: Color, outfit: Outfit, mirrored: Boolean = false, juice: Color = Inks.juice, foam: Color = Inks.foam) {
    val t = puppet.time
    val hop = puppet[HOP]
    val squash = puppet[SQUASH]
    withTransform({
        if (mirrored) scale(-1f, 1f, Offset.Zero)
        translate(-CENTRE, -FEET)
    }) {
        val shadow = 58f - hop * 1.2f
        drawOval(Color.Black.copy(alpha = .16f), Offset(CENTRE - shadow / 2, 111f), Size(shadow, 7f))
        withTransform({
            translate(puppet[SHAKE], -hop)
            rotate(puppet[LEAN], Offset(CENTRE, 108f))
            scale(1 + squash, 1 - squash, Offset(CENTRE, 113f))
        }) {
            legs(limb, hop)
            drawPath(handle, Inks.ink, style = Stroke(11.8f, cap = StrokeCap.Round))
            drawPath(handle, Inks.cream, style = Stroke(5f, cap = StrokeCap.Round))
            drawPath(jug, Inks.cream)
            juice(t, fill.coerceIn(0f, 1f), puppet[LEAN], puppet.mood, hop, juice, foam)
            drawPath(jug, Inks.ink, style = Stroke(3.4f, join = StrokeJoin.Round))
            // The shine that makes it glass.
            drawLine(Color.White.copy(alpha = .75f), Offset(25f, 66f), Offset(24.5f, 80f), 3f, StrokeCap.Round)
            drawCircle(Color.White.copy(alpha = .75f), 1.6f, Offset(26.5f, 58.5f))
            face(puppet)
            clothes(outfit)
            arm(Offset(22f, 77f), Offset(puppet[LEFT_X], puppet[LEFT_Y]), -1f, limb)
            if (outfit == Outfit.Briefcase) briefcase(Offset(puppet[LEFT_X], puppet[LEFT_Y]))
            val hand = Offset(puppet[RIGHT_X], puppet[RIGHT_Y])
            if (outfit == Outfit.Megaphone) megaphone(hand, t)
            arm(Offset(83f, 77f), hand, 1f, limb)
        }
        when (puppet.mood) {
            Mood.Cheer -> splash(t, juice)
            Mood.Sleep -> snore(t, limb)
            Mood.Worry -> drawCircle(Color(0xFF6CBADB), 3f, Offset(90f, 38f + (t * 1.4f % 1f) * 12f), alpha = 1f - (t * 1.4f % 1f))
            else -> Unit
        }
    }
}

private fun DrawScope.legs(limb: Color, hop: Float) {
    val dangle = min(hop * .25f, 3f)
    for (side in intArrayOf(-1, 1)) {
        val x = CENTRE + side * 11f
        drawLine(limb, Offset(x, 100f), Offset(x + side * (1f + dangle), 111f), 4.2f, StrokeCap.Round)
        drawRoundRect(limb, Offset(x + side * (3f + dangle) - 6.5f, 109f), Size(13f, 6.6f), CornerRadius(3.3f))
    }
}

private fun DrawScope.juice(t: Float, fill: Float, lean: Float, mood: Mood, hop: Float, juice: Color, foam: Color) {
    if (fill <= .005f) return
    val top = 100f - fill * 72f
    val swell = if (mood == Mood.Sleep) .7f else 1.3f + min(hop * .25f, 2.6f)
    fun surface(offset: Float, phase: Float): Path {
        // Juice stays level when the jug tips.
        fun height(x: Float) = (top + offset + sin(x * .11f + t * 3.2f + phase) * swell - (x - CENTRE) * lean * .017f).coerceIn(TOP, BOTTOM)
        val startY = height(left.at(top))
        val endY = height(right.at(top))
        val from = left.at(startY)
        val to = right.at(endY)
        wave.reset()
        wave.moveTo(from, startY)
        var x = from + 4f
        while (x < to) {
            wave.lineTo(x, height(x))
            x += 4f
        }
        wave.lineTo(to, endY)
        for (k in right.indices) (TOP + k * STEP).let { if (it > endY) wave.lineTo(right[k], it) }
        for (k in left.indices.reversed()) (TOP + k * STEP).let { if (it > startY) wave.lineTo(left[k], it) }
        wave.close()
        return wave
    }
    drawPath(surface(0f, 0f), foam)
    drawPath(surface(3.2f, 1.7f), juice)
    for (i in 0..2) {
        val rise = (t * (.22f + i * .07f) + i * .37f) % 1f
        val y = 97f - rise * (90f - top)
        if (y > top + 6f) drawCircle(foam, 1.4f + i * .5f, Offset(33f + i * 19f + sin(t * 2f + i) * 1.5f, y))
    }
}

private fun DrawScope.face(puppet: Puppet) {
    val dx = puppet[GAZE_X] * 2.6f
    val dy = puppet[GAZE_Y] * 2.4f
    val lids = puppet[LIDS].coerceIn(0f, 1f)
    val brow = puppet[BROW]
    for (side in intArrayOf(-1, 1)) {
        val eye = Offset(CENTRE + side * 10f + dx, 61f + dy)
        if (lids < .18f) {
            shape.reset()
            shape.moveTo(eye.x - 4f, eye.y)
            shape.quadraticTo(eye.x, eye.y + 3.4f, eye.x + 4f, eye.y)
            drawPath(shape, Inks.ink, style = Stroke(2.3f, cap = StrokeCap.Round))
        } else {
            val tall = 10.4f * lids
            drawOval(Inks.ink, Offset(eye.x - 3.6f, eye.y - tall / 2), Size(7.2f, tall))
            if (lids > .6f) drawCircle(Color.White, 1.5f, Offset(eye.x + 1.1f, eye.y - 2.4f))
        }
        drawCircle(Inks.rose, 3.7f, Offset(CENTRE + side * 18.5f + dx * .6f, 70f + dy * .5f), alpha = .8f)
        if (abs(brow) > .1f) {
            val tilt = -side * brow * 2.2f
            drawLine(Inks.ink, Offset(eye.x - 4.4f, eye.y - 9f - tilt), Offset(eye.x + 4.4f, eye.y - 9f + tilt), 2.4f, StrokeCap.Round, alpha = min(1f, abs(brow)))
        }
    }
    val mouth = Offset(CENTRE + dx * .8f, 70.5f + dy * .6f)
    val open = puppet[OPEN]
    val smile = puppet[SMILE]
    shape.reset()
    if (open > .12f) {
        val drop = 3f + open * 8f
        shape.moveTo(mouth.x - 5.6f, mouth.y)
        shape.cubicTo(mouth.x - 5f, mouth.y + drop * 1.25f, mouth.x + 5f, mouth.y + drop * 1.25f, mouth.x + 5.6f, mouth.y)
        if (smile < 0f) shape.quadraticTo(mouth.x, mouth.y - 4f, mouth.x - 5.6f, mouth.y) else shape.close()
        drawPath(shape, Inks.ink)
        if (drop > 6f) drawOval(Inks.rose, Offset(mouth.x - 2.6f, mouth.y + drop * .55f), Size(5.2f, drop * .3f))
    } else {
        shape.moveTo(mouth.x - 4.8f, mouth.y)
        shape.quadraticTo(mouth.x, mouth.y + smile * 6f, mouth.x + 4.8f, mouth.y)
        drawPath(shape, Inks.ink, style = Stroke(2.3f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.arm(shoulder: Offset, hand: Offset, side: Float, limb: Color) {
    shape.reset()
    shape.moveTo(shoulder.x, shoulder.y)
    shape.quadraticTo((shoulder.x + hand.x) / 2 + side * 5f, (shoulder.y + hand.y) / 2 + 8f, hand.x, hand.y)
    drawPath(shape, limb, style = Stroke(4.2f, cap = StrokeCap.Round))
    drawCircle(Inks.ink, 6f, hand)
    drawCircle(Inks.cream, 4f, hand)
}

private fun DrawScope.polygon(color: Color, vararg points: Float) {
    shape.reset()
    shape.moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) shape.lineTo(points[i], points[i + 1])
    shape.close()
    drawPath(shape, color)
}

private fun DrawScope.clothes(outfit: Outfit) {
    when (outfit) {
        Outfit.Tie -> {
            polygon(Inks.cobalt, 49f, 81f, 57f, 81f, 55.4f, 86f, 50.6f, 86f)
            polygon(Inks.cobalt, 50.8f, 86.8f, 55.2f, 86.8f, 58f, 95f, 53f, 99.4f, 48f, 95f)
        }
        Outfit.Briefcase -> {
            polygon(Inks.ink, 53f, 84f, 44f, 79.5f, 44f, 88.5f)
            polygon(Inks.ink, 53f, 84f, 62f, 79.5f, 62f, 88.5f)
            drawCircle(Inks.sun, 2f, Offset(53f, 84f))
        }
        Outfit.BellCap -> {
            drawRoundRect(Inks.juice, Offset(37f, -1f), Size(32f, 15f), CornerRadius(4f))
            drawRect(Inks.sun, Offset(37f, 8f), Size(32f, 3f))
            drawRoundRect(Inks.ink, Offset(34f, 12f), Size(38f, 4f), CornerRadius(2f))
        }
        Outfit.Graduate -> {
            polygon(Inks.ink, 37f, 4f, 69f, 4f, 69f, 15f, 37f, 15f)
            polygon(Inks.ink, 53f, -9f, 87f, 2f, 53f, 13f, 19f, 2f)
            drawLine(Inks.sun, Offset(53f, 2f), Offset(79f, 6f), 1.8f, StrokeCap.Round)
            drawLine(Inks.sun, Offset(79f, 6f), Offset(80f, 17f), 1.8f, StrokeCap.Round)
            drawOval(Inks.sun, Offset(77.4f, 16f), Size(5.4f, 7f))
        }
        Outfit.Nightcap -> {
            shape.reset()
            shape.moveTo(33f, 13f)
            shape.cubicTo(36f, -14f, 62f, -20f, 92f, 2f)
            shape.cubicTo(76f, -5f, 70f, 2f, 70f, 13f)
            shape.close()
            drawPath(shape, Color(0xFFC5B4FF))
            drawRoundRect(Inks.cream, Offset(30f, 10f), Size(43f, 7f), CornerRadius(3.5f))
            drawCircle(Inks.cream, 5f, Offset(92f, 4f))
        }
        Outfit.TopHat -> {
            drawRoundRect(Inks.ink, Offset(37f, -14f), Size(32f, 27f), CornerRadius(2f))
            drawRect(Inks.sun, Offset(37f, 3f), Size(32f, 5f))
            drawRoundRect(Inks.ink, Offset(27f, 10f), Size(52f, 5f), CornerRadius(2.5f))
        }
        Outfit.None, Outfit.Megaphone -> Unit
    }
}

private fun DrawScope.briefcase(hand: Offset) {
    drawRoundRect(Inks.ink, Offset(hand.x - 5f, hand.y + 1f), Size(10f, 8f), CornerRadius(2f), style = Stroke(2.4f))
    drawRoundRect(Color(0xFF8A4B20), Offset(hand.x - 13f, hand.y + 6f), Size(26f, 17f), CornerRadius(3f))
    drawRect(Inks.ink, Offset(hand.x - 13f, hand.y + 12.5f), Size(26f, 1.8f))
    drawRoundRect(Inks.sun, Offset(hand.x - 2.5f, hand.y + 10.8f), Size(5f, 5f), CornerRadius(1f))
}

private fun DrawScope.megaphone(hand: Offset, t: Float) {
    rotate(-24f, hand) {
        polygon(Inks.cobalt, hand.x - 8f, hand.y - 7f, hand.x + 17f, hand.y - 17f, hand.x + 17f, hand.y + 9f, hand.x - 8f, hand.y - 1f)
        drawRoundRect(Inks.sun, Offset(hand.x + 15f, hand.y - 19f), Size(5f, 30f), CornerRadius(2.5f))
        for (i in 0..2) {
            val spread = (t * .9f + i / 3f) % 1f
            val radius = 8f + spread * 20f
            drawArc(Inks.ink, -32f, 64f, false, Offset(hand.x + 18f - radius, hand.y - 4f - radius), Size(radius * 2, radius * 2), alpha = 1f - spread, style = Stroke(2.4f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.splash(t: Float, juice: Color) {
    for (i in 0..5) {
        val fly = (t * 1.1f + i * .17f) % 1f
        val x = 55f + (i - 2.5f) * 15f * fly
        drawCircle(juice, 3.2f * (1 - fly * .5f), Offset(x, 6f - sin(fly * PI.toFloat()) * 24f + fly * 14f), alpha = 1f - fly * fly)
    }
}

private fun DrawScope.snore(t: Float, limb: Color) {
    for (i in 0..2) {
        val drift = (t * .28f + i / 3f) % 1f
        val at = Offset(88f + drift * 14f + sin(drift * 6f) * 3f, 26f - drift * 34f)
        val s = 3f + drift * 4f
        shape.reset()
        shape.moveTo(at.x - s, at.y - s)
        shape.lineTo(at.x + s, at.y - s)
        shape.lineTo(at.x - s, at.y + s)
        shape.lineTo(at.x + s, at.y + s)
        drawPath(shape, limb, alpha = sin(drift * PI.toFloat()), style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
