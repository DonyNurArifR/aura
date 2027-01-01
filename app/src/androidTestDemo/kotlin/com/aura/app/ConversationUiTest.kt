package com.aura.app

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.aura.app.ui.components.LocalPlatform
import com.aura.app.ui.components.Platform
import com.aura.app.ui.screens.ChatScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Conversation mode on the real chat screen, with a pretend microphone and voice. */
@OptIn(ExperimentalTestApi::class)
class ConversationUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Before fun startEmpty() {
        // Through the Application, not ui.activity, which can already be recreated on a busy emulator.
        val app = ApplicationProvider.getApplicationContext<AuraApp>()
        ui.runOnUiThread { app.repository.deleteAll() }
    }

    @Test fun oneTapListensAnswersSpeaksAndEndsOnSilence() {
        val app = ui.activity.application as AuraApp
        val heard = ArrayDeque<String?>(listOf("apples", null))
        val spoken = mutableListOf<String>()
        var listens = 0
        ui.runOnUiThread {
            ui.activity.setContent {
                CompositionLocalProvider(
                    LocalPlatform provides Platform(
                        hearOnce = { listens++; heard.removeFirstOrNull() },
                        speakAndWait = { spoken += it },
                    ),
                ) { ChatScreen(app.repository, app.store, onMenu = null, onModels = {}) }
            }
        }
        ui.onNodeWithContentDescription("Start a conversation").performClick()
        ui.waitUntil(20_000) { spoken.isNotEmpty() }
        assertTrue(spoken.single().contains("You said: apples"))
        // The second listen heard nothing, so the conversation ended and the Talk button is back.
        ui.waitUntilAtLeastOneExists(hasContentDescription("Start a conversation"), timeoutMillis = 10_000)
        assertEquals(2, listens)
        assertEquals(1, spoken.size)
        ui.onNodeWithContentDescription("Start a conversation").assertExists()
    }

    @Test fun stopEndsItAndNothingIsHeardAfterwards() {
        val app = ui.activity.application as AuraApp
        var listens = 0
        ui.runOnUiThread {
            ui.activity.setContent {
                CompositionLocalProvider(
                    LocalPlatform provides Platform(
                        hearOnce = { listens++; kotlinx.coroutines.awaitCancellation() },
                        speakAndWait = {},
                    ),
                ) { ChatScreen(app.repository, app.store, onMenu = null, onModels = {}) }
            }
        }
        ui.onNodeWithContentDescription("Start a conversation").performClick()
        ui.waitUntilAtLeastOneExists(hasText("Conversation on", substring = true), timeoutMillis = 5_000)
        ui.onNode(hasText("Stop")).performClick()
        ui.waitUntilAtLeastOneExists(hasContentDescription("Start a conversation"), timeoutMillis = 5_000)
        assertEquals(1, listens)
    }
}
