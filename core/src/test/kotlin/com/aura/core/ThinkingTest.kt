package com.aura.core

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ThinkingTest {
    private suspend fun shown(vararg chunks: String): String {
        val model = object : ModelChat {
            override fun send(userText: String) = chunks.map { ModelOutput.Text(it) as ModelOutput }.asFlow()
            override fun sendToolResults(results: List<Pair<String, String>>) = send("")
            override fun close() = Unit
        }
        return HiddenThinking(model).send("q").toList().joinToString("") { (it as ModelOutput.Text).chunk }
    }

    @Test fun onlyTheAnswerIsShownEvenWhenTheTagIsSplit() = runTest {
        assertEquals("42 it is.", shown("Let me add", " them.</th", "ink>\n\n", "42", " it is."))
        assertEquals("yes", shown("<think>hm</think>yes"))
    }

    @Test fun unfinishedReasoningShowsNothing() = runTest {
        assertEquals("", shown("Still ", "working"))
    }
}
