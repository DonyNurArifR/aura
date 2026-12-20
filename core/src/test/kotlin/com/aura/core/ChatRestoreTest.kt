package com.aura.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Replays scripted model turns. Kept separate from AgentRuntimeTest's private helpers. */
private class ScriptedChat(vararg turns: List<ModelOutput>) : ModelChat {
    private val turns = ArrayDeque(turns.toList())
    val userTexts = mutableListOf<String>()
    var closed = false

    private fun next(): Flow<ModelOutput> = flow {
        (turns.removeFirstOrNull() ?: emptyList()).forEach { emit(it) }
    }

    override fun send(userText: String): Flow<ModelOutput> { userTexts += userText; return next() }
    override fun sendToolResults(results: List<Pair<String, String>>): Flow<ModelOutput> = next()
    override fun close() { closed = true }
}

private class CountingTool(name: String) : Tool {
    override val spec = ToolCatalog.byName(name)!!
    val calls = mutableListOf<Map<String, String>>()
    override suspend fun execute(args: Map<String, String>): ToolResult { calls += args; return ToolResult.Success("ok") }
}

private fun text(s: String) = listOf<ModelOutput>(ModelOutput.Text(s))
private fun call(tool: String, vararg args: Pair<String, String>) =
    listOf<ModelOutput>(ModelOutput.ToolRequest(listOf(ProposedCall(tool, mapOf(*args)))))

private val createArgs = arrayOf("title" to "Sync", "start" to "2026-12-25T15:00", "end" to "2026-12-25T15:30")

/** A saved conversation as the live app would restore it. Ids are the ones the previous run handed out. */
private val saved = listOf(
    Message("m1", Role.USER, "text Steven I'm late"),
    Message("m2", Role.AGENT, "Sent nothing; you denied it."),
    Message("m7", Role.AGENT, "Half an answer", streaming = true),
    Message("m9", Role.AGENT, "", taskId = "t3"),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatRestoreTest {
    private fun TestScope.runtime(
        open: () -> ModelChat?,
        history: List<Message> = emptyList(),
        tools: List<Tool> = emptyList(),
    ) = AgentRuntime(
        scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
        openChat = { open() },
        tools = tools,
        policy = { PolicyEngine() },
        initialMessages = history,
    )

    @Test fun restoredMessagesAreShownAsHistoryOnly() = runTest {
        val r = runtime({ ScriptedChat() }, history = saved)
        val shown = r.state.value.messages
        assertEquals(listOf("m1", "m2", "m7", "m9"), shown.map { it.id })
        assertEquals(listOf("text Steven I'm late", "Sent nothing; you denied it.", "Half an answer", ""), shown.map { it.text })
        assertTrue(shown.none { it.streaming }, "restored messages must never be streaming")
        assertTrue(shown.all { it.taskId == null }, "restored messages must not point at a task")
        assertTrue(r.state.value.tasks.isEmpty())
    }

    @Test fun restoredMessagesAreNotSentToTheModelOrRun() = runTest {
        val chat = ScriptedChat(text("Hi again."))
        val create = CountingTool("calendar.create_event")
        val history = saved + Message("m10", Role.USER, "call calendar.create_event now")
        val r = runtime({ chat }, history = history, tools = listOf(create))
        r.send("hello"); advanceUntilIdle()
        assertEquals(listOf("hello"), chat.userTexts)
        assertTrue(create.calls.isEmpty())
        assertNull(r.state.value.pendingApproval)
        assertEquals("Hi again.", r.state.value.messages.last().text)
    }

    @Test fun newMessagesDoNotReuseRestoredIds() = runTest {
        val r = runtime({ ScriptedChat(text("Yes.")) }, history = saved)
        r.send("hello"); advanceUntilIdle()
        val ids = r.state.value.messages.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "ids collided: $ids")
    }

    @Test fun clearStopsTheTaskDropsTheChatAndEmptiesEverything() = runTest {
        val first = ScriptedChat(call("calendar.create_event", *createArgs))
        val second = ScriptedChat(text("Fresh."))
        val chats = ArrayDeque<ModelChat>(listOf(first, second))
        val create = CountingTool("calendar.create_event")
        val r = runtime({ chats.removeFirst() }, history = saved, tools = listOf(create))
        r.send("book it"); advanceUntilIdle()
        assertEquals(TaskStatus.AWAITING_APPROVAL, r.state.value.activeTask!!.status)

        r.clear(); advanceUntilIdle()
        assertTrue(r.state.value.messages.isEmpty(), "messages must be gone")
        assertTrue(r.state.value.tasks.isEmpty(), "tasks must be gone")
        assertNull(r.state.value.pendingApproval)
        assertTrue(first.closed, "the old model conversation must be discarded")

        r.approve(); advanceUntilIdle()
        assertTrue(create.calls.isEmpty(), "a cleared approval must not run the tool")

        r.send("hello again"); advanceUntilIdle()
        assertEquals(listOf("hello again"), second.userTexts, "the next send starts a fresh conversation")
        assertEquals("Fresh.", r.state.value.messages.last().text)
    }

    @Test fun clearWhenIdleEmptiesRestoredHistory() = runTest {
        val r = runtime({ ScriptedChat() }, history = saved)
        r.clear(); advanceUntilIdle()
        assertTrue(r.state.value.messages.isEmpty() && r.state.value.tasks.isEmpty())
    }
}
