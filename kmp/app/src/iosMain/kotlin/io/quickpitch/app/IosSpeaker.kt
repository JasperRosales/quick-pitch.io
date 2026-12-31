package io.quickpitch.app

import io.quickpitch.core.Speaker
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechSynthesizerDelegateProtocol
import platform.AVFAudio.AVSpeechUtterance
import platform.darwin.NSObject

/** The phone's own voice. */
class IosSpeaker : Speaker {
    private var waiting: CancellableContinuation<Boolean>? = null

    // The synthesizer only keeps a weak reference to this.
    private val delegate = object : NSObject(), AVSpeechSynthesizerDelegateProtocol {
        override fun speechSynthesizer(synthesizer: AVSpeechSynthesizer, didFinishSpeechUtterance: AVSpeechUtterance) {
            waiting?.takeIf { it.isActive }?.resume(true)
            waiting = null
        }
    }

    private val voice by lazy {
        AVSpeechSynthesizer().also {
            it.delegate = delegate
            // The app's own audio session belongs to the microphone, which can't play anything.
            it.usesApplicationAudioSession = false
        }
    }

    override suspend fun say(text: String): Boolean = withContext(Dispatchers.Main) {
        val english = AVSpeechSynthesisVoice.voiceWithLanguage("en-US") ?: return@withContext false
        suspendCancellableCoroutine { next ->
            waiting = next
            next.invokeOnCancellation { voice.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate) }
            voice.speakUtterance(AVSpeechUtterance.speechUtteranceWithString(text).apply { setVoice(english) })
        }
    }
}
