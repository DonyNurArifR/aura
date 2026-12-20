package com.aura.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val END = "</think>"

/** For reasoning models: passes on only what follows the reasoning. A reply that never closes it shows nothing. */
class HiddenThinking(private val chat: ModelChat) : ModelChat by chat {
    override fun send(userText: String) = chat.send(userText).answerOnly()
    override fun sendToolResults(results: List<Pair<String, String>>) = chat.sendToolResults(results).answerOnly()

    private fun Flow<ModelOutput>.answerOnly(): Flow<ModelOutput> = flow {
        val thought = StringBuilder()
        var thinking = true
        var started = false
        collect { output ->
            if (output !is ModelOutput.Text) {
                emit(output)
                return@collect
            }
            var text = output.chunk
            if (thinking) {
                thought.append(text)
                val end = thought.indexOf(END)
                if (end < 0) return@collect
                thinking = false
                text = thought.substring(end + END.length)
            }
            // Drop the blank lines between the reasoning and the answer.
            if (!started) text = text.trimStart()
            if (text.isNotEmpty()) {
                started = true
                emit(ModelOutput.Text(text))
            }
        }
    }
}
