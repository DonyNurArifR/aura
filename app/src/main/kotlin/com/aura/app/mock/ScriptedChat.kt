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
    }

    override fun sendToolResults(results: List<Pair<String, String>>): Flow<ModelOutput> = flow { }

    override fun close() = Unit
}
