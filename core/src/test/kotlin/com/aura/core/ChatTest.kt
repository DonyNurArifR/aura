package com.aura.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plain chat with no tools: what the model is told, stopping and regenerating. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatTest {
    private val seeds = mutableListOf<List<String>>()
    private var replies = 0
    private var hang = false
    private var fail: (List<Message>) -> Boolean = { false }

    private fun TestScope.runtime(initial: List<Message> = emptyList()): AgentRuntime {
        lateinit var runtime: AgentRuntime
        runtime = AgentRuntime(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            openChat = {
                val history = runtime.history()
                seeds += history.map { it.text }
                val broken = fail(history)
                object : ModelChat {
                    override fun send(userText: String) = flow<ModelOutput> {
                        check(!broken) { "input too long" }
                        emit(ModelOutput.Text("reply ${++replies}"))
                        if (hang) awaitCancellation()
                    }
                    override fun sendToolResults(results: List<Pair<String, String>>) = send("")
                    override fun close() = Unit
                }
            },
            tools = emptyList(), policy = { PolicyEngine(emptyMap()) },
            initialMessages = initial,
        )
        return runtime
    }

    private fun AgentRuntime.texts() = state.value.messages.map { it.text }

    @Test fun aReopenedChatSeedsTheModelWithItsEarlierExchanges() = runTest {
        val runtime = runtime()
        runtime.load(
            listOf(
                Message("m1", Role.USER, "hi"), Message("m2", Role.AGENT, "hello"),
                Message("m3", Role.USER, "broken"), Message("m4", Role.AGENT, "Model error", notice = true),
            ),
        )
        runtime.send("again"); advanceUntilIdle()
        assertEquals(listOf("hi", "hello"), seeds.single())
        assertEquals("m5", runtime.state.value.messages.first { it.text == "again" }.id)
    }

    @Test fun historyKeepsOnlyWhatFits() = runTest {
        val long = "x".repeat(4_000)
        val runtime = runtime()
        runtime.load(
            listOf(
                Message("m1", Role.USER, "old"), Message("m2", Role.AGENT, long),
                Message("m3", Role.USER, "new"), Message("m4", Role.AGENT, long),
            ),
        )
        runtime.send("q"); advanceUntilIdle()
        assertEquals(listOf("new", long), seeds.single())
    }

    @Test fun historyThatDoesNotFitIsDroppedAndTheRequestRetried() = runTest {
        fail = { it.isNotEmpty() }
        val runtime = runtime(listOf(Message("m1", Role.USER, "hi"), Message("m2", Role.AGENT, "hello")))
        runtime.send("q"); advanceUntilIdle()
        assertEquals("reply 1", runtime.texts().last())
        assertEquals(listOf(listOf("hi", "hello"), emptyList()), seeds)
    }

    @Test fun stoppingKeepsTheWordsAlreadyWritten() = runTest {
        hang = true
        val runtime = runtime()
        runtime.send("q"); advanceUntilIdle()
        runtime.cancel()
        assertEquals(listOf("q", "reply 1"), runtime.texts())
        assertTrue(runtime.state.value.messages.none { it.streaming || it.notice })
    }

    @Test fun regenerateReplacesTheLastReply() = runTest {
        val runtime = runtime()
        runtime.send("one"); advanceUntilIdle()
        runtime.send("two"); advanceUntilIdle()
        runtime.regenerate(); advanceUntilIdle()
        assertEquals(listOf("one", "reply 1", "two", "reply 3"), runtime.texts())
        assertEquals(listOf("one", "reply 1"), seeds.last())
    }

    @Test fun editingAMessageDropsEverythingAfterItAndAnswersTheNewText() = runTest {
        val runtime = runtime()
        runtime.send("one"); advanceUntilIdle()
        runtime.send("two"); advanceUntilIdle()
        runtime.send("three"); advanceUntilIdle()
        val second = runtime.state.value.messages.first { it.text == "two" }
        runtime.edit(second.id, "deux"); advanceUntilIdle()
        assertEquals(listOf("one", "reply 1", "deux", "reply 4"), runtime.texts())
        assertEquals(listOf("one", "reply 1"), seeds.last())
    }

    @Test fun editIgnoresRepliesBlankTextAndUnknownIds() = runTest {
        val runtime = runtime()
        runtime.send("one"); advanceUntilIdle()
        val before = runtime.texts()
        runtime.edit(runtime.state.value.messages.last().id, "x"); advanceUntilIdle()
        runtime.edit(runtime.state.value.messages.first().id, "  "); advanceUntilIdle()
        runtime.edit("nope", "x"); advanceUntilIdle()
        assertEquals(before, runtime.texts())
    }
}
