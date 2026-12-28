package io.quickpitch.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

/** A sound that no word explains, such as a long "uhh". Times are seconds of recorded audio, like those of a [Word]. */
@Serializable
data class Sound(val start: Float, val end: Float)

/**
 * Brings a quiet voice up to a normal volume, because phones record speech at arm's length very softly and the
 * recogniser mishears it then. It follows the loudest moment so far, which fades slowly, so the difference between
 * loud and soft words stays as it was.
 */
class Volume(private val sampleRate: Int) {
    private var loudest = FIRST_GUESS

    /** How much the last samples were turned up. */
    var gain = TARGET / FIRST_GUESS
        private set

    /** Changes [samples] in place. */
    fun even(samples: ShortArray, count: Int = samples.size) {
        if (count <= 0) return
        var sum = 0.0
        var peak = 1
        for (i in 0 until count) {
            sum += samples[i].toDouble() * samples[i]
            peak = maxOf(peak, abs(samples[i].toInt()))
        }
        loudest = maxOf(loudest * FADE.pow(count * 10f / sampleRate), (sqrt(sum / count) / FULL).toFloat())
        val before = gain
        gain = minOf(TARGET / loudest, MOST, CEILING * FULL / peak)
        // A sudden step would click.
        val slide = minOf(count, sampleRate / 100)
        for (i in 0 until count) {
            val now = if (i < slide) before + (gain - before) * i / slide else gain
            samples[i] = (samples[i] * now).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    companion object {
        private const val FULL = 32768f
        /** Where the loudest moments end up, on a scale of 0 to 1. */
        const val TARGET = .12f
        const val MOST = 100f
        private const val FIRST_GUESS = .004f
        private const val CEILING = .9f
        private const val FADE = .999f
    }
}

/**
 * Follows the voice itself: its pitch, and the shape of the mouth behind the sound. The recogniser drops most "uhh"s or
 * turns them into words nobody said, but a held sound gives itself away by barely changing. The idea is from Goto, Itou
 * and Hayamizu, "A real-time filled pause detection system for spontaneous speech recognition" (1999).
 *
 * It needs 16 kHz samples, and keeps about 160 KB for a minute.
 */
class VoiceMeter {
    private val window = FloatArray(WINDOW)
    private var filled = 0
    private var odd: Short? = null

    private var frames = 0
    private var loud = FloatArray(1024)
    private var clear = FloatArray(1024)
    private var pitch = FloatArray(1024)
    private var shape = FloatArray(1024 * ORDER)

    private val still = FloatArray(WINDOW)
    private val taper = FloatArray(WINDOW) { (.54 - .46 * cos(2 * PI * it / (WINDOW - 1))).toFloat() }
    private val energy = FloatArray(WINDOW + 1)
    private val match = FloatArray(LAGS)

    fun accept(samples: ShortArray, count: Int = samples.size) {
        // Half the sample rate is plenty for a voice, and a quarter of the work.
        for (i in 0 until count) {
            val first = odd
            if (first == null) { odd = samples[i]; continue }
            odd = null
            window[filled++] = (first + samples[i]) / 65536f
            if (filled == WINDOW) {
                measure()
                window.copyInto(window, 0, HOP, WINDOW)
                filled = WINDOW - HOP
            }
        }
    }

    private fun measure() {
        if (frames == loud.size) {
            loud = loud.copyOf(frames * 2)
            clear = clear.copyOf(frames * 2)
            pitch = pitch.copyOf(frames * 2)
            shape = shape.copyOf(frames * 2 * ORDER)
        }
        var mean = 0f
        for (value in window) mean += value
        mean /= WINDOW
        for (i in 0 until WINDOW) {
            still[i] = window[i] - mean
            energy[i + 1] = energy[i] + still[i] * still[i]
        }
        loud[frames] = 20 * log10(sqrt(energy[WINDOW] / WINDOW) + 1e-6f)
        measurePitch()
        measureShape()
        frames++
    }

    /** How well the sound matches itself a moment later. A voice does so once for every beat of the vocal cords. */
    private fun measurePitch() {
        var best = 0f
        for (k in 0 until LAGS) {
            val lag = SHORTEST_LAG + k
            var sum = 0f
            for (i in 0 until WINDOW - lag) sum += still[i] * still[i + lag]
            match[k] = sum / sqrt(energy[WINDOW - lag] * (energy[WINDOW] - energy[lag]) + 1e-12f)
            best = maxOf(best, match[k])
        }
        // The first good match, not the best one, which can be an octave down.
        var k = match.indexOfFirst { it >= .9f * best }.coerceAtLeast(0)
        for (next in k + 1..minOf(k + 5, LAGS - 1)) if (match[next] > match[k]) k = next
        clear[frames] = best
        pitch[frames] = 12 * log2(RATE.toFloat() / (SHORTEST_LAG + k))
    }

    /** Linear prediction, then cepstra: numbers for the shape of the mouth that ignore pitch and volume. */
    private fun measureShape() {
        val sound = FloatArray(WINDOW)
        for (i in 0 until WINDOW) sound[i] = still[i] * taper[i]
        for (i in WINDOW - 1 downTo 1) sound[i] -= .9f * sound[i - 1]
        val r = DoubleArray(ORDER + 1) { lag -> var sum = 0.0; for (i in 0 until WINDOW - lag) sum += sound[i] * sound[i + lag]; sum }
        r[0] = r[0] * 1.003 + 1e-9
        val a = DoubleArray(ORDER + 1).also { it[0] = 1.0 }
        var error = r[0]
        for (i in 1..ORDER) {
            var sum = 0.0
            for (j in 0 until i) sum += a[j] * r[i - j]
            val k = -sum / error
            val old = a.copyOf()
            for (j in 1..i) a[j] = old[j] + k * old[i - j]
            error *= 1 - k * k
        }
        val at = frames * ORDER
        for (m in 1..ORDER) {
            var sum = -a[m]
            for (j in 1 until m) sum -= j.toDouble() / m * shape[at + j - 1] * a[m - j]
            shape[at + m - 1] = sum.toFloat()
        }
    }

    /** How loud a moment has to be to count, up to [reach] decibels below the speaker's loud ones. */
    private fun threshold(reach: Float): Float {
        val sorted = loud.copyOf(frames).also { it.sort() }
        val room = sorted[frames / 10]
        val voice = sorted[(frames * 95 / 100).coerceAtMost(frames - 1)]
        // Someone who never stops leaves no room to measure, so the quietest tenth is speech too.
        return maxOf(room + 8, voice - reach).coerceAtMost(voice - 10)
    }

    /**
     * The sounds that [words] don't account for. While someone is still speaking, the last second or so isn't judged,
     * because its words may not have arrived yet.
     */
    fun sounds(words: List<Word>, finished: Boolean): List<Sound> {
        if (frames < PER_SEC || words.isEmpty()) return emptyList()
        val found = steady(words, threshold(24f)) + unexplained(words, threshold(22f))
        val merged = mutableListOf<Sound>()
        for (sound in found.sortedBy { it.start }) {
            val last = merged.lastOrNull()
            if (last != null && sound.start <= last.end + .15f) merged[merged.lastIndex] = Sound(last.start, maxOf(last.end, sound.end)) else merged += sound
        }
        return if (finished) merged else merged.filter { it.end < words.last().start }
    }

    private fun time(frame: Int) = (frame * HOP + WINDOW / 2f) / RATE

    private fun covered(words: List<Word>, before: Float, after: Float, grown: Boolean): BooleanArray {
        val covered = BooleanArray(frames)
        for (word in words) {
            val end = if (grown) maxOf(word.end, word.start + .1f + .06f * word.text.count(Char::isLetterOrDigit)) else word.end
            val from = ((word.start - before) * PER_SEC).roundToInt().coerceIn(0, frames)
            val to = ((end + after) * PER_SEC).roundToInt().coerceIn(from, frames)
            covered.fill(true, from, to)
        }
        return covered
    }

    /** Stretches where neither the pitch nor the mouth moves. A word the engine wasn't sure of doesn't excuse one. */
    private fun steady(words: List<Word>, quiet: Float): List<Sound> {
        val covered = covered(words.filter { !it.unsure }, .03f, .05f, grown = false)
        val result = mutableListOf<Sound>()
        val center = FloatArray(ORDER)
        fun voiced(i: Int) = clear[i] >= .6f && loud[i] >= quiet
        var i = 0
        while (i < frames) {
            if (!voiced(i)) { i++; continue }
            for (k in 0 until ORDER) center[k] = shape[i * ORDER + k]
            var count = 1
            var last = i
            var next = i + 1
            while (next < frames && next - last <= 2) {
                var distance = 0f
                for (k in 0 until ORDER) (shape[next * ORDER + k] - center[k]).let { distance += it * it }
                val step = abs(pitch[next] - pitch[last]).let { minOf(it, abs(it - 12)) }
                // 6.14 turns the distance into decibels.
                if (voiced(next) && 6.14f * sqrt(distance) <= 4.5f && step <= 1f) {
                    count++
                    for (k in 0 until ORDER) center[k] += (shape[next * ORDER + k] - center[k]) / minOf(count, 12)
                    last = next
                }
                next++
            }
            val length = (last - i + 1f) / PER_SEC
            val free = (i..last).count { !covered[it] } / PER_SEC.toFloat()
            if (length >= SHORTEST && free >= FREE || length >= STRETCHED) result += Sound(time(i), time(last))
            i = last + 1
        }
        return result
    }

    /** A voice where the engine wrote nothing at all, with some room for words that ran on longer than it thought. */
    private fun unexplained(words: List<Word>, quiet: Float): List<Sound> {
        val covered = covered(words, .05f, .12f, grown = true)
        val result = mutableListOf<Sound>()
        fun free(i: Int) = i < frames && !covered[i] && clear[i] >= .55f && loud[i] >= quiet
        var i = 0
        while (i < frames) {
            if (!free(i)) { i++; continue }
            var last = i
            while (free(last + 1) || free(last + 2)) last++
            // Any longer and it is more likely a sentence that the engine missed than an "uhh".
            if ((last - i + 1f) / PER_SEC in SHORTEST..LONGEST) result += Sound(time(i), time(last))
            i = last + 1
        }
        return result
    }

    /** How far the voice moves between its low and high notes, in semitones. Null until there is enough speech. */
    fun melody(words: List<Word>): Float? {
        if (frames < PER_SEC) return null
        val quiet = threshold(22f)
        val covered = covered(words, 0f, 0f, grown = false)
        val notes = (0 until frames).filter { covered[it] && clear[it] >= .75f && loud[it] >= quiet }.map { pitch[it] }
        if (notes.size < 5 * PER_SEC) return null
        // Tracking slips by an octave now and then. Nobody talks across more than one either side of their usual note.
        val usual = notes.sorted()[notes.size / 2]
        val sorted = notes.filter { abs(it - usual) < 9 }.sorted()
        return sorted[sorted.size * 9 / 10] - sorted[sorted.size / 10]
    }

    private companion object {
        const val RATE = 8000
        const val PER_SEC = 50
        const val HOP = RATE / PER_SEC
        const val WINDOW = HOP * 2
        /** 70 to 400 Hz. */
        const val SHORTEST_LAG = 20
        const val LAGS = 95
        const val ORDER = 10
        const val SHORTEST = .3f
        const val LONGEST = 1.5f
        const val FREE = .22f
        /** Even a real word isn't held this long unless the speaker is thinking. */
        const val STRETCHED = .65f
    }
}

/** Takes out the words that the engine made up to explain an "uhh". */
fun Heard.settled(): Heard = copy(
    words = words.filterNot { word ->
        word.unsure && sounds.any { minOf(it.end, word.end) - maxOf(it.start, word.start) >= .6f * (word.end - word.start) }
    },
)
