import Foundation

public struct Message: Identifiable, Equatable, Codable, Sendable {
    public enum Role: String, Codable, Sendable { case user, assistant }

    public var id: UUID
    public var role: Role
    public var text: String
    /// Something AURA says about the conversation, such as an error. Never sent to the model.
    public var notice: Bool
    public var streaming: Bool

    public init(_ role: Role, _ text: String, notice: Bool = false, streaming: Bool = false, id: UUID = UUID()) {
        self.id = id; self.role = role; self.text = text; self.notice = notice; self.streaming = streaming
    }
}

/// One conversation held by the model. It remembers what was sent to it.
public protocol ModelChat: AnyObject, Sendable {
    /// Streams the reply in pieces.
    func send(_ text: String) -> AsyncThrowingStream<String, Error>
    /// Stops any reply being written and frees the conversation.
    func close()
}

/// For reasoning models: passes on only what follows the reasoning. A reply that never closes it shows nothing.
public final class HiddenThinking: ModelChat {
    private static let end = "</think>"
    private let chat: any ModelChat

    public init(_ chat: any ModelChat) { self.chat = chat }

    public func close() { chat.close() }

    public func send(_ text: String) -> AsyncThrowingStream<String, Error> {
        let source = chat.send(text)
        return AsyncThrowingStream { continuation in
            let task = Task {
                var thought = ""
                var thinking = true
                var started = false
                do {
                    for try await chunk in source {
                        var out = chunk
                        if thinking {
                            thought += chunk
                            guard let end = thought.range(of: Self.end) else { continue }
                            thinking = false
                            out = String(thought[end.upperBound...])
                        }
                        // Drop the blank lines between the reasoning and the answer.
                        if !started { out = String(out.drop(while: \.isWhitespace)) }
                        if !out.isEmpty {
                            started = true
                            continuation.yield(out)
                        }
                    }
                    continuation.finish()
                } catch {
                    continuation.finish(throwing: error)
                }
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }
}
