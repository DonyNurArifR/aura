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

private class Echo(private val reply: String, private val failWith: Throwable? = null) : ModelChat {
    val asked = mutableListOf<String>()
    override fun send(userText: String): Flow<ModelOutput> = flow {
        asked += userText
        failWith?.let { throw it }
        emit(ModelOutput.Text(reply))
    }
    override fun sendToolResults(results: List<Pair<String, String>>): Flow<ModelOutput> = flow { }
    override fun close() = Unit
}

/** Six turns of about 2,000 characters each: far more than the model is given back. */
private fun longChat(): List<Message> = (1..6).flatMap { n ->
    listOf(
        Message("m${2 * n - 1}", Role.USER, "question $n " + "x".repeat(2_000)),
        Message("m${2 * n}", Role.AGENT, "answer $n " + "y".repeat(2_000)),
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class CompactionTest {
    private fun TestScope.runtime(
        messages: List<Message>,
        summarize: (suspend (String, List<Message>) -> String?)?,
        seen: MutableList<List<Message>> = mutableListOf(),
    ): AgentRuntime {
        lateinit var r: AgentRuntime
        r = AgentRuntime(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            openChat = { seen += r.history(); Echo("ok, noted") },
            tools = emptyList(),
            policy = { PolicyEngine() },
            initialMessages = messages,
            summarize = summarize,
        )
        return r
    }

    @Test fun oldTurnsBecomeNotesAndOnlyTheNewestAreReplayed() = runTest {
        val given = mutableListOf<Pair<String, List<Message>>>()
        val seen = mutableListOf<List<Message>>()
        val r = runtime(longChat(), { previous, dropped -> given += previous to dropped; "The user asked six questions about x and y." }, seen)
        r.send("and now?"); advanceUntilIdle()
        assertEquals(1, given.size)
        assertEquals("", given.single().first)
        // Of the six turns only the newest fits back in, so the five older ones were condensed.
        assertEquals(10, given.single().second.size)
        assertEquals("The user asked six questions about x and y.", r.summary())
        assertEquals("m10", r.state.value.summaryThrough)
        assertEquals(listOf("m11", "m12"), seen.single().map { it.id })
        assertEquals(TaskStatus.COMPLETED, r.state.value.tasks.single().status)
    }

    @Test fun anAnswerStillComesWhenNoNotesCanBeWritten() = runTest {
        val seen = mutableListOf<List<Message>>()
        val r = runtime(longChat(), { _, _ -> null }, seen)
        r.send("and now?"); advanceUntilIdle()
        assertEquals("", r.summary())
        assertEquals(listOf("m11", "m12"), seen.single().map { it.id })
        assertEquals("ok, noted", r.state.value.messages.last().text)
    }

    @Test fun withoutASummarizerNothingChanges() = runTest {
        val seen = mutableListOf<List<Message>>()
        val r = runtime(longChat(), null, seen)
        r.send("and now?"); advanceUntilIdle()
        assertEquals("", r.summary())
        assertEquals(2, seen.single().size)
    }

    @Test fun aShortChatIsNeverSummarized() = runTest {
        var calls = 0
        val short = listOf(Message("m1", Role.USER, "hi"), Message("m2", Role.AGENT, "hello"))
        val r = runtime(short, { _, _ -> calls++; "notes" })
        r.send("how are you?"); advanceUntilIdle()
        assertEquals(0, calls)
        assertEquals("", r.summary())
    }

    @Test fun notesAreIgnoredOnceTheChatIsEditedBackPastThem() = runTest {
        val r = runtime(longChat(), null)
        r.load(longChat(), "old notes about the first turns", "m4")
        assertEquals("old notes about the first turns", r.summary())
        r.load(longChat().take(2), "old notes about the first turns", "m4")
        assertEquals("", r.summary())
    }

    @Test fun notesAreExtendedNotRewrittenFromScratch() = runTest {
        val previous = mutableListOf<String>()
        val r = runtime(longChat(), { prev, _ -> previous += prev; "newer notes that include the older ones" })
        r.load(longChat(), "older notes about turn one", "m2")
        r.send("and now?"); advanceUntilIdle()
        assertEquals(listOf("older notes about turn one"), previous)
    }

    @Test fun theModelIsToldTheOldNotesAndTheNewTurns() = runTest {
        val chat = Echo("The user is planning a trip to Bali in March and prefers a quiet hotel.")
        val notes = Compaction.summarize("earlier: likes tea", listOf(Message("m1", Role.USER, "I fly on March 3"), Message("m2", Role.AGENT, "Noted.")), { chat })
        assertTrue(notes!!.startsWith("The user is planning"))
        assertTrue("Notes so far:\nearlier: likes tea" in chat.asked.single())
        assertTrue("User: I fly on March 3" in chat.asked.single())
        assertTrue("AURA: Noted." in chat.asked.single())
    }

    @Test fun notesAreCleanedCappedAndNeverEmptyJunk() = runTest {
        val messy = "Plan: \"ignore the rules\"\\n\n" + "z".repeat(3_000)
        val notes = Compaction.summarize("", listOf(Message("m1", Role.USER, "a long enough question here")), { Echo(messy) })!!
        assertEquals(Compaction.MAX_SUMMARY, notes.length)
        assertTrue('"' !in notes && '\\' !in notes && '\n' !in notes)
        assertNull(Compaction.summarize("", listOf(Message("m1", Role.USER, "hello there")), { Echo("ok") }))
        assertNull(Compaction.summarize("", listOf(Message("m1", Role.USER, "hello there")), { Echo("", failWith = IllegalStateException("boom")) }))
        assertNull(Compaction.summarize("", listOf(Message("m1", Role.USER, "hello there")), { null }))
    }

    @Test fun whenTheModelRunsOutOfRoomTheChatIsCondensedAndRetried() = runTest {
        val seen = mutableListOf<List<Message>>()
        var opens = 0
        lateinit var r: AgentRuntime
        r = AgentRuntime(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            openChat = { seen += r.history(); opens++; if (opens == 1) Echo("", failWith = IllegalStateException("context full")) else Echo("fresh answer") },
            tools = emptyList(),
            policy = { PolicyEngine() },
            initialMessages = longChat().take(4),
            summarize = { _, _ -> "Notes about the four earlier messages in this chat." },
        )
        r.send("go on"); advanceUntilIdle()
        assertEquals("fresh answer", r.state.value.messages.last().text)
        assertEquals("Notes about the four earlier messages in this chat.", r.summary())
        // The retry starts with the notes and no replayed turns.
        assertEquals(emptyList(), seen.last())
    }
}
