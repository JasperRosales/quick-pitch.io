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
        if (text == "[unk]") null else Word(text, start, end)
    }

    private fun parse(source: String): JsonObject? = runCatching { json.parseToJsonElement(source).jsonObject }.getOrNull()
}

/** Cuts a stream of 16-bit samples into fixed loudness readings, whatever size the buffers arrive in. */
class LevelMeter(sampleRate: Int, private val onLevel: (Int) -> Unit) {
    private val window = ShortArray(sampleRate / LEVELS_PER_SEC)
    private var filled = 0

    fun accept(samples: ShortArray, count: Int) {
        for (i in 0 until count) {
            window[filled++] = samples[i]
            if (filled == window.size) {
                onLevel(loudness(window))
                filled = 0
            }
        }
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
