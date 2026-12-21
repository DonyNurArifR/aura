import AuraCore
import Foundation
import LiteRTLM

/// The loaded model. An actor, so loading and closing never block the screen.
actor LiteRTModel {
    private var engine: Engine?

    func load(path: String, cacheDir: String, gpu: Bool) async throws {
        engine = nil
        let config = try EngineConfig(modelPath: path, backend: gpu ? .gpu : .cpu(), cacheDir: cacheDir)
        let engine = Engine(engineConfig: config)
        try await engine.initialize()
        self.engine = engine
    }

    func unload() { engine = nil }

    func conversation(_ config: ConversationConfig) async throws -> Conversation {
        guard let engine else { throw ModelError("No model loaded.") }
        return try await engine.createConversation(with: config)
    }
}

/// One conversation. It is created on the first message, off the main thread.
final class LiteRTChat: ModelChat, @unchecked Sendable {
    private let model: LiteRTModel
    private let config: ConversationConfig
    private let lock = NSLock()
    private var conversation: Conversation?
    private var closed = false

    init(model: LiteRTModel, systemPrompt: String, history: [AuraCore.Message], temperature: Float) throws {
        self.model = model
        config = ConversationConfig(
            systemMessage: LiteRTLM.Message(systemPrompt, role: .system),
            initialMessages: history.map { LiteRTLM.Message($0.text, role: $0.role == .user ? .user : .model) },
            // A fresh seed each time, so asking again can give a different answer.
            samplerConfig: try SamplerConfig(topK: 40, topP: 0.95, temperature: temperature, seed: Int.random(in: 1..<Int(Int32.max)))
        )
    }

    func send(_ text: String) -> AsyncThrowingStream<String, Error> {
        AsyncThrowingStream { continuation in
            let task = Task.detached { [self] in
                do {
                    let conversation = try await current()
                    for try await chunk in conversation.sendMessageStream(LiteRTLM.Message(text)) {
                        try Task.checkCancellation()
                        let piece = chunk.toString
                        if !piece.isEmpty { continuation.yield(piece) }
                    }
                    continuation.finish()
                } catch {
                    continuation.finish(throwing: error)
                }
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }

    private func current() async throws -> Conversation {
        if let existing = lock.withLock({ conversation }) { return existing }
        let created = try await model.conversation(config)
        return try lock.withLock {
            if closed {
                created.close()
                throw CancellationError()
            }
            conversation = created
            return created
        }
    }

    /// Closing waits for the native reply to stop, so it happens off the calling thread.
    func close() {
        let old = lock.withLock { () -> Conversation? in
            closed = true
            defer { conversation = nil }
            return conversation
        }
        if let old { DispatchQueue.global().async { old.close() } }
    }
}
