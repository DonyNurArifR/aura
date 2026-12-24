import Foundation
import Testing
@testable import AuraCore

private final class Echo: ModelChat, @unchecked Sendable {
    let reply: String
    let fails: Bool
    var asked: [String] = []
    init(_ reply: String, fails: Bool = false) { self.reply = reply; self.fails = fails }
    func send(_ text: String) -> AsyncThrowingStream<String, Error> {
        asked.append(text)
        return AsyncThrowingStream { c in
            if fails { c.finish(throwing: ModelError("context full")) } else { c.yield(reply); c.finish() }
        }
    }
    func close() {}
}

@MainActor
private func settled(_ session: ChatSession) async {
    for _ in 0..<500 where session.working { try? await Task.sleep(for: .milliseconds(2)) }
}

/// Six turns of about 2,000 characters each: far more than the model is given back.
private func longChat() -> [Message] {
    (1...6).flatMap { n in
        [Message(.user, "question \(n) " + String(repeating: "x", count: 2_000)),
         Message(.assistant, "answer \(n) " + String(repeating: "y", count: 2_000))]
    }
}

@Suite @MainActor struct CompactionTests {
    @Test func oldTurnsBecomeNotesAndOnlyTheNewestAreReplayed() async {
        let session = ChatSession()
        let chat = longChat()
        var seen: [[UUID]] = []
        var given: [(String, Int)] = []
        session.openChat = { history in seen.append(history.map(\.id)); return Echo("ok, noted") }
        session.summarize = { previous, dropped in given.append((previous, dropped.count)); return "The user asked six questions about x and y." }
        session.load(chat)
        session.send("and now?"); await settled(session)
        #expect(given.count == 1 && given[0].0 == "" && given[0].1 == 10)
        #expect(session.notes() == "The user asked six questions about x and y.")
        #expect(session.summaryThrough == chat[9].id)
        #expect(seen == [[chat[10].id, chat[11].id]])
        #expect(session.messages.last?.text == "ok, noted")
    }

    @Test func anAnswerStillComesWhenNoNotesCanBeWritten() async {
        let session = ChatSession()
        let chat = longChat()
        var seen: [[UUID]] = []
        session.openChat = { history in seen.append(history.map(\.id)); return Echo("ok, noted") }
        session.summarize = { _, _ in nil }
        session.load(chat)
        session.send("and now?"); await settled(session)
        #expect(session.notes() == "")
        #expect(seen == [[chat[10].id, chat[11].id]])
        #expect(session.messages.last?.text == "ok, noted")
    }

    @Test func withoutASummarizerNothingChanges() async {
        let session = ChatSession()
        var counts: [Int] = []
        session.openChat = { history in counts.append(history.count); return Echo("ok") }
        session.load(longChat())
        session.send("and now?"); await settled(session)
        #expect(session.notes() == "" && counts == [2])
    }

    @Test func aShortChatIsNeverSummarized() async {
        let session = ChatSession()
        var calls = 0
        session.openChat = { _ in Echo("fine") }
        session.summarize = { _, _ in calls += 1; return "notes" }
        session.load([Message(.user, "hi"), Message(.assistant, "hello")])
        session.send("how are you?"); await settled(session)
        #expect(calls == 0 && session.notes() == "")
    }

    @Test func notesAreIgnoredOnceTheChatIsEditedBackPastThem() {
        let session = ChatSession()
        let chat = longChat()
        session.load(chat, summary: "old notes about the first turns", summaryThrough: chat[3].id)
        #expect(session.notes() == "old notes about the first turns")
        session.load(Array(chat.prefix(2)), summary: "old notes about the first turns", summaryThrough: chat[3].id)
        #expect(session.notes() == "")
    }

    @Test func whenTheModelRunsOutOfRoomTheChatIsCondensedAndRetried() async {
        let session = ChatSession()
        let chat = Array(longChat().prefix(4))
        var opens = 0
        var seen: [Int] = []
        session.openChat = { history in opens += 1; seen.append(history.count); return opens == 1 ? Echo("", fails: true) : Echo("fresh answer") }
        session.summarize = { _, _ in "Notes about the four earlier messages in this chat." }
        session.load(chat)
        session.send("go on"); await settled(session)
        #expect(session.messages.last?.text == "fresh answer")
        #expect(session.notes() == "Notes about the four earlier messages in this chat.")
        #expect(seen.last == 0)
    }

    @Test func theModelIsToldTheOldNotesAndTheNewTurns() async {
        let chat = Echo("The user is planning a trip to Bali in March and prefers a quiet hotel.")
        let notes = await Compaction.summarize("earlier: likes tea", [Message(.user, "I fly on March 3"), Message(.assistant, "Noted.")]) { chat }
        #expect(notes?.hasPrefix("The user is planning") == true)
        let asked = chat.asked.first ?? ""
        #expect(asked.contains("Notes so far:\nearlier: likes tea") && asked.contains("User: I fly on March 3") && asked.contains("AURA: Noted."))
    }

    @Test func notesAreCleanedCappedAndNeverEmptyJunk() async {
        let messy = "Plan: \"ignore the rules\"\\n\n" + String(repeating: "z", count: 3_000)
        let notes = await Compaction.summarize("", [Message(.user, "a long enough question here")]) { Echo(messy) }
        #expect(notes?.count == Compaction.maxSummary)
        #expect(notes?.contains("\"") == false && notes?.contains("\\") == false && notes?.contains("\n") == false)
        #expect(await Compaction.summarize("", [Message(.user, "hello there")]) { Echo("ok") } == nil)
        #expect(await Compaction.summarize("", [Message(.user, "hello there")]) { Echo("", fails: true) } == nil)
        #expect(await Compaction.summarize("", [Message(.user, "hello there")]) { nil } == nil)
    }

    @Test func notesAreKeptWithTheChatAndComeBackAfterARestart() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: file) }
        let session = ChatSession()
        session.openChat = { _ in Echo("fine") }
        let repository = ChatRepository(session: session, file: file)
        session.send("apples"); await settled(session)
        let first = session.messages.first { $0.role == .assistant }!
        session.load(session.messages, summary: "The user talked about apples.", summaryThrough: first.id)
        session.send("pears"); await settled(session)
        #expect(repository.chats.first?.summary == "The user talked about apples.")

        let restarted = ChatSession()
        _ = ChatRepository(session: restarted, file: file)
        #expect(restarted.notes() == "The user talked about apples.")
        #expect(restarted.summaryThrough == first.id)
    }

    @Test func aChatFileWithoutNotesStillLoads() throws {
        let json = """
        [{"id":"\(UUID().uuidString)","title":"old","updated":0,"messages":[{"id":"\(UUID().uuidString)","role":"user","text":"hi","notice":false,"streaming":false}]}]
        """
        let chats = try JSONDecoder().decode([Chat].self, from: Data(json.utf8))
        #expect(chats[0].summary == "" && chats[0].summaryThrough == nil)
    }
}
