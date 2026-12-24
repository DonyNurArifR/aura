package com.aura.app.llm

import com.aura.core.Embedder
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Turns text into vectors with an on-device embedding model. The engine is created on first use, not in the
 * constructor, because loading a model is slow. Calls run on the IO dispatcher, never the main thread.
 */
class LiteRtEmbedder(
    private val modelPath: String,
    private val cacheDir: String,
    override val modelId: String = "",
    override val minScore: Float = 0f,
) : Embedder, AutoCloseable {
    private val lock = Any()
    private var engine: EmbeddingEngine? = null
    private var closed = false

    override suspend fun embed(text: String, query: Boolean): FloatArray = withContext(Dispatchers.IO) {
        // EmbeddingGemma expects a task prefix; queries and documents use different ones.
        val prompt = if (query) "task: search result | query: $text" else "title: none | text: $text"
        loaded().computeEmbedding(listOf(InputData.Text(prompt)), EmbeddingOptions(normalize = true)).embedding
    }

    private fun loaded(): EmbeddingEngine = synchronized(lock) {
        check(!closed) { "Embedding model was removed" }
        engine ?: EmbeddingEngine(EmbeddingEngineConfig(modelPath = modelPath, backend = Backend.CPU(), cacheDir = cacheDir))
            .also { it.initialize(); engine = it }
    }

    override fun close() = synchronized(lock) {
        closed = true
        engine?.close()
        engine = null
    }
}
