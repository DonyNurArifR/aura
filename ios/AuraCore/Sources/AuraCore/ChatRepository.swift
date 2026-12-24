import Foundation
import Observation

public struct Chat: Identifiable, Equatable, Codable, Sendable {
    public var id: UUID
    public var title: String
    public var updated: Date
    public var messages: [Message]
    public var pinned: Bool
    /// True once the user typed the title, so new messages no longer replace it.
    public var renamed: Bool
    /// Notes about the earlier part of a long chat, written by the model, and the last message they cover.
    public var summary: String
    public var summaryThrough: UUID?

    public init(id: UUID = UUID(), title: String, updated: Date, messages: [Message], pinned: Bool = false, renamed: Bool = false,
                summary: String = "", summaryThrough: UUID? = nil) {
        self.id = id; self.title = title; self.updated = updated; self.messages = messages
        self.pinned = pinned; self.renamed = renamed; self.summary = summary; self.summaryThrough = summaryThrough
    }

    /// Files saved before pinning and renaming existed have neither key.
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        title = try c.decode(String.self, forKey: .title)
        updated = try c.decode(Date.self, forKey: .updated)
        messages = try c.decode([Message].self, forKey: .messages)
        pinned = try c.decodeIfPresent(Bool.self, forKey: .pinned) ?? false
        renamed = try c.decodeIfPresent(Bool.self, forKey: .renamed) ?? false
        summary = try c.decodeIfPresent(String.self, forKey: .summary) ?? ""
        summaryThrough = try c.decodeIfPresent(UUID.self, forKey: .summaryThrough)
    }
}

/// Every saved chat, newest first, and which one the session holds. One JSON file replaced atomically.
@MainActor @Observable
public final class ChatRepository {
    private static let messageLimit = 200
    private static let titleLimit = 48

    public let session: ChatSession
    public private(set) var chats: [Chat] = []
    /// Nil while the chat on screen has nothing saved yet.
    public private(set) var currentID: UUID?
    /// True while the chat on screen is a temporary one: nothing of it is saved.
    public private(set) var temporary = false

    @ObservationIgnored private let file: URL?

    public init(session: ChatSession, file: URL?) {
        self.session = session
        self.file = file
        chats = Self.read(file).sorted { $0.updated > $1.updated }
        if let newest = chats.first {
            currentID = newest.id
            session.load(newest.messages, summary: newest.summary, summaryThrough: newest.summaryThrough)
        }
        session.onChange = { [weak self] in self?.sync() }
    }

    /// Starts a chat that is never saved. It is gone once the user leaves it.
    public func startTemporary() {
        leave()
        temporary = true
        currentID = nil
        session.load([])
    }

    public func newChat() {
        leave()
        temporary = false
        currentID = nil
        session.load([])
    }

    public func open(_ id: UUID) {
        guard id != currentID, let chat = chats.first(where: { $0.id == id }) else { return }
        leave()
        temporary = false
        currentID = id
        session.load(chat.messages, summary: chat.summary, summaryThrough: chat.summaryThrough)
    }

    public func delete(_ id: UUID) {
        if id == currentID {
            currentID = nil
            session.load([])
        }
        chats.removeAll { $0.id == id }
        save()
    }

    /// Gives a saved chat the user's own title. A blank title is ignored.
    public func rename(_ id: UUID, to title: String) {
        let clean = title.split(whereSeparator: \.isWhitespace).joined(separator: " ")
        guard !clean.isEmpty else { return }
        change(id) { $0.title = String(clean.prefix(Self.titleLimit * 2)); $0.renamed = true }
    }

    /// Pinned chats are listed first. Pinning does not change when a chat was last used.
    public func pin(_ id: UUID, _ pinned: Bool) {
        change(id) { $0.pinned = pinned }
    }

    /// The chat as plain text to share or keep, or nil when there is no such chat.
    public func export(_ id: UUID) -> String? {
        guard let chat = chats.first(where: { $0.id == id }) else { return nil }
        var out = chat.title + "\n\n"
        for message in chat.messages where !message.notice {
            out += (message.role == .user ? "You:\n" : "AURA:\n") + message.text.trimmingCharacters(in: .whitespacesAndNewlines) + "\n\n"
        }
        return out + "Exported from AURA. Written on this device."
    }

    /// Every chat as plain text, newest first, or nil when there are none.
    public func exportAll() -> String? {
        let all = chats.compactMap { export($0.id) }
        return all.isEmpty ? nil : all.joined(separator: "\n\n---\n\n")
    }

    private func change(_ id: UUID, _ edit: (inout Chat) -> Void) {
        guard let index = chats.firstIndex(where: { $0.id == id }) else { return }
        edit(&chats[index])
        save()
    }

    public func deleteAll() {
        temporary = false
        currentID = nil
        session.load([])
        chats = []
        // A file set aside as unreadable may hold chats too.
        if let file { try? FileManager.default.removeItem(at: file.appendingPathExtension("unreadable")) }
        save()
    }

    /// Stops a reply in progress, so what was written stays with the chat being left.
    private func leave() {
        session.cancel()
        sync()
    }

    /// Copies the finished messages on screen into their chat, creating it on the first one.
    private func sync() {
        if temporary { return }
        let messages = Array(session.messages.filter { !$0.streaming && !$0.text.isEmpty }.suffix(Self.messageLimit))
        if messages.isEmpty { return }
        let saved = chats.first { $0.id == currentID }
        // The notes count only while the message they end at is still saved with the chat.
        let notes = messages.contains { $0.id == session.summaryThrough } ? session.summary : ""
        let through = notes.isEmpty ? nil : session.summaryThrough
        if saved?.messages == messages && saved?.summary == notes && saved?.summaryThrough == through { return }
        let chat = Chat(
            id: saved?.id ?? UUID(),
            title: saved?.renamed == true ? saved!.title : Self.title(messages),
            updated: Date(), messages: messages,
            pinned: saved?.pinned ?? false, renamed: saved?.renamed ?? false,
            summary: notes, summaryThrough: through
        )
        currentID = chat.id
        chats.removeAll { $0.id == chat.id }
        chats.insert(chat, at: 0)
        save()
    }

    private static func title(_ messages: [Message]) -> String {
        let first = messages.first { $0.role == .user }?.text ?? ""
        let line = first.split(whereSeparator: \.isWhitespace).joined(separator: " ")
        return line.count <= titleLimit ? line : line.prefix(titleLimit).trimmingCharacters(in: .whitespaces) + "\u{2026}"
    }

    private func save() {
        guard let file, let data = try? JSONEncoder().encode(chats) else { return }
        try? data.write(to: file, options: .atomic)
    }

    /// A file that cannot be read is set aside, so the next save does not destroy it.
    private static func read(_ file: URL?) -> [Chat] {
        guard let file, FileManager.default.fileExists(atPath: file.path) else { return [] }
        do {
            return try JSONDecoder().decode([Chat].self, from: Data(contentsOf: file))
        } catch {
            let aside = file.appendingPathExtension("unreadable")
            try? FileManager.default.removeItem(at: aside)
            try? FileManager.default.moveItem(at: file, to: aside)
            return []
        }
    }
}
