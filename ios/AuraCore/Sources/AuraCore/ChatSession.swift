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

    /// Writes notes about `dropped` turns on top of the `previous` notes, or nil when it cannot. Nil means no notes are ever made.
    @ObservationIgnored public var summarize: ((_ previous: String, _ dropped: [Message]) async -> String?)?

    /// Notes about the part of this chat that no longer fits the model, and the last message they cover.
    public private(set) var summary = ""
    public private(set) var summaryThrough: UUID?

    @ObservationIgnored private var chat: (any ModelChat)?
    @ObservationIgnored private var task: Task<Void, Never>?

    public init() {}

    /// Whole question and reply pairs before the current question, newest kept, within a size
    /// the model can hold. Errors and stops are left out.
    public func history() -> [Message] {
        window(pairsBeforeRequest()).kept.flatMap { $0 }
    }

    /// The notes about earlier turns, or an empty string when there are none or the chat was edited back past them.
    public func notes() -> String {
        guard !summary.isEmpty, let through = summaryThrough, messages.contains(where: { $0.id == through }) else { return "" }
        return summary
    }

    /// Whole question and reply pairs before the current question that the notes do not already cover.
    private func pairsBeforeRequest() -> [[Message]] {
        guard let current = messages.lastIndex(where: { $0.role == .user }), current > 0 else { return [] }
        var covered = 0
        if !notes().isEmpty, let through = summaryThrough, let at = messages.firstIndex(where: { $0.id == through }) { covered = at + 1 }
        var pairs: [[Message]] = []
        var asked: Message?
        for message in messages[min(covered, current)..<current] {
            if message.role == .user {
                asked = message
            } else if !message.text.isEmpty && !message.streaming {
                if let question = asked, !message.notice { pairs.append([question, message]) }
                asked = nil
            }
        }
        return pairs
    }

    /// Splits pairs into those too old to replay and the newest ones that fit.
    private func window(_ pairs: [[Message]]) -> (old: [[Message]], kept: [[Message]]) {
        var size = 0
        var kept: [[Message]] = []
        for pair in pairs.reversed() {
            size += pair.reduce(0) { $0 + $1.text.count }
            if size > Self.historyLimit { break }
            kept.insert(pair, at: 0)
        }
        return (Array(pairs.prefix(pairs.count - kept.count)), kept)
    }

    /// Writes notes for `dropped` pairs, replacing the old ones. Returns false when no notes could be made.
    private func writeNotes(_ dropped: [[Message]]) async -> Bool {
        guard let summarize else { return false }
        let flat = dropped.flatMap { $0 }
        guard let through = flat.last?.id else { return false }
        guard let written = await summarize(notes(), flat), !written.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !Task.isCancelled else { return false }
        summary = written
        summaryThrough = through
        return true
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
    public func load(_ saved: [Message], summary: String = "", summaryThrough: UUID? = nil) {
        task?.cancel()
        task = nil
        working = false
        discardChat()
        self.summary = summary
        self.summaryThrough = summaryThrough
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
        // A fresh model conversation replays only what fits; the rest is first condensed into notes.
        if !reused, summarize != nil {
            let old = window(pairsBeforeRequest()).old
            if !old.isEmpty {
                working = true
                task = Task { [weak self] in
                    guard let self else { return }
                    // Without notes the oldest turns are simply left out, as before.
                    _ = await self.writeNotes(old)
                    if Task.isCancelled { return }
                    guard let conversation = self.openChat(self.history()) else {
                        self.messages.append(Message(.assistant, "No model loaded. Pick one in Models.", notice: true))
                        self.working = false
                        self.task = nil
                        self.onChange()
                        return
                    }
                    self.chat = conversation
                    await self.run(conversation, request, canRetry: true)
                }
                return
            }
        }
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
            // The model's context is full. Condense everything before this request into notes and start over with them.
            if canRetry { _ = await writeNotes(pairsBeforeRequest()) }
            if Task.isCancelled { return }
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
