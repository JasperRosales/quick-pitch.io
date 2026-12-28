@file:OptIn(ExperimentalForeignApi::class)

package io.quickpitch.app

import io.quickpitch.core.Heard
import io.quickpitch.core.LevelMeter
import io.quickpitch.core.MicProblem
import io.quickpitch.core.PitchMic
import io.quickpitch.core.VoiceMeter
import io.quickpitch.core.Volume
import io.quickpitch.core.VoskJson
import io.quickpitch.core.wavHeader
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ShortVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.posix.FILE
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fseek
import platform.posix.fwrite
import platform.posix.remove

const val SAMPLE_RATE = 16_000

/** Vosk, the engine every version of the app uses. It is a C library here, so the Swift side wraps it. */
interface SpeechEngine {
    /** Loads the model. Slow the first time, and safe to repeat. */
    fun load(): Boolean

    /** Null until the model has loaded. */
    fun recognizer(sampleRate: Float): Recognizer?
}

interface Recognizer {
    /** True when a phrase has just ended, and [result] has its words. */
    fun accept(samples: CPointer<ShortVar>, count: Int): Boolean
    fun result(): String
    fun partialResult(): String
    fun finalResult(): String
    fun close()
}

/** Something that hands over 16 kHz mono samples as they arrive. */
interface PcmFeed {
    /** False if there is nothing to listen to. */
    fun start(onSamples: (ShortArray) -> Unit): Boolean
    fun stop()
}

/** One microphone stream feeds the recording, the level meter and the recogniser, all off the main thread. */
class IosMic(
    private val engine: SpeechEngine,
    private val store: FolderStore,
    private val allowed: suspend () -> Boolean,
    private val newFeed: () -> PcmFeed,
) : PitchMic {
    private val _heard = MutableStateFlow(Heard())
    override val heard: StateFlow<Heard> = _heard.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default)
    private val loading = Mutex()

    /** Starting and stopping never overlap, even when one pitch is abandoned for the next. */
    private val turn = Mutex()
    private var feed: PcmFeed? = null
    private var samples: Channel<ShortArray>? = null
    private var worker: Job? = null

    @Volatile private var paused = false

    override suspend fun prepare(): Boolean = loading.withLock { withContext(Dispatchers.IO) { engine.load() } }

    override suspend fun start(audioKey: String?): MicProblem? = turn.withLock {
        halt()
        _heard.value = Heard()
        if (!allowed()) return MicProblem.Denied
        if (!prepare()) return MicProblem.Model
        withContext(Dispatchers.IO) {
            val recognizer = engine.recognizer(SAMPLE_RATE.toFloat()) ?: return@withContext MicProblem.Model
            paused = false
            val arriving = Channel<ShortArray>(Channel.UNLIMITED)
            val source = newFeed()
            if (!source.start { if (!paused) arriving.trySend(it) }) {
                source.stop()
                recognizer.close()
                return@withContext MicProblem.Missing
            }
            feed = source
            samples = arriving
            worker = scope.launch { listen(arriving, recognizer, audioKey?.let(store::newPath)) }
            null
        }
    }

    override fun pause() { paused = true }
    override fun resume() { paused = false }

    override suspend fun stop(): Heard = turn.withLock { halt() }

    private suspend fun halt(): Heard = withContext(NonCancellable + Dispatchers.IO) {
        feed?.stop()
        // What has already arrived is still worked through, so the last words count.
        samples?.close()
        worker?.join()
        feed = null
        samples = null
        worker = null
        _heard.value
    }

    private suspend fun listen(arriving: Channel<ShortArray>, recognizer: Recognizer, path: String?) {
        val recording = path?.let(::WavFile)
        val meter = LevelMeter(SAMPLE_RATE) { level -> _heard.update { it.copy(levels = it.levels + level) } }
        val volume = Volume(SAMPLE_RATE)
        val voice = VoiceMeter()
        try {
            for (chunk in arriving) {
                if (chunk.isEmpty()) continue
                meter.accept(chunk, chunk.size, volume.gain)
                volume.even(chunk)
                recording?.write(chunk)
                voice.accept(chunk)
                if (chunk.usePinned { recognizer.accept(it.addressOf(0), chunk.size) }) finish(recognizer.result(), voice)
                else VoskJson.partial(recognizer.partialResult()).let { text -> if (text != _heard.value.partial) _heard.update { it.copy(partial = text) } }
            }
            finish(recognizer.finalResult(), voice)
            _heard.update { it.copy(levels = meter.evened(), sounds = voice.sounds(it.words, finished = true), melody = voice.melody(it.words)) }
        } finally {
            recognizer.close()
            recording?.close()
        }
    }

    private fun finish(result: String, voice: VoiceMeter) {
        val words = _heard.value.words + VoskJson.words(result)
        val sounds = voice.sounds(words, finished = false)
        _heard.update { it.copy(words = words, partial = "", sounds = sounds) }
    }
}

/** A full disk ends the recording, never the pitch. */
private class WavFile(private val path: String) {
    private var file: CPointer<FILE>? = fopen(path, "wb")
    private var bytes = 0

    init { put(wavHeader(0, SAMPLE_RATE)) }

    fun write(samples: ShortArray) {
        val packed = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            packed[i * 2] = samples[i].toByte()
            packed[i * 2 + 1] = (samples[i].toInt() shr 8).toByte()
        }
        put(packed)
        bytes += packed.size
    }

    fun close() {
        file?.let { fseek(it, 0, SEEK_SET) }
        put(wavHeader(bytes, SAMPLE_RATE))
        file?.let { fclose(it) }
        file = null
    }

    private fun put(data: ByteArray) {
        val out = file ?: return
        val written = data.usePinned { fwrite(it.addressOf(0), 1u, data.size.toULong(), out) }
        if (written.toInt() == data.size) return
        fclose(out)
        file = null
        remove(path)
    }
}
