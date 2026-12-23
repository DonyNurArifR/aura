package com.aura.app.tools

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aura.core.Tool
import com.aura.core.ToolResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The checks that need no clock app: bad values are refused before anything opens, and nothing opens from the background. */
@RunWith(AndroidJUnit4::class)
class ClockToolsDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun tool(name: String, foreground: Boolean = true): Tool = clockTools(context) { foreground }.first { it.spec.name == name }
    private fun Tool.run(args: Map<String, String>): ToolResult = runBlocking { execute(args) }

    @Test fun alarmRefusesValuesOutOfRange() {
        for ((h, m) in listOf("24" to "0", "-1" to "0", "abc" to "0", "6" to "60", "6" to "-5", "" to "0", "6" to "")) {
            val result = tool("alarm.set").run(mapOf("hour" to h, "minute" to m))
            assertTrue("hour=$h minute=$m should be refused, was $result", result is ToolResult.Failure)
        }
    }

    @Test fun timerRefusesValuesOutOfRange() {
        for (s in listOf("0", "-1", "86401", "ten", "", "1e3")) {
            val result = tool("timer.set").run(mapOf("seconds" to s))
            assertTrue("seconds=$s should be refused, was $result", result is ToolResult.Failure)
        }
    }

    @Test fun nothingOpensFromTheBackground() {
        val alarm = tool("alarm.set", foreground = false).run(mapOf("hour" to "6", "minute" to "30"))
        assertTrue("was $alarm", alarm is ToolResult.Failure && alarm.retryable)
        val timer = tool("timer.set", foreground = false).run(mapOf("seconds" to "60"))
        assertTrue("was $timer", timer is ToolResult.Failure && timer.retryable)
    }

    @Test fun messageApprovalShowsTheNumberAndTheExactWords() {
        val message = commsTools(context) { true }.first { it.spec.name == "messaging.prepare_message" }
        val text = runBlocking { message.describe(mapOf("recipient" to "+10005550123", "body" to "see you at 5\nreally", "app" to "sms")) }
        assertTrue("was $text", text != null && text.startsWith("To: ") && "+10005550123" in text)
        assertTrue("was $text", "Message: see you at 5 really" in text!!)
        assertEquals(1, text.lines().count { it.startsWith("Message: ") })
    }
}
