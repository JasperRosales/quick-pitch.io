package io.quickpitch.core

import kotlinx.coroutines.flow.StateFlow

/** Files on this device, addressed by keys like `sessions/abc.json`. */
interface Store {
    suspend fun list(folder: String): List<String>
    suspend fun read(key: String): ByteArray?
    suspend fun write(key: String, bytes: ByteArray)
    suspend fun delete(key: String)
}

/** What the microphone has picked up so far in this pitch. */
data class Heard(
    val words: List<Word> = emptyList(),
    /** The phrase being recognised right now. It may still change. */
    val partial: String = "",
    val levels: List<Int> = emptyList(),
    /** Sounds that no word explains. */
    val sounds: List<Sound> = emptyList(),
    /** How far the voice moved, in semitones. Known once the microphone has closed. */
    val melody: Float? = null,
) {
    val level: Int get() = levels.lastOrNull() ?: 0
}

enum class MicProblem(val message: String) {
    Denied("Microphone access is off. You can allow it in your system settings."),
    Missing("No microphone found."),
    Model("Speech recognition couldn't start on this device."),
}

interface PitchMic {
    val heard: StateFlow<Heard>

    /** Loads the speech model ahead of time. Safe to call repeatedly. False if it can't be loaded. */
    suspend fun prepare(): Boolean

    /** Opens the microphone, recording to [audioKey] when given. Returns what went wrong, or null. */
    suspend fun start(audioKey: String?): MicProblem?
    fun pause()
    fun resume()

    /** Closes the microphone and returns everything heard, including the final words. */
    suspend fun stop(): Heard
}

interface AudioPlayer {
    suspend fun load(key: String): Boolean
    fun play()
    fun pause()
    fun seek(seconds: Float)
    val position: Float
    val playing: Boolean
    fun release()
}

class HttpReply(val status: Int, val body: String)

fun interface Http {
    /** Posts [body] as JSON, or just reads when there is none. Throws when the network can't be reached. */
    suspend fun send(url: String, headers: Map<String, String>, body: String?): HttpReply
}
