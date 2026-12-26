package com.aura.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationTest {
    private val log = mutableListOf<String>()

    private fun conversation(
        heard: List<String?>,
        reply: (String) -> String? = { "re: $it" },
        active: () -> Boolean = { true },
        maxTurns: Int = 20,
    ): Conversation {
        val queue = ArrayDeque(heard)
        return Conversation(
            active = active,
            hear = { log += "hear"; queue.removeFirstOrNull() },
            ask = { log += "ask:$it"; reply(it) },
            speak = { log += "speak:$it" },
            maxTurns = maxTurns,
        )
    }

    @Test fun listensSendsSpeaksAndListensAgainUntilNothingIsHeard() = runBlocking {
        val c = conversation(listOf("hi", "and then", null))
        assertEquals(Conversation.End.SILENCE, c.run())
        assertEquals(listOf("hear", "ask:hi", "speak:re: hi", "hear", "ask:and then", "speak:re: and then", "hear"), log)
        assertEquals(2, c.turns)
    }

    @Test fun silenceEndsItAtOnceAndNothingIsSent() = runBlocking {
        assertEquals(Conversation.End.SILENCE, conversation(listOf(null)).run())
        assertEquals(listOf("hear"), log)
    }

    @Test fun blankTextCountsAsSilence() = runBlocking {
        assertEquals(Conversation.End.SILENCE, conversation(listOf("   ")).run())
        assertEquals(listOf("hear"), log)
    }

    @Test fun noReplyToReadAloudEndsItWithoutListeningAgain() = runBlocking {
        val c = conversation(listOf("delete my notes", "never reached"), reply = { null })
        assertEquals(Conversation.End.NEEDS_YOU, c.run())
        assertEquals(listOf("hear", "ask:delete my notes"), log)
    }

    @Test fun aBlankReplyIsNotSpoken() = runBlocking {
        assertEquals(Conversation.End.NEEDS_YOU, conversation(listOf("hi"), reply = { "  " }).run())
        assertEquals(listOf("hear", "ask:hi"), log)
    }

    @Test fun stopsAfterTheTurnLimit() = runBlocking {
        val c = conversation(List(10) { "q$it" }, maxTurns = 3)
        assertEquals(Conversation.End.TURN_LIMIT, c.run())
        assertEquals(3, c.turns)
        assertEquals(3, log.count { it.startsWith("ask") })
        assertEquals(3, log.count { it == "hear" })
    }

    @Test fun doesNotListenAgainOnceNotActive() = runBlocking {
        var on = true
        val c = Conversation(
            active = { on },
            hear = { log += "hear"; "x" },
            ask = { on = false; "reply" },
            speak = { log += "speak" },
        )
        assertEquals(Conversation.End.LEFT, c.run())
        assertEquals(listOf("hear", "speak"), log)
    }

    @Test fun neverStartsWhenAlreadyInactive() = runBlocking {
        assertEquals(Conversation.End.LEFT, conversation(listOf("hi"), active = { false }).run())
        assertEquals(emptyList(), log)
    }

    @Test fun cancellingStopsItWherever() {
        val c = Conversation(active = { true }, hear = { throw CancellationException("stopped") }, ask = { "r" }, speak = {})
        assertFailsWith<CancellationException> { runBlocking { c.run() } }
    }

    private fun TestScope.runtime(hasModel: Boolean = true): AgentRuntime = AgentRuntime(
        scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
        openChat = {
            if (!hasModel) null else object : ModelChat {
                override fun send(userText: String) = flow<ModelOutput> { emit(ModelOutput.Text("you said: $userText")) }
                override fun sendToolResults(results: List<Pair<String, String>>) = send("")
                override fun close() = Unit
            }
        },
        tools = emptyList(), policy = { PolicyEngine(emptyMap()) },
    )

    @Test fun askAndReadReturnsTheFinishedReply() = runTest {
        assertEquals("you said: hello", runtime().askAndRead("hello"))
    }

    @Test fun askAndReadReturnsNullWhenNoModelIsLoaded() = runTest {
        assertEquals(null, runtime(hasModel = false).askAndRead("hello"))
    }

    @Test fun askAndReadReturnsNullWhileAnActionWaitsForApproval() = runTest {
        val waiting = SessionState(pendingApproval = ApprovalRequest("t1", "s1", ToolCall("c1", "notes.delete", emptyMap()), SideEffect.DELETE, "Delete a note"))
        val session = object : AgentSession {
            override val state = MutableStateFlow(SessionState())
            override fun send(text: String) { state.value = waiting }
            override fun approve() = Unit
            override fun deny() = Unit
            override fun pause() = Unit
            override fun resume() = Unit
            override fun cancel() = Unit
        }
        assertEquals(null, session.askAndRead("delete my note"))
    }
}
