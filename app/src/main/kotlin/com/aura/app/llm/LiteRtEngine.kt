package com.aura.app.llm

import com.aura.core.ModelChat
import com.aura.core.ModelEngine
import com.aura.core.ModelOutput
import com.aura.core.ProposedCall
import com.aura.core.Role
import com.aura.core.ToolSpec
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.random.Random

/** Model names for tools cannot safely contain dots, so they are mapped on the way in and out. */
private fun String.toModelName() = replace(".", "__")
private fun String.toToolName() = replace("__", ".")

/**
 * Closing native objects blocks while the model is still generating, so it happens on this one thread:
 * never the screen's, and in order, so a conversation is gone before its engine is.
 */
private val closer = Executors.newSingleThreadExecutor()

private class DeclaredTool(private val spec: ToolSpec) : OpenApiTool {
    override fun getToolDescriptionJsonString(): String {
        val properties = JSONObject()
        spec.params.forEach { properties.put(it.name, JSONObject().put("type", "string").put("description", it.description)) }
        return JSONObject()
            .put("name", spec.name.toModelName())
            .put("description", spec.description)
            .put(
                "parameters",
                JSONObject().put("type", "object").put("properties", properties)
                    .put("required", JSONArray(spec.params.filter { it.required }.map { it.name })),
            )
            .toString()
    }

    // Automatic tool calling is off. Reaching this would mean a tool ran without a policy check.
    override fun execute(paramsJsonString: String): String = error("AURA executes tools itself")
}

private class LiteRtChat(private val conversation: Conversation) : ModelChat {
    override fun send(userText: String): Flow<ModelOutput> = stream(Message.user(userText))

    override fun sendToolResults(results: List<Pair<String, String>>): Flow<ModelOutput> =
        stream(Message.tool(Contents.of(results.map { (name, text) -> Content.ToolResponse(name.toModelName(), text) })))

    private fun stream(message: Message): Flow<ModelOutput> = flow {
        val calls = mutableListOf<ProposedCall>()
        try {
            conversation.sendMessageStream(message).collect { chunk ->
                chunk.toolCalls.forEach { call ->
                    calls += ProposedCall(call.name.toToolName(), call.arguments.mapValues { it.value.toString() })
                }
                val text = chunk.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                if (text.isNotEmpty()) emit(ModelOutput.Text(text))
            }
        } catch (e: CancellationException) {
            // Without this the model keeps generating after the user pressed Stop.
            runCatching { conversation.cancelProcess() }
            throw e
        }
        if (calls.isNotEmpty()) emit(ModelOutput.ToolRequest(calls))
    }.flowOn(Dispatchers.IO)

    override fun close() {
        closer.execute {
            runCatching { conversation.cancelProcess() }
            runCatching { conversation.close() }
        }
    }
}

class LiteRtEngine(private val cacheDir: String, private val backend: Backend = Backend.CPU()) : ModelEngine {
    private var engine: Engine? = null

    override suspend fun load(modelPath: String) = withContext(Dispatchers.IO) {
        close()
        // Two models in memory at once can be more than the phone has.
        closer.submit {}.get()
        engine = Engine(EngineConfig(modelPath = modelPath, backend = backend, cacheDir = cacheDir)).also { it.initialize() }
    }

    override fun startChat(
        systemPrompt: String,
        tools: List<ToolSpec>,
        temperature: Float,
        history: List<com.aura.core.Message>,
    ): ModelChat {
        val config = ConversationConfig(
            systemInstruction = Contents.of(systemPrompt),
            initialMessages = history.map { if (it.role == Role.USER) Message.user(it.text) else Message.model(it.text) },
            tools = tools.map { tool(DeclaredTool(it)) },
            // A fresh seed each time, so asking again can give a different answer.
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature.toDouble(), seed = Random.nextInt(1, Int.MAX_VALUE)),
            automaticToolCalling = false,
        )
        return LiteRtChat(checkNotNull(engine) { "No model loaded" }.createConversation(config))
    }

    override fun close() {
        val old = engine ?: return
        engine = null
        closer.execute { runCatching { old.close() } }
    }
}
