package io.quickpitch.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import io.quickpitch.core.Speaker
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** The phone's own text-to-speech voice, and only one that works without a connection. It starts up the first time it's needed, and then stays ready. */
class AndroidSpeaker(private val context: Context) : Speaker {
    private var voice: TextToSpeech? = null
    private var count = 0

    override suspend fun say(text: String): Boolean = withContext(Dispatchers.Main) {
        val voice = voice ?: start() ?: return@withContext false
        val id = "line ${count++}"
        suspendCancellableCoroutine { waiting ->
            fun finish(aloud: Boolean) { if (waiting.isActive) waiting.resume(aloud) }
            voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) = Unit
                override fun onDone(utteranceId: String) { if (utteranceId == id) finish(true) }
                @Deprecated("Still called by older versions of Android")
                override fun onError(utteranceId: String) { if (utteranceId == id) finish(false) }
                override fun onError(utteranceId: String, errorCode: Int) { if (utteranceId == id) finish(false) }
            })
            waiting.invokeOnCancellation { voice.stop() }
            if (voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) finish(false)
        }
    }

    /** The usual voice if it's on the phone already, or else the best English one that is. */
    private fun offline(engine: TextToSpeech): Boolean {
        fun Voice.here() = !isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty()
        if (engine.voice?.here() == true) return true
        val other = engine.voices.orEmpty().filter { it.here() && it.locale.language == "en" }.maxByOrNull { it.quality } ?: return false
        return engine.setVoice(other) == TextToSpeech.SUCCESS
    }

    private suspend fun start(): TextToSpeech? {
        val ready = CompletableDeferred<Boolean>()
        val engine = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }
        val works = try {
            ready.await() && engine.setLanguage(Locale.US) >= TextToSpeech.LANG_AVAILABLE && offline(engine)
        } catch (e: Throwable) {
            engine.shutdown()
            throw e
        }
        if (!works) engine.shutdown()
        return engine.takeIf { works }.also { voice = it }
    }
}
