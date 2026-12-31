package io.quickpitch.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.FileStore
import io.quickpitch.core.PcmSource
import io.quickpitch.core.RecordingMic
import io.quickpitch.core.SAMPLE_RATE
import io.quickpitch.core.SpeechModel
import io.quickpitch.core.VoskEngine
import io.quickpitch.core.jvmHttp
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.text.DateFormat
import java.util.Date
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.TargetDataLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun desktopPlatform(folder: File): Platform {
    val store = FileStore(folder)
    val model = SpeechModel(File(folder, "speech-model")) {
        checkNotNull(Platform::class.java.getResourceAsStream("/speech-model.tar.gz")) { "Speech model is not bundled" }
    }
    return Platform(
        store = store,
        mic = RecordingMic(VoskEngine(model), store::file) { withContext(NonCancellable) { withContext(Dispatchers.IO) { runCatching { LineSource() } } } },
        player = ClipPlayer(store),
        http = jvmHttp,
        readClipboard = { withContext(Dispatchers.IO) { runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull() } },
        speaker = DesktopSpeaker(),
        formatDate = { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) },
    )
}

private class LineSource : PcmSource {
    private val line: TargetDataLine = AudioSystem.getTargetDataLine(AudioFormat(SAMPLE_RATE.toFloat(), 16, 1, true, false)).apply {
        open(format, SAMPLE_RATE * 2)
        start()
    }
    private var bytes = ByteArray(0)

    override fun read(buffer: ShortArray): Int {
        if (bytes.size != buffer.size * 2) bytes = ByteArray(buffer.size * 2)
        val count = line.read(bytes, 0, bytes.size) / 2
        for (i in 0 until count) buffer[i] = ((bytes[i * 2].toInt() and 0xff) or (bytes[i * 2 + 1].toInt() shl 8)).toShort()
        return count
    }

    override fun close() {
        line.stop()
        line.close()
    }
}

private class ClipPlayer(private val store: FileStore) : AudioPlayer {
    private var clip: Clip? = null

    override suspend fun load(key: String): Boolean = withContext(Dispatchers.IO) {
        release()
        runCatching {
            AudioSystem.getAudioInputStream(store.file(key)).use { audio -> clip = AudioSystem.getClip().apply { open(audio) } }
        }.isSuccess
    }

    override fun play() {
        val clip = clip ?: return
        if (clip.microsecondPosition >= clip.microsecondLength) clip.microsecondPosition = 0
        clip.start()
    }

    override fun pause() { clip?.stop() }
    override fun seek(seconds: Float) { clip?.microsecondPosition = (seconds * 1_000_000).toLong() }
    override val position: Float get() = (clip?.microsecondPosition ?: 0) / 1_000_000f

    /** The line takes a moment to report itself active, so the end is judged by position instead. */
    override val playing: Boolean get() = clip?.let { it.microsecondPosition < it.microsecondLength } ?: false

    override fun release() {
        clip?.close()
        clip = null
    }
}

@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (Result<PickedFile>) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return remember(extensions) {
        {
            val dialog = FileDialog(null as Frame?, "Choose a script or deck", FileDialog.LOAD)
            dialog.setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in extensions }
            dialog.isVisible = true
            dialog.files.firstOrNull()?.let { file ->
                scope.launch { picked(withContext(Dispatchers.IO) { runCatching { PickedFile(file.name, file.readBytes()) } }) }
            }
        }
    }
}

@Composable
actual fun KeepAwake(on: Boolean) = Unit

/** Escape is handled by the window. */
@Composable
actual fun OnBack(enabled: Boolean, action: () -> Unit) = Unit
