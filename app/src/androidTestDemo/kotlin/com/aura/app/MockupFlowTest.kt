package com.aura.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Drives the demo through the chat journeys. State lives in the Application, so each test starts clean. */
@OptIn(ExperimentalTestApi::class)
class MockupFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Before fun startEmpty() {
        // Reset through the Application, not through ui.activity: the activity can be recreated while the emulator is busy,
        // and reading it then fails with "Activity has been destroyed already" before the test has started.
        val app = ApplicationProvider.getApplicationContext<AuraApp>()
        ui.runOnUiThread { app.repository.deleteAll() }
        awaitChatScreen()
    }

    /**
     * Waits until the chat screen is really on screen. On a busy emulator the activity can still be starting, or be recreated, when
     * the test begins, and Compose then fails at once with "No compose hierarchies found" instead of waiting. This waits for the
     * condition (the input field exists), not for a fixed time.
     */
    private fun awaitChatScreen() = ui.waitUntil(timeoutMillis = 30_000) {
        try { ui.onAllNodes(hasTestTag("chat_input")).fetchSemanticsNodes().isNotEmpty() } catch (_: IllegalStateException) { false }
    }

    private fun send(text: String) {
        ui.onNodeWithTag("chat_input").performTextInput(text)
        // The send button stays disabled until the chat is ready (the sample model is still being set up on a busy emulator). A click
        // on a disabled button does nothing, and the test then waited for a reply that was never asked for. Wait for it to be enabled.
        ui.waitUntilAtLeastOneExists(hasTestTag("send_button") and isEnabled(), timeoutMillis = 20_000)
        ui.onNodeWithTag("send_button").performClick()
    }

    private fun waitFor(text: String) = ui.waitUntilAtLeastOneExists(hasText(text, substring = true) or hasContentDescription(text), timeoutMillis = 20_000)

    private fun menu(item: String) {
        ui.onNodeWithContentDescription("Menu").performClick()
        ui.onNodeWithText(item).performClick()
    }


    @Test fun aMessageGetsAFormattedReply() {
        send("apples")
        waitFor("You said: apples")
        waitFor("println")
        waitFor("Regenerate")
        ui.onNodeWithText("Copy code").assertExists()
    }

    @Test fun stopEndsAReply() {
        send("a long story")
        ui.waitUntilAtLeastOneExists(hasTestTag("stop_button"), timeoutMillis = 5_000)
        ui.onNodeWithTag("stop_button").performClick()
        ui.waitUntilAtLeastOneExists(hasTestTag("send_button"), timeoutMillis = 5_000)
    }

    @Test fun aNewChatKeepsTheOldOne() {
        send("apples")
        waitFor("Regenerate")
        menu("New chat")
        waitFor("What do you need?")
        ui.onNodeWithContentDescription("Menu").performClick()
        ui.onNodeWithText("apples").performClick()
        waitFor("You said: apples")
    }

    @Test fun aChatCanBeRenamedAndFound() {
        send("apples")
        waitFor("Regenerate")
        ui.onNodeWithContentDescription("Menu").performClick()
        ui.onNodeWithContentDescription("More options for apples").performClick()
        ui.onNodeWithText("Rename").performClick()
        ui.onNodeWithText("Name").performTextReplacement("Fruit plans")
        ui.onNodeWithText("Save").performClick()
        waitFor("Fruit plans")
        ui.onNodeWithText("Search chats").performTextInput("fruit")
        ui.onAllNodesWithText("Fruit plans").onFirst().assertExists()
    }

    @Test fun anEditedMessageReplacesTheOldReply() {
        send("apples")
        waitFor("Regenerate")
        ui.onNodeWithContentDescription("Edit").performClick()
        ui.onNodeWithTag("chat_input").performTextReplacement("pears")
        ui.onNodeWithTag("send_button").performClick()
        waitFor("You said: pears")
        ui.onNodeWithText("You said: apples").assertDoesNotExist()
    }

    @Test fun aChatIsDeletedOnlyAfterConfirming() {
        send("apples")
        waitFor("Regenerate")
        ui.onNodeWithContentDescription("Menu").performClick()
        ui.onNodeWithContentDescription("More options for apples").performClick()
        ui.onNodeWithText("Delete").performClick()
        waitFor("cannot be undone")
        ui.onAllNodesWithText("Delete").onLast().performClick()
        waitFor("No chats yet")
    }

    @Test fun modelsAndSettingsOpen() {
        menu("Models")
        waitFor("Gemma 4 E2B")
        ui.onNodeWithContentDescription("Back").performClick()
        menu("Settings")
        waitFor("Use GPU")
    }

    @Test fun aTemporaryChatIsNotKept() {
        menu("Temporary chat")
        waitFor("not saved")
        send("secret")
        waitFor("Regenerate")
        ui.onNodeWithContentDescription("New chat").performClick()
        waitFor("What do you need?")
        ui.onNodeWithContentDescription("Menu").performClick()
        ui.onNodeWithText("No chats yet.").assertExists()
    }

    @Test fun personalizeSavesTheNameAndStyle() {
        menu("Settings")
        ui.onNodeWithText("Personalize").performClick()
        ui.onNodeWithText("What should AURA call you?").performTextInput("Sam")
        ui.onNodeWithText("How should AURA reply?").performTextInput("Short answers.")
        ui.onNodeWithText("Save").performClick()
        ui.waitUntilAtLeastOneExists(hasText("Clear"), timeoutMillis = 5_000)
    }

    @Test fun theThemeAndTextSizeCanBeChosen() {
        menu("Settings")
        waitFor("Appearance")
        ui.onNodeWithText("Dark").performClick()
        ui.onNodeWithText("Larger").performClick()
        ui.onNodeWithText("System").performClick()
        ui.onNodeWithText("Default").performClick()
        waitFor("Text size")
    }
}
