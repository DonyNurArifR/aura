import AVFoundation
import Observation
import Speech

/// Dictation and spoken replies, both on the phone only.
@MainActor @Observable
final class Voice {
    private(set) var listening = false

    @ObservationIgnored private let recognizer = SFSpeechRecognizer()
    @ObservationIgnored private let audio = AVAudioEngine()
    @ObservationIgnored private var request: SFSpeechAudioBufferRecognitionRequest?
    @ObservationIgnored private var task: SFSpeechRecognitionTask?
    @ObservationIgnored private let synthesizer = AVSpeechSynthesizer()

    /// False where speech would have to leave the phone to be recognised.
    var canListen: Bool { recognizer?.supportsOnDeviceRecognition == true }

    func speak(_ text: String) { synthesizer.speak(AVSpeechUtterance(string: text)) }

    func toggle(onText: @escaping (String) -> Void) {
        if listening { return stop() }
        Task {
            guard await Self.allowed() else { return }
            start(onText)
        }
    }

    func stop() {
        guard listening else { return }
        listening = false
        audio.stop()
        audio.inputNode.removeTap(onBus: 0)
        request?.endAudio()
        task = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    private nonisolated static func allowed() async -> Bool {
        let speech = await withCheckedContinuation { continuation in
            SFSpeechRecognizer.requestAuthorization { continuation.resume(returning: $0 == .authorized) }
        }
        guard speech else { return false }
        return await AVAudioApplication.requestRecordPermission()
    }

    private func start(_ onText: @escaping (String) -> Void) {
        guard let recognizer else { return }
        let request = SFSpeechAudioBufferRecognitionRequest()
        request.requiresOnDeviceRecognition = true
        self.request = request
        do {
            try AVAudioSession.sharedInstance().setCategory(.record, mode: .measurement, options: .duckOthers)
            try AVAudioSession.sharedInstance().setActive(true)
            let input = audio.inputNode
            let format = input.outputFormat(forBus: 0)
            guard format.sampleRate > 0 else { return }
            input.installTap(onBus: 0, bufferSize: 1024, format: format) { buffer, _ in request.append(buffer) }
            try audio.start()
        } catch {
            audio.inputNode.removeTap(onBus: 0)
            return
        }
        listening = true
        task = recognizer.recognitionTask(with: request) { [weak self] result, error in
            let text = result?.bestTranscription.formattedString
            let finished = error != nil || result?.isFinal == true
            Task { @MainActor in
                if let text { onText(text) }
                if finished { self?.stop() }
            }
        }
    }
}
