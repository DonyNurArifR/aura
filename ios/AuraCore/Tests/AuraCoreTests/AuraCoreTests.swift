import CryptoKit
import Foundation
import XCTest
@testable import AuraCore

private func temporaryDirectory() -> URL {
    let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
    try! FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
    return url
}

/// Replies with fixed pieces, or fails, or never finishes.
private final class FakeChat: ModelChat, @unchecked Sendable {
    let chunks: [String]
    let fails: Bool
    let hangs: Bool
    private(set) var closed = false

    init(_ chunks: [String], fails: Bool = false, hangs: Bool = false) {
        self.chunks = chunks; self.fails = fails; self.hangs = hangs
    }

    func send(_ text: String) -> AsyncThrowingStream<String, Error> {
        AsyncThrowingStream { continuation in
            chunks.forEach { continuation.yield($0) }
            if fails { continuation.finish(throwing: ModelError("context full")) } else if !hangs { continuation.finish() }
        }
    }

    func close() { closed = true }
}

@MainActor
private func eventually(_ condition: () -> Bool, file: StaticString = #filePath, line: UInt = #line) async {
    for _ in 0..<500 where !condition() { try? await Task.sleep(for: .milliseconds(2)) }
    XCTAssertTrue(condition(), "timed out", file: file, line: line)
}

@MainActor
final class ChatSessionTests: XCTestCase {
    func testReplyStreamsAndLaterModelChatsGetEarlierPairs() async {
        let session = ChatSession()
        var histories: [[String]] = []
        session.openChat = { history in histories.append(history.map(\.text)); return FakeChat(["Hel", "lo"]) }
        session.send("  hi ")
        await eventually { !session.working }
        XCTAssertEqual(session.messages.map(\.text), ["hi", "Hello"])

        session.load(session.messages)
        session.send("again")
        await eventually { !session.working }
        XCTAssertEqual(histories, [[], ["hi", "Hello"]])
    }

    func testStopKeepsThePartialReplyAndClosesTheModelChat() async {
        let session = ChatSession()
        let chat = FakeChat(["half"], hangs: true)
        session.openChat = { _ in chat }
        session.send("tell me")
        await eventually { session.messages.count == 2 }
        session.cancel()
        XCTAssertFalse(session.working)
        XCTAssertEqual(session.messages.last?.text, "half")
        XCTAssertEqual(session.messages.last?.streaming, false)
        XCTAssertTrue(chat.closed)
    }

    func testStopBeforeAnyTextSaysSoAndIsNotHistory() async {
        let session = ChatSession()
        session.openChat = { _ in FakeChat([], hangs: true) }
        session.send("tell me")
        session.cancel()
        XCTAssertEqual(session.messages.last?.text, "Stopped.")
        session.send("next")
        XCTAssertEqual(session.history(), [])
    }

    func testAFailureWithHistoryRetriesOnceWithoutIt() async {
        let session = ChatSession()
        session.load([Message(.user, "a"), Message(.assistant, "b")])
        var opened: [Int] = []
        session.openChat = { history in opened.append(history.count); return FakeChat(["ok"], fails: history.count > 0) }
        session.send("c")
        await eventually { !session.working }
        XCTAssertEqual(opened, [2, 0])
        XCTAssertEqual(session.messages.map(\.text), ["a", "b", "c", "ok"])
    }

    func testAFailureAloneIsReported() async {
        let session = ChatSession()
        session.openChat = { _ in FakeChat([], fails: true) }
        session.send("c")
        await eventually { !session.working }
        XCTAssertEqual(session.messages.last?.text, "Model error: context full")
        XCTAssertEqual(session.messages.last?.notice, true)
    }

    func testNoModelAndRegenerate() async {
        let session = ChatSession()
        session.send("q")
        XCTAssertEqual(session.messages.last?.notice, true)
        session.openChat = { _ in FakeChat(["answer"]) }
        session.regenerate()
        await eventually { !session.working }
        XCTAssertEqual(session.messages.map(\.text), ["q", "answer"])
    }

    func testHistoryKeepsTheNewestPairsThatFit() {
        let session = ChatSession()
        let long = String(repeating: "x", count: 4_000)
        session.load([Message(.user, "old"), Message(.assistant, long), Message(.user, "new"), Message(.assistant, long), Message(.user, "now")])
        XCTAssertEqual(session.history().first?.text, "new")
        XCTAssertEqual(session.history().count, 2)
    }
}

@MainActor
final class ChatRepositoryTests: XCTestCase {
    func testChatsSurviveARestartAndCanBeDeleted() async {
        let file = temporaryDirectory().appendingPathComponent("chats.json")
        let repository = ChatRepository(session: ChatSession(), file: file)
        repository.session.openChat = { _ in FakeChat(["reply"]) }
        repository.session.send("first  question\nhere")
        await eventually { !repository.session.working }
        repository.newChat()
        repository.session.send("second")
        await eventually { !repository.session.working }

        let restarted = ChatRepository(session: ChatSession(), file: file)
        XCTAssertEqual(restarted.chats.map(\.title), ["second", "first question here"])
        XCTAssertEqual(restarted.session.messages.map(\.text), ["second", "reply"])
        restarted.open(restarted.chats[1].id)
        XCTAssertEqual(restarted.session.messages.first?.text, "first  question\nhere")
        restarted.delete(restarted.chats[1].id)
        XCTAssertEqual(restarted.session.messages, [])
        restarted.deleteAll()
        XCTAssertEqual(ChatRepository(session: ChatSession(), file: file).chats, [])
    }

    func testLeavingAChatMidReplyKeepsThePartial() async {
        let repository = ChatRepository(session: ChatSession(), file: nil)
        repository.session.openChat = { _ in FakeChat(["half"], hangs: true) }
        repository.session.send("q")
        await eventually { repository.session.messages.count == 2 }
        repository.newChat()
        XCTAssertEqual(repository.chats.first?.messages.map(\.text), ["q", "half"])
        XCTAssertEqual(repository.session.messages, [])
    }

