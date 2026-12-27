import Foundation
import QuickPitchKit

/// The shared app calls this from one background thread at a time.
final class Vosk: SpeechEngine {
    private var model: OpaquePointer?

    func load() -> Bool {
        if model == nil {
            vosk_set_log_level(-1)
            model = vosk_model_new(Bundle.main.bundlePath + "/vosk-model")
        }
        return model != nil
    }

    func recognizer(sampleRate: Float) -> (any Recognizer)? {
        guard let model, let recognizer = vosk_recognizer_new(model, sampleRate) else { return nil }
        vosk_recognizer_set_words(recognizer, 1)
        return VoskRecognizer(recognizer)
    }
}

private final class VoskRecognizer: Recognizer {
    private let recognizer: OpaquePointer

    init(_ recognizer: OpaquePointer) { self.recognizer = recognizer }

    func accept(samples: UnsafeMutableRawPointer, count: Int32) -> Bool {
        vosk_recognizer_accept_waveform_s(recognizer, samples.assumingMemoryBound(to: Int16.self), count) != 0
    }

    // Vosk reuses the memory behind each of these, so they are copied straight away.
    func result() -> String { String(cString: vosk_recognizer_result(recognizer)) }
    func partialResult() -> String { String(cString: vosk_recognizer_partial_result(recognizer)) }
    func finalResult() -> String { String(cString: vosk_recognizer_final_result(recognizer)) }

    func close() { vosk_recognizer_free(recognizer) }
}
