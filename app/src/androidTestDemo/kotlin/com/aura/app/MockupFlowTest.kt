package com.aura.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

/**
 * Drives the mockup through its main journeys. State lives in the Application, so tests share it:
 * each one only asserts on text that its own request produces.
 */
@OptIn(ExperimentalTestApi::class)
class MockupFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun send(text: String) {
        ui.onNodeWithTag("chat_input").performTextInput(text)
        ui.onNodeWithTag("send_button").performClick()
    }

    private fun waitFor(text: String) =
        ui.waitUntilAtLeastOneExists(hasText(text, substring = true), timeoutMillis = 20_000)

    @Test fun everyTabOpens() {
        for ((tab, marker) in listOf(
            "History" to "Succeeded",
            "Memory" to "INDEXED SOURCES",
            "Models" to "Qwen",
            "Settings" to "Tool permissions",
            "Assistant" to "AURA",
        )) {
            ui.onNodeWithText(tab).performClick()
            waitFor(marker)
        }
    }

    @Test fun approvalIsRequiredBeforeAnEventIsCreated() {
        send("Schedule a meeting")
        ui.waitUntilAtLeastOneExists(hasTestTag("approve_button"), timeoutMillis = 20_000)
        ui.onNodeWithTag("approve_button").performClick()
        waitFor("after you approved it")
    }

    @Test fun denyingChangesNothing() {
        send("Call my manager")
        ui.waitUntilAtLeastOneExists(hasTestTag("deny_button"), timeoutMillis = 20_000)
        ui.onNodeWithTag("deny_button").performClick()
        waitFor("Nothing was changed")
    }

    @Test fun unsharedFolderFailsWithAWayForward() {
        send("Find the report I downloaded")
        waitFor("not shared with AURA")
    }

    @Test fun permissionsScreenOpensFromSettings() {
        ui.onNodeWithText("Settings").performClick()
        ui.onNodeWithText("Tool permissions").performClick()
        waitFor("Revoke all")
    }
}
