package io.quickpitch.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.FileStore
import io.quickpitch.core.PcmSource
import io.quickpitch.core.SAMPLE_RATE
import io.quickpitch.core.SpeechModel
import io.quickpitch.core.VoskMic
import io.quickpitch.core.jvmHttp
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lets the microphone ask for permission through whichever activity is on screen. */
class PermissionGate {
    var ask: (() -> Unit)? = null
    private var waiting: CompletableDeferred<Boolean>? = null

    suspend fun request(context: Context): Boolean {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        val launch = ask ?: return false
        val answer = waiting ?: CompletableDeferred<Boolean>().also { waiting = it; launch() }
        return answer.await()
    }

    fun answer(granted: Boolean) {
        waiting?.complete(granted)
        waiting = null
    }
}

fun androidPlatform(context: Context, permission: PermissionGate, updater: Updater?): Platform {
    val store = FileStore(context.filesDir)
    val model = SpeechModel(File(context.noBackupFilesDir, "speech-model")) { context.assets.open("speech-model.bin") }
    return Platform(
        store = store,
        mic = VoskMic(model, store::file) {
            // Leaving while it opens must not lose track of an open microphone.
            if (permission.request(context)) withContext(NonCancellable) { withContext(Dispatchers.IO) { runCatching { MicSource() } } } else Result.failure(SecurityException())
        },
        player = FilePlayer(store),
        http = jvmHttp,
        readClipboard = { context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() },
        updater = updater,
        formatDate = { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) },
    )
}

private class MicSource : PcmSource {
    @SuppressLint("MissingPermission") // Checked just before this is created.
    private val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        maxOf(SAMPLE_RATE * 2, AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)),
    )

    init {
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IOException("Microphone is busy")
        }
        record.startRecording()
    }

    override fun read(buffer: ShortArray): Int = record.read(buffer, 0, buffer.size)

    override fun close() {
        runCatching { record.stop() }
        record.release()
    }
}

private class FilePlayer(private val store: FileStore) : AudioPlayer {
    private var player: MediaPlayer? = null

    override suspend fun load(key: String): Boolean = withContext(Dispatchers.IO) {
        release()
        val next = MediaPlayer()
        runCatching {
            next.setDataSource(store.file(key).path)
            next.prepare()
            player = next
        }.onFailure { next.release() }.isSuccess
    }

    override fun play() { player?.start() }
    override fun pause() { player?.pause() }
    override fun seek(seconds: Float) { player?.seekTo((seconds * 1000).toInt()) }
    override val position: Float get() = (player?.currentPosition ?: 0) / 1000f
    override val playing: Boolean get() = player?.isPlaying ?: false

    override fun release() {
        player?.release()
        player = null
    }
}

@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (Result<PickedFile>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            picked(
                withContext(Dispatchers.IO) {
                    runCatching {
                        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "file"
                        PickedFile(name, checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() })
                    }
                },
            )
        }
    }
    // Many file apps mislabel Office files, so everything is offered and the importer explains what it can't read.
    return { launcher.launch(arrayOf("*/*")) }
}

@Composable
actual fun KeepAwake() {
    val activity: Activity? = LocalActivity.current
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@Composable
actual fun OnBack(enabled: Boolean, action: () -> Unit) = BackHandler(enabled, action)
