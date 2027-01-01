package com.aura.app.mock

import com.aura.core.ModelChat
import com.aura.core.ModelOutput
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Stands in for a model in the demo build. It echoes the request and shows the reply formats. */
class ScriptedChat : ModelChat {
    override fun send(userText: String): Flow<ModelOutput> = flow {
        val reply = "You said: $userText\n\nThis is a **scripted** reply. A real model can also write:\n" +
            "- lists\n- `inline code`\n\n```\nprintln(\"hello\")\n```"
        reply.chunked(6).forEach {
            delay(120)
            emit(ModelOutput.Text(it))
        }
        // A request for a long story goes on slowly, one sentence every two seconds, for a few minutes. The pause leaves the screen
        // idle between sentences, so a UI test can still find the Stop button and press it while the reply is running.
        if (LONG_REQUEST in userText) {
            for (n in 1..LONG_SENTENCES) {
                delay(LONG_PAUSE_MS)
                emit(ModelOutput.Text(" Sentence $n of the story goes on and on."))
            }
        }
    }

    private companion object {
        const val LONG_REQUEST = "long story"
        const val LONG_SENTENCES = 90
        const val LONG_PAUSE_MS = 2_000L
    }

    override fun sendToolResults(results: List<Pair<String, String>>): Flow<ModelOutput> = flow { }

    override fun close() = Unit
}
