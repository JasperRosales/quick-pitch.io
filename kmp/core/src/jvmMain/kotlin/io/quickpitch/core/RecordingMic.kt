package io.quickpitch.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val SAMPLE_RATE = 16_000

/** An open microphone giving 16 kHz mono samples. */
interface PcmSource {
    /** Blocks until some samples arrive. Zero or less means the microphone has gone. */
    fun read(buffer: ShortArray): Int
    fun close()
}

/** Turns sound into words. Each pitch gets its own. */
interface Recogniser {
    /** Takes in more sound and returns the words that are now certain. */
    fun accept(samples: ShortArray): List<Word>

    /** What it makes of the sound since the last certain word. It may still change. */
    val partial: String

    /** Returns the words still in the air once the sound has ended. */
    fun finish(): List<Word>
    fun close()
}

fun interface SpeechEngine {
    /** Loads the speech model, which can take a moment, and returns a way to start listening. Throws if it can't run here. */
    fun load(): () -> Recogniser
}

/** One microphone stream feeds the recording, the level meter and the recogniser, all off the main thread. */
class RecordingMic(
    private val engine: SpeechEngine,
    private val audioFile: (String) -> File,
    /** How long the end of a pitch waits for a slow phone to catch up. What it hasn't got to by then is left out. */
    private val patience: Duration = 10.seconds,
    /** Asks for permission if needed, then opens the microphone. */
    private val open: suspend () -> Result<PcmSource>,
) : PitchMic {
    private val _heard = MutableStateFlow(Heard())
    override val heard: StateFlow<Heard> = _heard.asStateFlow()

    private val loading = Mutex()
    private var loaded: (() -> Recogniser)? = null
    private var worker: Thread? = null

    @Volatile private var running = false
    @Volatile private var paused = false

    override suspend fun prepare(): Boolean = load() != null

    private suspend fun load(): (() -> Recogniser)? = loading.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            // UnsatisfiedLinkError on an unsupported processor is an Error, not an Exception.
            try { engine.load() } catch (_: Exception) { null } catch (_: LinkageError) { null }
        }.also { loaded = it }
    }

    /** Starting and stopping never overlap, even when one pitch is abandoned for the next. */
    private val turn = Mutex()

    override suspend fun start(audioKey: String?): MicProblem? = turn.withLock {
        halt()
        _heard.value = Heard()
        val source = open().getOrElse { return if (it is SecurityException) MicProblem.Denied else MicProblem.Missing }
        val listener = try { load() } catch (e: CancellationException) { source.close(); throw e }
        if (listener == null) {
            source.close()
            return MicProblem.Model
        }
        paused = false
        running = true
        worker = thread(name = "pitch-mic", priority = Thread.MAX_PRIORITY) { listen(source, listener, audioKey?.let(audioFile)) }
        null
    }

    override fun pause() { paused = true }
    override fun resume() { paused = false }

    override suspend fun stop(): Heard = turn.withLock { halt() }

    private suspend fun halt(): Heard {
        running = false
        worker?.let { withContext(Dispatchers.IO + NonCancellable) { it.join() } }
        worker = null
        return _heard.value
    }

    private fun listen(source: PcmSource, listener: () -> Recogniser, file: File?) {
        val recording = file?.let(::WavWriter)
        val sound = LinkedBlockingQueue<ShortArray>()
        // Recognising comes in bursts, so it gets a thread of its own. Otherwise the levels on screen would stutter with it.
        val words = thread(name = "pitch-words") { recognise(sound, listener) }
        val meter = LevelMeter(SAMPLE_RATE) { level -> _heard.update { it.copy(levels = it.levels + level) } }
        val volume = Volume(SAMPLE_RATE)
        val buffer = ShortArray(SAMPLE_RATE / 10)
        try {
            while (running) {
                val count = source.read(buffer)
                if (count <= 0) break
                // Keep draining while paused so old sound doesn't leak in on resume.
                if (paused) continue
                meter.accept(buffer, count, volume.gain)
                volume.even(buffer, count)
                recording?.write(buffer, count)
                sound.put(buffer.copyOf(count))
            }
        } finally {
            source.close()
            recording?.close()
            sound.put(END)
            words.join(patience.inWholeMilliseconds)
            if (words.isAlive) {
                sound.clear()
                sound.put(END)
                words.join()
            }
            _heard.update { it.copy(levels = meter.evened()) }
        }
    }

    private fun recognise(sound: LinkedBlockingQueue<ShortArray>, listener: () -> Recogniser) {
        val recogniser = listener()
        // This goes no further than the words do, so on a slow phone nothing looks unexplained.
        val voice = VoiceMeter()
        try {
            while (true) {
                val samples = sound.take()
                if (samples === END) break
                voice.accept(samples)
                show(recogniser.accept(samples), recogniser.partial, voice)
            }
            show(recogniser.finish(), "", voice)
            _heard.update { it.copy(sounds = voice.sounds(it.words, finished = true), melody = voice.melody(it.words)) }
        } finally {
            recogniser.close()
        }
    }

    private fun show(words: List<Word>, partial: String, voice: VoiceMeter) {
        if (words.isEmpty() && partial == _heard.value.partial) return
        val all = if (words.isEmpty()) _heard.value.words else _heard.value.words + words
        val sounds = if (words.isEmpty()) _heard.value.sounds else voice.sounds(all, finished = false)
        _heard.update { it.copy(words = all, partial = partial, sounds = sounds) }
    }

    private companion object {
        val END = ShortArray(0)
    }
}

/** A full disk ends the recording, never the pitch. */
private class WavWriter(private val file: File) {
    private var out: RandomAccessFile? = null
    private var bytes = 0
    private val packed = ByteBuffer.allocate(SAMPLE_RATE).order(ByteOrder.LITTLE_ENDIAN)

    init {
        attempt {
            file.parentFile?.mkdirs()
            RandomAccessFile(file, "rw").also { out = it }.run {
                setLength(0)
                write(wavHeader(0, SAMPLE_RATE))
            }
        }
    }

    fun write(samples: ShortArray, count: Int) = attempt {
        packed.clear()
        for (i in 0 until count) packed.putShort(samples[i])
        out?.write(packed.array(), 0, count * 2)
        bytes += count * 2
    }

    fun close() = attempt {
        out?.run {
            seek(0)
            write(wavHeader(bytes, SAMPLE_RATE))
            close()
        }
    }

    private fun attempt(block: () -> Unit) {
        try {
            block()
        } catch (_: IOException) {
            runCatching { out?.close() }
            out = null
            file.delete()
        }
    }
}
