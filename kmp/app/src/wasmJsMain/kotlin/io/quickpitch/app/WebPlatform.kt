@file:OptIn(ExperimentalWasmJsInterop::class)

package io.quickpitch.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.quickpitch.core.AudioPlayer
import io.quickpitch.core.Heard
import io.quickpitch.core.Http
import io.quickpitch.core.HttpReply
import io.quickpitch.core.MicProblem
import io.quickpitch.core.PitchMic
import io.quickpitch.core.Speaker
import io.quickpitch.core.Store
import io.quickpitch.core.VoskJson
import kotlin.math.log10
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import org.khronos.webgl.get

fun webPlatform() = Platform(BrowserStore, BrowserMic, BrowserPlayer, browserHttp, { readClipboard().await<JsString?>()?.toString() }, speaker = browserSpeaker) { formatDate(it.toDouble()) }

/** Everything the app saves itself is JSON. Recordings are written on the JavaScript side. */
private object BrowserStore : Store {
    override suspend fun list(folder: String): List<String> = listFiles(folder).await<JsString>().toString().split('\n').filter { it.isNotEmpty() }
    override suspend fun read(key: String): ByteArray? = readText(key).await<JsString?>()?.toString()?.encodeToByteArray()
    override suspend fun write(key: String, bytes: ByteArray) { writeText(key, bytes.decodeToString()).await<JsAny?>() }
    override suspend fun delete(key: String) { deleteFile(key).await<JsAny?>() }
}

private object BrowserMic : PitchMic {
    private val _heard = MutableStateFlow(Heard())
    override val heard: StateFlow<Heard> = _heard.asStateFlow()
    private val turn = Mutex()

    override suspend fun prepare(): Boolean = prepareMic().await<JsBoolean>().toBoolean()

    override suspend fun start(audioKey: String?): MicProblem? = turn.withLock {
        stopMic().await<JsAny?>()
        _heard.value = Heard()
        val result = startMic(
            audioKey,
            onLevel = { rms -> _heard.update { it.copy(levels = it.levels + if (rms <= .001) 0 else ((20 * log10(rms) + 60) / 60 * 100).toInt().coerceIn(0, 100)) } },
            onPartial = { text -> _heard.update { it.copy(partial = text) } },
            onResult = { json -> _heard.update { it.copy(words = it.words + VoskJson.words(json), partial = "") } },
        ).await<JsString>().toString()
        when (result) {
            "" -> null
            "denied" -> MicProblem.Denied
            "missing" -> MicProblem.Missing
            else -> MicProblem.Model
        }
    }

    override fun pause() = pauseMic(true)
    override fun resume() = pauseMic(false)

    override suspend fun stop(): Heard = turn.withLock {
        stopMic().await<JsAny?>()
        _heard.value
    }
}

private object BrowserPlayer : AudioPlayer {
    override suspend fun load(key: String): Boolean = loadAudio(key).await<JsBoolean>().toBoolean()
    override fun play() = playAudio()
    override fun pause() = pauseAudio()
    override fun seek(seconds: Float) = seekAudio(seconds.toDouble())
    override val position: Float get() = audioPosition().toFloat()
    override val playing: Boolean get() = audioPlaying()
    override fun release() = releaseAudio()
}

private val browserSpeaker = Speaker { text ->
    try {
        speak(text).await<JsBoolean>().toBoolean()
    } catch (e: CancellationException) {
        hush()
        throw e
    }
}

private val browserHttp = Http { url, headers, body ->
    val reply = send(url, JsonObject(headers.mapValues { JsonPrimitive(it.value) }).toString(), body).await<JsString>().toString()
    HttpReply(reply.substringBefore('\n').toInt(), reply.substringAfter('\n'))
}

@Composable
actual fun rememberFilePicker(extensions: List<String>, onPicked: (Result<PickedFile>) -> Unit): () -> Unit {
    val picked by rememberUpdatedState(onPicked)
    return {
        pickFile(
            extensions.joinToString(",") { ".$it" },
            onPicked = { name, data -> picked(Result.success(PickedFile(name, ByteArray(data.length) { data[it] }))) },
            onFailed = { picked(Result.failure(IllegalStateException())) },
        )
    }
}

@Composable
actual fun KeepAwake(on: Boolean) {
    DisposableEffect(on) {
        if (on) keepAwake(true)
        onDispose { keepAwake(false) }
    }
}

/** The browser's back button is wired up once, in main. */
@Composable
actual fun OnBack(enabled: Boolean, action: () -> Unit) = Unit
