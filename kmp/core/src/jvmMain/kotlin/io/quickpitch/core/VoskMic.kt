package io.quickpitch.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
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
import org.vosk.Model
import org.vosk.Recognizer

const val SAMPLE_RATE = 16_000

/** An open microphone giving 16 kHz mono samples. */
interface PcmSource {
    /** Blocks until some samples arrive. Zero or less means the microphone has gone. */
    fun read(buffer: ShortArray): Int
    fun close()
}

/** One microphone stream feeds the recording, the level meter and the recogniser, all off the main thread. */
class VoskMic(
    private val model: SpeechModel,
    private val audioFile: (String) -> File,
    /** Asks for permission if needed, then opens the microphone. */
    private val open: suspend () -> Result<PcmSource>,
) : PitchMic {
    private val _heard = MutableStateFlow(Heard())
    override val heard: StateFlow<Heard> = _heard.asStateFlow()

    private val loading = Mutex()
    private var loaded: Model? = null
    private var worker: Thread? = null

    @Volatile private var running = false
    @Volatile private var paused = false

    override suspend fun prepare(): Boolean = load() != null

    private suspend fun load(): Model? = loading.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            // UnsatisfiedLinkError on an unsupported processor is an Error, not an Exception.
            try { Model(model.install().path) } catch (_: Exception) { null } catch (_: LinkageError) { null }
        }.also { loaded = it }
    }

    /** Starting and stopping never overlap, even when one pitch is abandoned for the next. */
    private val turn = Mutex()

    override suspend fun start(audioKey: String?): MicProblem? = turn.withLock {
        halt()
        _heard.value = Heard()
        val source = open().getOrElse { return if (it is SecurityException) MicProblem.Denied else MicProblem.Missing }
        val model = try { load() } catch (e: CancellationException) { source.close(); throw e }
        if (model == null) {
            source.close()
            return MicProblem.Model
        }
        paused = false
        running = true
        worker = thread(name = "pitch-mic", priority = Thread.MAX_PRIORITY) { listen(source, model, audioKey?.let(audioFile)) }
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

    private fun listen(source: PcmSource, model: Model, file: File?) {
        val recording = file?.let(::WavWriter)
        val recognizer = Recognizer(model, SAMPLE_RATE.toFloat()).apply { setWords(true) }
        val meter = LevelMeter(SAMPLE_RATE) { level -> _heard.update { it.copy(levels = it.levels + level) } }
        val buffer = ShortArray(SAMPLE_RATE / 10)
        try {
            while (running) {
                val count = source.read(buffer)
                if (count <= 0) break
                // Keep draining while paused so old sound doesn't leak in on resume.
                if (paused) continue
                recording?.write(buffer, count)
                meter.accept(buffer, count)
                if (recognizer.acceptWaveForm(buffer, count)) finish(recognizer.result)
                else VoskJson.partial(recognizer.partialResult).let { text -> if (text != _heard.value.partial) _heard.update { it.copy(partial = text) } }
            }
            finish(recognizer.finalResult)
        } finally {
            source.close()
            recognizer.close()
            recording?.close()
        }
    }

    private fun finish(result: String) {
        val words = VoskJson.words(result)
        _heard.update { it.copy(words = it.words + words, partial = "") }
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
