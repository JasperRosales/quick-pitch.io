package io.quickpitch.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

/** Reads the JSON that every Vosk build (Android, desktop, browser) produces. */
object VoskJson {
    fun partial(source: String): String = parse(source)?.get("partial")?.jsonPrimitive?.contentOrNull.orEmpty()

    fun words(source: String): List<Word> = parse(source)?.get("result")?.jsonArray.orEmpty().mapNotNull { item ->
        val word = item.jsonObject
        val text = word["word"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val start = word["start"]?.jsonPrimitive?.floatOrNull ?: return@mapNotNull null
        val end = word["end"]?.jsonPrimitive?.floatOrNull ?: return@mapNotNull null
        // The model's marker for a sound it couldn't match.
        if (text == "[unk]") null else Word(text, start, end, unsure = (word["conf"]?.jsonPrimitive?.floatOrNull ?: 1f) < UNSURE)
    }

    /** On recordings of real people, four out of five words below this were wrong. */
    private const val UNSURE = .6f

    private fun parse(source: String): JsonObject? = runCatching { json.parseToJsonElement(source).jsonObject }.getOrNull()
}

/** Joins the pieces a streaming recogniser gives, such as " vo", "ting" and ".", into whole words. */
class PieceReader {
    private var taken = 0
    private val text = StringBuilder()
    private var start = 0f
    private var last = 0f
    private var sure = 0f

    /** The word that is still being said. */
    val partial: String get() = text.toString()

    /**
     * Reads the pieces that came since last time and returns the words they finish. Both lists hold the whole phrase,
     * timed in seconds from [from]. [odds] says how likely each piece is, as a logarithm.
     */
    fun read(pieces: List<String>, times: FloatArray, from: Float, odds: FloatArray = FloatArray(pieces.size)): List<Word> {
        val words = mutableListOf<Word>()
        for (i in taken until pieces.size) {
            val at = maxOf(0f, from + times[i] - LAG_SEC)
            val piece = pieces[i].replace('▁', ' ')
            if (piece.startsWith(' ')) end(at)?.let { words += it }
            val part = piece.trim()
            if (part.any(Char::isLetterOrDigit)) {
                if (text.none(Char::isLetterOrDigit)) start = at
                last = at
                sure = minOf(sure, odds.getOrElse(i) { 0f })
            }
            text.append(part)
        }
        taken = pieces.size
        return words
    }

    /** Ends the phrase and returns its last word, if there is one. */
    fun endPhrase(): Word? {
        taken = 0
        return end(Float.MAX_VALUE)
    }

    private fun end(next: Float): Word? {
        // Only the start of each piece is known, so the end is a guess that never runs into the next word.
        val word = if (text.any(Char::isLetterOrDigit)) Word(text.toString(), start, minOf(last + PIECE_SEC, next), unsure = sure < UNSURE) else null
        text.clear()
        sure = 0f
        return word
    }

    private companion object {
        /** The engine notices a piece about this long after it was said. */
        const val LAG_SEC = .25f
        const val PIECE_SEC = .24f
        /** On recordings of real people, seven out of ten words below this were wrong. */
        const val UNSURE = -1.3f
    }
}

/** Cuts a stream of 16-bit samples into fixed loudness readings, whatever size the buffers arrive in. */
class LevelMeter(sampleRate: Int, private val onLevel: (Int) -> Unit) {
    private val window = ShortArray(sampleRate / LEVELS_PER_SEC)
    private var filled = 0
    private val volumes = mutableListOf<Float>()

    /** [gain] is how much the samples are about to be turned up. */
    fun accept(samples: ShortArray, count: Int, gain: Float = 1f) {
        for (i in 0 until count) {
            window[filled++] = samples[i]
            if (filled == window.size) {
                val volume = volume(window)
                volumes += volume
                onLevel(loudness(volume * gain))
                filled = 0
            }
        }
    }

    /** Every reading again, all turned up by the same amount. Along the way it depends on how loud the speaker had been so far. */
    fun evened(): List<Int> {
        if (volumes.isEmpty()) return emptyList()
        val loud = volumes.sorted()[(volumes.size * 95 / 100).coerceAtMost(volumes.lastIndex)]
        val gain = if (loud <= 0f) 1f else minOf(Volume.TARGET / loud, Volume.MOST)
        return volumes.map { loudness(it * gain) }
    }
}

/** The 44-byte header for 16-bit mono WAV. */
fun wavHeader(dataBytes: Int, sampleRate: Int): ByteArray {
    val out = ByteArray(44)
    fun text(at: Int, value: String) = value.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
    fun number(at: Int, value: Int, size: Int) = repeat(size) { out[at + it] = (value shr (8 * it)).toByte() }
    text(0, "RIFF"); number(4, 36 + dataBytes, 4); text(8, "WAVEfmt "); number(16, 16, 4)
    number(20, 1, 2); number(22, 1, 2); number(24, sampleRate, 4); number(28, sampleRate * 2, 4); number(32, 2, 2); number(34, 16, 2)
    text(36, "data"); number(40, dataBytes, 4)
    return out
}
