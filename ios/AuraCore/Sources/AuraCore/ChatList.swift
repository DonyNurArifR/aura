import Foundation

/// One heading in the chat list and the chats under it.
public struct ChatGroup: Equatable, Sendable {
    public let label: String
    public let chats: [Chat]
}

public enum ChatList {
    public static let pinned = "Pinned"
    public static let today = "Today"
    public static let yesterday = "Yesterday"
    public static let week = "Previous 7 days"
    public static let older = "Older"

    /// Chats whose title or any message contains every word typed, ignoring case. A blank query keeps all.
    public static func search(_ chats: [Chat], _ query: String) -> [Chat] {
        let words = query.lowercased().split(whereSeparator: \.isWhitespace).map(String.init)
        if words.isEmpty { return chats }
        return chats.filter { chat in
            let text = ([chat.title] + chat.messages.map(\.text)).joined(separator: "\n").lowercased()
            return words.allSatisfy { text.contains($0) }
        }
    }

    /// Pinned chats first, then the rest by how long ago they were used. Empty groups are left out and
    /// every chat stays newest first inside its group.
    public static func group(_ chats: [Chat], now: Date = Date(), calendar: Calendar = .current) -> [ChatGroup] {
        let sorted = chats.sorted { $0.updated > $1.updated }
        var groups: [ChatGroup] = []
        let pins = sorted.filter(\.pinned)
        if !pins.isEmpty { groups.append(ChatGroup(label: pinned, chats: pins)) }
        let today0 = calendar.startOfDay(for: now)
        func label(_ chat: Chat) -> String {
            let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: chat.updated), to: today0).day ?? 0
            if days <= 0 { return today }
            if days == 1 { return yesterday }
            return days <= 7 ? week : older
        }
        let rest = sorted.filter { !$0.pinned }
        for name in [today, yesterday, week, older] {
            let inGroup = rest.filter { label($0) == name }
            if !inGroup.isEmpty { groups.append(ChatGroup(label: name, chats: inGroup)) }
        }
        return groups
    }
}