    func testAnUnreadableFileIsSetAside() throws {
        let file = temporaryDirectory().appendingPathComponent("chats.json")
        try Data("not json".utf8).write(to: file)
        XCTAssertEqual(ChatRepository(session: ChatSession(), file: file).chats, [])
        XCTAssertTrue(FileManager.default.fileExists(atPath: file.appendingPathExtension("unreadable").path))
    }
}

final class ModelTests: XCTestCase {
    private func entry(_ bytes: Data) -> ModelEntry {
        let sha = SHA256.hash(data: bytes).map { String(format: "%02x", $0) }.joined()
        return ModelEntry(id: "t", name: "t", family: "t", repo: "r", commit: "c", file: "t.litertlm",
                          size: Int64(bytes.count), sha256: sha, ramGB: 1, license: "x", note: "")
    }

    func testOnlyTheRightBytesAreInstalled() throws {
        let store = ModelStore(directory: temporaryDirectory())
        let good = Data("right bytes".utf8)
        let model = entry(good)

        try Data("right".utf8).write(to: store.partURL(model))
        XCTAssertThrowsError(try store.finish(model))
        XCTAssertTrue(FileManager.default.fileExists(atPath: store.partURL(model).path), "kept to resume")

        try Data("wrong bytes".utf8).write(to: store.partURL(model))
        XCTAssertThrowsError(try store.finish(model))
        XCTAssertFalse(FileManager.default.fileExists(atPath: store.partURL(model).path))

        try good.write(to: store.partURL(model))
        try store.finish(model)
        XCTAssertTrue(store.isInstalled(model))
        store.remove(model)
        XCTAssertFalse(store.isInstalled(model))
    }

    func testASwappedFileFailsTheCheckAndIsRemoved() throws {
        let store = ModelStore(directory: temporaryDirectory())
        let good = Data("right bytes".utf8)
        let model = entry(good)
        try good.write(to: store.partURL(model))
        try store.finish(model)
        XCTAssertTrue(store.check(model))
        // Same length, different content.
        try Data("wrong bytes".utf8).write(to: store.url(model))
        XCTAssertFalse(store.check(model))
        XCTAssertFalse(store.isInstalled(model))
    }

    func testImportChecksTheHeaderAndTheName() throws {
        let source = temporaryDirectory()
        let models = temporaryDirectory()
        let imports = ImportedModels(modelsDirectory: models)
        func file(_ name: String, _ content: String) throws -> URL {
            let url = source.appendingPathComponent(name)
            try Data(content.utf8).write(to: url)
            return url
        }
        XCTAssertThrowsError(try imports.add(file("a.gguf", "LITERTLM.")))
        XCTAssertThrowsError(try imports.add(file("b.litertlm", "GGUF....")))
        XCTAssertEqual(imports.entries(), [])

        let added = try imports.add(file("My (model).litertlm", "LITERTLM body"))
        XCTAssertEqual(added.id, "import:My _model_")
        XCTAssertEqual(imports.entries(), [added])
        XCTAssertTrue(ModelStore(directory: models).isInstalled(added))
        XCTAssertNil(added.url)
        XCTAssertThrowsError(try imports.add(file("My (model).litertlm", "LITERTLM body")))
    }

    func testReasoningIsHiddenEvenWhenTheTagIsSplit() async throws {
        func shown(_ chunks: [String]) async throws -> String {
            var out = ""
            for try await piece in HiddenThinking(FakeChat(chunks)).send("q") { out += piece }
            return out
        }
        let split = try await shown(["Let me add", " them.</th", "ink>\n\n", "42", " it is."])
        XCTAssertEqual(split, "42 it is.")
        let unfinished = try await shown(["Still ", "working"])
        XCTAssertEqual(unfinished, "")
    }

    func testMarkdownBlocks() {
        XCTAssertEqual(
            parseMarkdown("# Title\ntext\nmore\n\n- one\n  2) two\n```\ncode"),
            [.heading(level: 1, text: "Title"), .paragraph("text\nmore"), .item(marker: "\u{2022}", depth: 0, text: "one"),
             .item(marker: "2.", depth: 1, text: "two"), .code("code")]
        )
    }

    func testQuotesRulesTablesAndCodeLanguage() {
        XCTAssertEqual(
            parseMarkdown("> wise\n> words\n\n---\n\n| A | B |\n|---|:-:|\n| 1 | 2 |\nafter\n```swift\nlet a = 1\n```"),
            [.quote("wise\nwords"), .rule, .table(header: ["A", "B"], rows: [["1", "2"]]), .paragraph("after"),
             .code("let a = 1", language: "swift")]
        )
        XCTAssertEqual(parseMarkdown("a | b\nc"), [.paragraph("a | b\nc")])
    }
}

/// The two apps must offer the same files, verified the same way.
final class CatalogTests: XCTestCase {
    func testEveryModelMatchesTheAndroidCatalog() throws {
        let kotlin = URL(fileURLWithPath: #filePath)
            .appendingPathComponent("../../../../../core/src/main/kotlin/com/aura/core/ModelCatalog.kt").standardized
        let source = try String(contentsOf: kotlin, encoding: .utf8).replacingOccurrences(of: "_", with: "")
        XCTAssertEqual(ModelCatalog.entries.count, 10)
        for entry in ModelCatalog.entries {
            for value in [entry.repo, entry.commit, entry.sha256, String(entry.size)] {
                XCTAssertTrue(source.contains(value.replacingOccurrences(of: "_", with: "")), "\(entry.id): \(value)")
            }
        }
    }
}
