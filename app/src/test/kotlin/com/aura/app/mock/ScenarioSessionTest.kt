package com.aura.app.mock

import com.aura.core.Policy
import com.aura.core.StepStatus
import com.aura.core.TaskStatus
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScenarioSessionTest {

    private fun TestScope.fixture(stepDelayMs: Long = 100L): Pair<MockStore, ScenarioSession> {
        // Not backgroundScope: advanceUntilIdle() does not drive work launched there.
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val store = MockStore(scope)
        return store to ScenarioSession(scope, store, stepDelayMs)
    }

    @Test
    fun readScenarioCompletesWithoutApproval() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture()

        session.send("Show my calendar")
        advanceUntilIdle()

        val state = session.state.value
        val task = state.tasks.single()
        assertEquals(TaskStatus.COMPLETED, task.status)
        assertNull(state.pendingApproval)
        assertTrue(task.steps.all { it.status == StepStatus.DONE })
        assertNotNull(task.finishedAtMs)
        assertNotNull(task.steps.single().durationMs)
        assertTrue(state.messages.last().text.endsWith(" (Simulated)"))
    }

    @Test
    fun createWaitsForApprovalThenCompletes() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture()

        session.send("Schedule a meeting")
        advanceUntilIdle()

        val pending = session.state.value.pendingApproval
        assertNotNull(pending)
        assertEquals("calendar.create_event", pending!!.call.tool)
        assertEquals(TaskStatus.AWAITING_APPROVAL, session.state.value.tasks.single().status)

        session.approve()
        advanceUntilIdle()

        val state = session.state.value
        assertEquals(TaskStatus.COMPLETED, state.tasks.single().status)
        assertEquals(StepStatus.DONE, state.tasks.single().steps[1].status)
        assertNull(state.pendingApproval)
    }

    @Test
    fun denyCancelsTaskAndDeniesStep() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture()

        session.send("Schedule a meeting")
        advanceUntilIdle()
        session.deny()
        advanceUntilIdle()

        val state = session.state.value
        val task = state.tasks.single()
        assertEquals(TaskStatus.CANCELLED, task.status)
        assertEquals(StepStatus.DENIED, task.steps[1].status)
        assertNull(task.steps[1].result)
        assertNull(state.pendingApproval)
        assertTrue(state.messages.last().text.contains("Nothing was changed"))
    }

    @Test
    fun deniedPolicyFailsWithoutRunningTool() = runTest(StandardTestDispatcher()) {
        val (store, session) = fixture()
        store.setPolicy(ToolCatalog.byName("calendar.create_event")!!, Policy.DENIED)

        session.send("Schedule a meeting")
        advanceUntilIdle()

        val state = session.state.value
        val task = state.tasks.single()
        assertEquals(TaskStatus.FAILED, task.status)
        assertEquals(StepStatus.DENIED, task.steps[1].status)
        assertNull(task.steps[1].result)
        assertNull(state.pendingApproval)
        assertTrue(state.messages.last().text.contains("Nothing was done"))
    }

    @Test
    fun prepareMessageYieldsHandedOffAndNeverClaimsSent() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture()

        session.send("Text Steven that I'm running late")
        advanceUntilIdle()
        session.approve()
        advanceUntilIdle()

        val state = session.state.value
        val task = state.tasks.single()
        assertEquals(TaskStatus.COMPLETED, task.status)
        assertTrue(task.steps[2].result is ToolResult.HandedOff)
        val answer = state.messages.last().text
        assertTrue(answer.contains("NOT booked"))
        assertFalse(answer.contains("I sent"))
        assertFalse(answer.contains("was sent"))
    }

    @Test
    fun cancelClearsPendingApproval() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture()

        session.send("Schedule a meeting")
        advanceUntilIdle()
        assertNotNull(session.state.value.pendingApproval)

        session.cancel()
        advanceUntilIdle()

        val state = session.state.value
        assertNull(state.pendingApproval)
        assertEquals(TaskStatus.CANCELLED, state.tasks.single().status)
    }

    @Test
    fun pauseBlocksProgressUntilResume() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture(stepDelayMs = 100L)

        session.send("Show my calendar")
        advanceTimeBy(50L)
        session.pause()
        advanceUntilIdle()

        val paused = session.state.value
        assertEquals(TaskStatus.PAUSED, paused.tasks.single().status)
        assertEquals(StepStatus.DONE, paused.tasks.single().steps.single().status)
        // The answer has not started streaming while paused.
        assertTrue(paused.messages.last().text.isEmpty())

        session.resume()
        advanceUntilIdle()

        val done = session.state.value
        assertEquals(TaskStatus.COMPLETED, done.tasks.single().status)
        assertTrue(done.messages.last().text.endsWith(" (Simulated)"))
    }

    @Test
    fun pauseDuringApprovalKeepsApprovalPendingUntilResume() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture()

        session.send("Schedule a meeting")
        advanceUntilIdle()
        session.pause()
        session.approve()
        advanceUntilIdle()

        // Approved, but no progress while paused.
        assertEquals(TaskStatus.PAUSED, session.state.value.tasks.single().status)
        assertEquals(StepStatus.AWAITING_APPROVAL, session.state.value.tasks.single().steps[1].status)

        session.resume()
        advanceUntilIdle()

        assertEquals(TaskStatus.COMPLETED, session.state.value.tasks.single().status)
    }

    @Test
    fun cancelWhileAnswerStreamsLeavesNothingStreaming() = runTest(StandardTestDispatcher()) {
        val (_, session) = fixture(stepDelayMs = 100L)

        session.send("Show my calendar")
        advanceTimeBy(150L)
        assertTrue(session.state.value.messages.any { it.streaming })
        session.cancel()
        advanceUntilIdle()

        assertFalse(session.state.value.messages.any { it.streaming })
    }
}
