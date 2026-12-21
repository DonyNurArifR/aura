import Foundation
import Observation

public struct Chat: Identifiable, Equatable, Codable, Sendable {
    public var id: UUID
    public var title: String
    public var updated: Date
    public var messages: [Message]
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

    @ObservationIgnored private let file: URL?

    public init(session: ChatSession, file: URL?) {
        self.session = session
        self.file = file
        chats = Self.read(file).sorted { $0.updated > $1.updated }
        if let newest = chats.first {
            currentID = newest.id
            session.load(newest.messages)
        }
        session.onChange = { [weak self] in self?.sync() }
    }

    public func newChat() {
        leave()
        currentID = nil
        session.load([])
    }

    public func open(_ id: UUID) {
        guard id != currentID, let chat = chats.first(where: { $0.id == id }) else { return }
        leave()
        currentID = id
        session.load(chat.messages)
    }

    public func delete(_ id: UUID) {
        if id == currentID {
            currentID = nil
            session.load([])
        }
        chats.removeAll { $0.id == id }
        save()
    }

    public func deleteAll() {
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
        let messages = Array(session.messages.filter { !$0.streaming && !$0.text.isEmpty }.suffix(Self.messageLimit))
        if messages.isEmpty { return }
        let saved = chats.first { $0.id == currentID }
        if saved?.messages == messages { return }
        let chat = Chat(id: saved?.id ?? UUID(), title: Self.title(messages), updated: Date(), messages: messages)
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
