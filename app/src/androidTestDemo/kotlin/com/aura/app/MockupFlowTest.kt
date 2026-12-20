package com.aura.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Drives the demo through the chat journeys. State lives in the Application, so each test starts clean. */
@OptIn(ExperimentalTestApi::class)
class MockupFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Before fun startEmpty() {
        ui.runOnUiThread { (ui.activity.application as AuraApp).repository.deleteAll() }
    }

    private fun send(text: String) {
        ui.onNodeWithTag("chat_input").performTextInput(text)
        ui.onNodeWithTag("send_button").performClick()
    }

    private fun waitFor(text: String) = ui.waitUntilAtLeastOneExists(hasText(text, substring = true), timeoutMillis = 20_000)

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
        menu("Chats")
        ui.onNodeWithText("apples").performClick()
        waitFor("You said: apples")
    }

    @Test fun aChatIsDeletedOnlyAfterConfirming() {
        send("apples")
        waitFor("Regenerate")
        menu("Chats")
        ui.onNodeWithContentDescription("Delete apples").performClick()
        waitFor("cannot be undone")
        ui.onNodeWithText("Delete").performClick()
        waitFor("No chats yet")
    }

    @Test fun modelsAndSettingsOpen() {
        menu("Models")
        waitFor("Gemma 4 E2B")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Settings").performClick()
        waitFor("Use GPU")
    }
}
