package com.aura.core

import kotlinx.coroutines.flow.Flow

/** A tool the model asks for. It is a proposal: nothing has run. */
data class ProposedCall(val tool: String, val args: Map<String, String>)

sealed interface ModelOutput {
    data class Text(val chunk: String) : ModelOutput
    data class ToolRequest(val calls: List<ProposedCall>) : ModelOutput
}

/** One model conversation. Implementations must never execute tools themselves. */
interface ModelChat : AutoCloseable {
    fun send(userText: String): Flow<ModelOutput>
    /** Returns what each proposed tool produced, as (tool name, result text). */
    fun sendToolResults(results: List<Pair<String, String>>): Flow<ModelOutput>
}

interface ModelEngine : AutoCloseable {
    /** Slow (seconds). Call off the main thread. */
    suspend fun load(modelPath: String)
    fun startChat(
        systemPrompt: String,
        tools: List<ToolSpec>,
        temperature: Float = 0.4f,
        /** Earlier exchanges of this chat, alternating user and reply. */
        history: List<com.aura.core.Message> = emptyList(),
    ): ModelChat
}
