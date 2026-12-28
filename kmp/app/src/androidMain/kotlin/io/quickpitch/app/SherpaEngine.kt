package io.quickpitch.app

import android.content.Context
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import io.quickpitch.core.PieceReader
import io.quickpitch.core.Recogniser
import io.quickpitch.core.SAMPLE_RATE
import io.quickpitch.core.SpeechEngine
import io.quickpitch.core.Word
import java.io.File

/** How much sound the model takes in at a time, in seconds. */
private const val CHUNK_SEC = 1.28f

/** Kroko's English model running on sherpa-onnx. It copes with accents and "um" far better than the older Vosk model. */
class SherpaEngine(private val context: Context) : SpeechEngine {
    override fun load(): () -> Recogniser {
        val recognizer = OnlineRecognizer(
            context.assets,
            OnlineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig("speech/encoder.onnx", "speech/decoder.onnx", "speech/joiner.onnx"),
                    tokens = "speech/tokens.txt",
                    numThreads = 2,
                ),
                // A phrase ends after a second or two of quiet, and never in the middle of a word because it got long.
                endpointConfig = EndpointConfig(EndpointRule(false, 2.4f, 0f), EndpointRule(true, 1.2f, 0f), EndpointRule(false, 0f, 1e6f)),
            ),
        )
        // The Vosk model that earlier versions unpacked here.
        File(context.noBackupFilesDir, "speech-model").deleteRecursively()
        return { SherpaRecogniser(recognizer) }
    }
}

private class SherpaRecogniser(private val recognizer: OnlineRecognizer) : Recogniser {
    private val stream = recognizer.createStream()
    private val reader = PieceReader()
    private var chunks = 0
    private var phraseStart = 0f

    override val partial: String get() = reader.partial

    override fun accept(samples: ShortArray): List<Word> {
        stream.acceptWaveform(FloatArray(samples.size) { samples[it] / 32768f }, SAMPLE_RATE)
        val words = decode()
        if (!recognizer.isEndpoint(stream)) return words
        recognizer.reset(stream)
        phraseStart = chunks * CHUNK_SEC
        return words + listOfNotNull(reader.endPhrase())
    }

    override fun finish(): List<Word> {
        // The model only looks at whole chunks, so the last words need some quiet behind them.
        stream.acceptWaveform(FloatArray((SAMPLE_RATE * 1.5f).toInt()), SAMPLE_RATE)
        stream.inputFinished()
        return decode() + listOfNotNull(reader.endPhrase())
    }

    /** What this model has settled on never changes, so every word is certain once the next one begins. */
    private fun decode(): List<Word> {
        if (!recognizer.isReady(stream)) return emptyList()
        while (recognizer.isReady(stream)) {
            recognizer.decode(stream)
            chunks++
        }
        return recognizer.getResult(stream).let { reader.read(it.tokens.asList(), it.timestamps, phraseStart, it.ysProbs) }
    }

    override fun close() = stream.release()
}
