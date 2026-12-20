package com.aura.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ChatOverflowTest {
    /** Answers [turns] messages, then fails like a conversation whose context is full. */
    private class LimitedChat(private var turns: Int) : ModelChat {
        override fun send(userText: String): Flow<ModelOutput> = flow {
            check(turns-- > 0) { "input too long" }
            emit(ModelOutput.Text("answer to $userText"))
        }

        override fun sendToolResults(results: List<Pair<String, String>>) = send("results")
        override fun close() = Unit
    }

    @Test fun fullConversationIsReplacedAndTheRequestRetried() = runTest {
        var opened = 0
        val runtime = AgentRuntime(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            openChat = { opened++; LimitedChat(1) },
            tools = emptyList(), policy = { PolicyEngine(emptyMap()) },
        )
        runtime.send("one"); advanceUntilIdle()
        runtime.send("two"); advanceUntilIdle()
        assertEquals("answer to two", runtime.state.value.messages.last().text)
        assertEquals(2, opened)
    }

    @Test fun aFreshConversationThatFailsIsNotRetried() = runTest {
        var opened = 0
        val runtime = AgentRuntime(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            openChat = { opened++; LimitedChat(0) },
            tools = emptyList(), policy = { PolicyEngine(emptyMap()) },
        )
        runtime.send("one"); advanceUntilIdle()
        assertEquals(TaskStatus.FAILED, runtime.state.value.tasks.single().status)
        assertEquals(1, opened)
    }
}
