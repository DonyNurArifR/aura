import Foundation
import Observation

/// The chat on screen and the model conversation behind it.
@MainActor @Observable
public final class ChatSession {
    /// How much earlier conversation a model can be given.
    static let historyLimit = 6_000

    public private(set) var messages: [Message] = []
    public private(set) var working = false

    /// Called after the finished messages change, so they can be saved.
    @ObservationIgnored public var onChange: () -> Void = {}
    /// Starts a model conversation holding `history`, or nil when no model is loaded.
    @ObservationIgnored public var openChat: (_ history: [Message]) -> (any ModelChat)? = { _ in nil }

    @ObservationIgnored private var chat: (any ModelChat)?
    @ObservationIgnored private var task: Task<Void, Never>?

    public init() {}

    /// Whole question and reply pairs before the current question, newest kept, within a size
    /// the model can hold. Errors and stops are left out.
    public func history() -> [Message] {
        guard let current = messages.lastIndex(where: { $0.role == .user }), current > 0 else { return [] }
        var pairs: [[Message]] = []
        var asked: Message?
        for message in messages[..<current] {
            if message.role == .user {
                asked = message
            } else if !message.text.isEmpty && !message.streaming {
                if let question = asked, !message.notice { pairs.append([question, message]) }
                asked = nil
            }
        }
        var size = 0
        var kept: [[Message]] = []
        for pair in pairs.reversed() {
            size += pair.reduce(0) { $0 + $1.text.count }
            if size > Self.historyLimit { break }
            kept.insert(pair, at: 0)
        }
        return kept.flatMap { $0 }
    }

    public func send(_ text: String) {
        let request = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !request.isEmpty, !working else { return }
        messages.append(Message(.user, request))
        onChange()
        answer(request)
    }

    /// Answers the last question again, replacing the reply.
    public func regenerate() {
        guard !working, let last = messages.lastIndex(where: { $0.role == .user }) else { return }
        discardChat()
        messages.removeSubrange((last + 1)...)
        answer(messages[last].text)
    }

    /// Replaces one of the user's messages and answers it again. Everything after it is dropped, as in
    /// the other chat apps. Does nothing while a reply is being written, or for a message that is not the user's.
    public func edit(_ id: UUID, to text: String) {
        let request = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !working, !request.isEmpty, let at = messages.firstIndex(where: { $0.id == id && $0.role == .user }) else { return }
        discardChat()
        messages.removeSubrange(at...)
        send(request)
    }

    /// Stops the reply. What was written so far stays.
    public func cancel() {
        guard working else { return }
        task?.cancel()
        task = nil
        working = false
        discardChat()
        if let index = messages.indices.last, messages[index].streaming {
            messages[index].streaming = false
        } else {
            messages.append(Message(.assistant, "Stopped.", notice: true))
        }
        onChange()
    }

    /// Replaces the conversation on screen. Does not save the one being left; cancel first for that.
    public func load(_ saved: [Message]) {
        task?.cancel()
        task = nil
        working = false
        discardChat()
        messages = saved.map { var m = $0; m.streaming = false; return m }
    }

    /// Stops any reply and forgets the model conversation. Call before swapping or unloading the model.
    public func reset() {
        cancel()
        discardChat()
    }

    private func discardChat() {
        chat?.close()
        chat = nil
    }

    private func answer(_ request: String) {
        let reused = chat != nil
        let history = self.history()
        guard let conversation = chat ?? openChat(history) else {
            messages.append(Message(.assistant, "No model loaded. Pick one in Models.", notice: true))
            onChange()
            return
        }
        chat = conversation
        working = true
        // An old conversation can outgrow the model's context, so one retry starts without history.
        let canRetry = reused || !history.isEmpty
        task = Task { await run(conversation, request, canRetry: canRetry) }
    }

    private func run(_ conversation: any ModelChat, _ request: String, canRetry: Bool) async {
        let replyID = UUID()
        var text = ""
        do {
            for try await chunk in conversation.send(request) {
                // A cancelled task must not write into whatever chat is on screen now.
                if Task.isCancelled { return }
                text += chunk
                if let index = messages.firstIndex(where: { $0.id == replyID }) {
                    messages[index].text = text
                } else {
                    messages.append(Message(.assistant, text, streaming: true, id: replyID))
                }
            }
            if Task.isCancelled { return }
            messages.removeAll { $0.id == replyID }
            let blank = text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            messages.append(Message(.assistant, blank ? "The model gave no answer." : text, notice: blank, id: replyID))
        } catch {
            if Task.isCancelled { return }
            discardChat()
            messages.removeAll { $0.id == replyID }
            if canRetry, let fresh = openChat([]) {
                chat = fresh
                await run(fresh, request, canRetry: false)
                return
            }
            messages.append(Message(.assistant, "Model error: \(error.localizedDescription)", notice: true))
        }
        working = false
        task = nil
        onChange()
    }
}
