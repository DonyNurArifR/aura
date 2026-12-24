package com.aura.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatTitleTest {
    private class Reply(val text: String, val fail: Boolean = false) : ModelChat {
        var asked = ""
        var closed = false
        override fun send(userText: String): Flow<ModelOutput> = flow {
            asked = userText
            if (fail) error("boom")
            emit(ModelOutput.Text(text))
        }
        override fun sendToolResults(results: List<Pair<String, String>>): Flow<ModelOutput> = flow {}
        override fun close() { closed = true }
    }

    @Test fun cleanStripsQuotesPrefixAndPunctuation() {
        assertEquals("Trip to Bali", ChatTitle.clean("\"Trip to Bali.\""))
        assertEquals("Trip to Bali", ChatTitle.clean("Title: **Trip to Bali**"))
        assertEquals("Trip to Bali", ChatTitle.clean("\n\nTrip to Bali\nThis conversation is about a trip."))
    }

    @Test fun cleanRejectsEmptyAndCapsLongTitles() {
        assertNull(ChatTitle.clean("   "))
        assertNull(ChatTitle.clean("\"\""))
        assertTrue(ChatTitle.clean("word ".repeat(40))!!.length <= ChatTitle.MAX + 1)
    }

    @Test fun generateAsksWithTheExchangeAndClosesTheChat() = runTest {
        val chat = Reply("\"Cat care\"")
        val title = ChatTitle.generate("My cat is sick", "I am sorry to hear that.") { chat }
        assertEquals("Cat care", title)
        assertTrue("My cat is sick" in chat.asked && "I am sorry" in chat.asked)
        assertTrue(chat.closed)
    }

    @Test fun generateReturnsNullWithoutAModelOrOnFailure() = runTest {
        assertNull(ChatTitle.generate("hi", "hello") { null })
        assertNull(ChatTitle.generate("hi", "hello") { Reply("x", fail = true) })
        assertNull(ChatTitle.generate("", "hello") { Reply("Hello") })
    }
}
