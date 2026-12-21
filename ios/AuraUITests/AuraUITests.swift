import XCTest

@MainActor
final class ScriptedFlowTests: XCTestCase {
    private var app: XCUIApplication!

    override func setUp() async throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["-scripted", "-reset"]
        app.launch()
    }

    private func send(_ text: String) {
        let field = app.descendants(matching: .any)["chat_input"].firstMatch
        field.tap()
        field.typeText(text)
        app.buttons["Send"].tap()
    }

    private func menu(_ item: String) {
        app.buttons["Menu"].tap()
        app.buttons[item].tap()
    }

    private func see(_ text: String, timeout: TimeInterval = 15) {
        let found = app.staticTexts.containing(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
        XCTAssertTrue(found.waitForExistence(timeout: timeout), "not shown: \(text)")
    }

    private func shot(_ name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    func testReplyNewChatReopenAndDelete() {
        send("hello there")
        see("No model is running.")
        XCTAssertTrue(app.buttons["Regenerate"].waitForExistence(timeout: 15))
        shot("chat")
        menu("New chat")
        see("What do you need?")
        menu("Chats")
        app.staticTexts["hello there"].tap()
        see("No model is running.")
        menu("Chats")
        app.buttons["Delete hello there"].tap()
        app.buttons["Delete"].firstMatch.tap()
        see("No chats yet.")
    }

    func testStopKeepsWhatWasWritten() {
        send("long one")
        see("This reply is")
        app.buttons["Stop"].tap()
        XCTAssertTrue(app.buttons["Send"].waitForExistence(timeout: 5))
        see("This reply is")
    }

    func testModelsAndSettings() {
        menu("Models")
        see("Gemma 4 E2B")
        see("Qwen 2.5 1.5B")
        shot("models")
        app.navigationBars.buttons.firstMatch.tap()
        menu("Settings")
        see("Only model downloads use the network.")
        shot("settings")
    }
}

/// Downloads a real model in the app and talks to it. Needs network; run with TEST_RUNNER_AURA_LIVE=1.
@MainActor
final class LiveModelTests: XCTestCase {
    func testDownloadThenChat() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.environment["AURA_LIVE"] == "1", "set TEST_RUNNER_AURA_LIVE=1")
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-reset"]
        app.launch()

        app.buttons["Choose a model"].tap()
        let get = app.buttons["get_smollm2-360m"]
        for _ in 0..<6 where !get.isHittable { app.swipeUp() }
        get.tap()
        XCTAssertTrue(app.buttons["remove_smollm2-360m"].waitForExistence(timeout: 600), "download did not finish")
        app.navigationBars.buttons.firstMatch.tap()

        let field = app.descendants(matching: .any)["chat_input"].firstMatch
        field.tap()
        field.typeText("What is 17 plus 25?")
        let send = app.buttons["Send"]
        let enabled = expectation(for: NSPredicate(format: "isEnabled == true"), evaluatedWith: send)
        wait(for: [enabled], timeout: 180)
        send.tap()
        XCTAssertTrue(app.buttons["Regenerate"].waitForExistence(timeout: 240), "no reply")
        let reply = XCTAttachment(screenshot: app.screenshot())
        reply.name = "live-reply"
        reply.lifetime = .keepAlways
        add(reply)
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label CONTAINS '42'")).firstMatch.exists)
    }
}
