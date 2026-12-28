package io.quickpitch.core

import org.vosk.Model
import org.vosk.Recognizer

class VoskEngine(private val model: SpeechModel) : SpeechEngine {
    override fun load(): () -> Recogniser {
        val loaded = Model(model.install().path)
        return { VoskRecogniser(loaded) }
    }
}

private class VoskRecogniser(model: Model) : Recogniser {
    private val recognizer = Recognizer(model, SAMPLE_RATE.toFloat()).apply { setWords(true) }
    override var partial = ""
        private set

    override fun accept(samples: ShortArray): List<Word> {
        val done = recognizer.acceptWaveForm(samples, samples.size)
        partial = if (done) "" else VoskJson.partial(recognizer.partialResult)
        return if (done) VoskJson.words(recognizer.result) else emptyList()
    }

    override fun finish(): List<Word> = VoskJson.words(recognizer.finalResult)
    override fun close() = recognizer.close()
}
