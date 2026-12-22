import AuraCore
import Foundation

/// Stands in for a model in UI tests: launch with `-scripted`.
final class ScriptedChat: ModelChat, @unchecked Sendable {
    func send(_ text: String) -> AsyncThrowingStream<String, Error> {
        // "md:" followed by text is answered with that text as written, to look at Markdown styling.
        let reply = text.hasPrefix("md:") ? String(text.dropFirst(3)) : "You said: **\(text)**\n\n- This reply is scripted.\n- No model is running."
            + String(repeating: " More words follow so that there is time to stop.", count: text.contains("long") ? 40 : 0)
        return AsyncThrowingStream { continuation in
            let task = Task {
                for word in reply.split(separator: " ", omittingEmptySubsequences: false) {
                    try await Task.sleep(for: .milliseconds(60))
                    continuation.yield(String(word) + " ")
                }
                continuation.finish()
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }

    func close() {}
}
