import Foundation
import Testing
@testable import AuraCore

private final class Replies: ModelChat, @unchecked Sendable {
    func send(_ text: String) -> AsyncThrowingStream<String, Error> {
        AsyncThrowingStream { c in c.yield("re: " + text); c.finish() }
    }
    func close() {}
}

@MainActor
private func settled(_ session: ChatSession) async {
    for _ in 0..<500 where session.working { try? await Task.sleep(for: .milliseconds(2)) }
}

private var utc: Calendar { var c = Calendar(identifier: .gregorian); c.timeZone = TimeZone(identifier: "UTC")!; return c }

private func chat(_ title: String, daysAgo: Int, hour: Int = 9, pinned: Bool = false, text: String = "hello", now: Date) -> Chat {
    let day = utc.date(byAdding: .day, value: -daysAgo, to: utc.startOfDay(for: now))!
    return Chat(title: title, updated: utc.date(byAdding: .hour, value: hour, to: day)!, messages: [Message(.user, text)], pinned: pinned)
}

@Suite @MainActor struct ChatListTests {
    let now = utc.date(from: DateComponents(year: 2026, month: 12, day: 23, hour: 15))!

    @Test func groupsByHowLongAgoWithPinnedFirstAndNoEmptyGroups() {
        let chats = [
            chat("old", daysAgo: 30, now: now), chat("week", daysAgo: 7, now: now), chat("yesterday", daysAgo: 1, now: now),
            chat("today early", daysAgo: 0, hour: 8, now: now), chat("today late", daysAgo: 0, hour: 14, now: now),
            chat("pinned old", daysAgo: 90, pinned: true, now: now),
        ]
        let groups = ChatList.group(chats, now: now, calendar: utc)
        #expect(groups.map(\.label) == ["Pinned", "Today", "Yesterday", "Previous 7 days", "Older"])
        #expect(groups[1].chats.map(\.title) == ["today late", "today early"])
        #expect(groups[3].chats.map(\.title) == ["week"])
        #expect(ChatList.group([], now: now, calendar: utc).isEmpty)
    }

    @Test func searchMatchesTitleOrMessagesAndEveryWord() {
        let chats = [chat("Dinner ideas", daysAgo: 0, text: "pasta with garlic", now: now), chat("Taxes", daysAgo: 0, text: "form 1040", now: now)]
        #expect(ChatList.search(chats, "GARLIC").map(\.title) == ["Dinner ideas"])
        #expect(ChatList.search(chats, "tax 1040").map(\.title) == ["Taxes"])
        #expect(ChatList.search(chats, "garlic 1040").isEmpty)
        #expect(ChatList.search(chats, "  ").count == 2)
    }

    @Test func renamePinAndExportSurviveNewMessagesAndARestart() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        let session = ChatSession()
        session.openChat = { _ in Replies() }
        let repository = ChatRepository(session: session, file: file)
        session.send("apples")
        await settled(session)
        let id = try #require(repository.currentID)
        repository.rename(id, to: "  Fruit \n plans ")
        repository.pin(id, true)
        session.send("more")
        await settled(session)

        let chat = try #require(repository.chats.first)
        #expect(chat.title == "Fruit plans" && chat.pinned)
        let reopened = ChatRepository(session: ChatSession(), file: file).chats.first
        #expect(reopened?.title == "Fruit plans" && reopened?.pinned == true && reopened?.renamed == true)

        repository.rename(id, to: "   ")
        #expect(repository.chats.first?.title == "Fruit plans")
        #expect(repository.export(id)?.hasPrefix("Fruit plans\n\nYou:\napples\n\nAURA:\nre: apples") == true)
        #expect(repository.export(UUID()) == nil)
    }

    @Test func anOldFileWithoutTheNewFieldsStillLoads() throws {
        let id = UUID()
        let json = """
        [{"id":"\(id.uuidString)","title":"old","updated":0,"messages":[{"id":"\(UUID().uuidString)","role":"user","text":"hi","notice":false,"streaming":false}]}]
        """
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        try json.write(to: file, atomically: true, encoding: .utf8)
        let chat = try #require(ChatRepository(session: ChatSession(), file: file).chats.first)
        #expect(chat.title == "old" && !chat.pinned && !chat.renamed)
    }

    @Test func editingAMessageDropsEverythingAfterItAndAnswersTheNewText() async throws {
        let session = ChatSession()
        session.openChat = { _ in Replies() }
        for text in ["one", "two", "three"] { session.send(text); await settled(session) }
        let second = try #require(session.messages.first { $0.text == "two" })
        session.edit(second.id, to: "deux")
        await settled(session)
        #expect(session.messages.map(\.text) == ["one", "re: one", "deux", "re: deux"])

        let before = session.messages.map(\.text)
        session.edit(try #require(session.messages.last).id, to: "x")
        session.edit(try #require(session.messages.first).id, to: "  ")
        session.edit(UUID(), to: "x")
        #expect(session.messages.map(\.text) == before)
    }

    @Test func aTemporaryChatIsNeverSavedAndIsGoneWhenLeft() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        let session = ChatSession()
        session.openChat = { _ in Replies() }
        let repository = ChatRepository(session: session, file: file)
        session.send("kept"); await settled(session)
        repository.startTemporary()
        #expect(repository.temporary && session.messages.isEmpty)
        session.send("secret"); await settled(session)
        #expect(repository.chats.map(\.title) == ["kept"])
        #expect(ChatRepository(session: ChatSession(), file: file).chats.map(\.title) == ["kept"])

        repository.newChat()
        #expect(!repository.temporary && session.messages.isEmpty)
        repository.open(try #require(repository.chats.first).id)
        #expect(session.messages.map(\.text) == ["kept", "re: kept"])
        #expect(!repository.chats.contains { $0.messages.contains { $0.text.contains("secret") } })
    }

    @Test func exportAllJoinsEveryChat() async throws {
        let session = ChatSession()
        session.openChat = { _ in Replies() }
        let repository = ChatRepository(session: session, file: nil)
        #expect(repository.exportAll() == nil)
        session.send("apples"); await settled(session)
        repository.newChat()
        session.send("pears"); await settled(session)
        let all = try #require(repository.exportAll())
        #expect(all.hasPrefix("pears") && all.contains("\n\n---\n\n") && all.contains("apples"))
    }
}
