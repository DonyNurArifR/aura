package com.aura.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest

/** Turns text into a vector. Implementations must run on the device. */
interface Embedder {
    /** Names the model that makes the vectors. Vectors from different models cannot be compared, so a change empties the index. */
    val modelId: String get() = ""

    /**
     * Matches scoring below this are dropped: a nearest-neighbour search always returns something, even for a question the
     * passages say nothing about. Scores differ between models, so each embedder sets its own. 0 keeps everything.
     */
    val minScore: Float get() = 0f

    suspend fun embed(text: String, query: Boolean): FloatArray
}

data class Passage(val id: String, val label: String, val text: String)

data class Hit(val passage: Passage, val score: Float)

/** Splits long text so each piece fits the embedding model; neighbours overlap so a sentence is not cut in two. */
fun chunk(text: String, size: Int = 1000, overlap: Int = 100): List<String> {
    if (text.length <= size) return listOf(text)
    val parts = ArrayList<String>()
    var start = 0
    while (true) {
        parts += text.substring(start, minOf(start + size, text.length))
        if (start + size >= text.length) return parts
        start += size - overlap
    }
}

/**
 * Search by meaning over a list of passages. It embeds only passages that are new or changed, keeps their vectors in a
 * [VectorStore], and asks the store for the nearest ones. Nothing here knows how the store keeps or finds vectors, so the
 * store can be swapped (see [VectorStore]).
 *
 * The store holds no user text: its keys are hashes of passage ids and each entry carries a hash of the passage text.
 */
class SemanticIndex(private val store: VectorStore, private val embedder: Embedder) {
    /** The brute-force store that keeps its vectors in [cacheFile]. */
    constructor(cacheFile: File, embedder: Embedder) : this(FileVectorStore(cacheFile), embedder)

    private val lock = Mutex()

    /** Brings the store in line with [passages]: embeds new or edited ones, drops the ones that are gone. */
    suspend fun sync(passages: List<Passage>) = lock.withLock { syncLocked(passages) }

    suspend fun search(query: String, passages: List<Passage>, limit: Int = 5): List<Hit> = lock.withLock {
        val keys = syncLocked(passages)
        val byKey = passages.indices.associateBy { keys[it] }
        val target = embedder.embed(query, query = true)
        // A passage that is no longer in the list can never be returned, even if the store still has it.
        store.nearest(target, limit).filter { it.score >= embedder.minScore }
            .mapNotNull { match -> byKey[match.key]?.let { Hit(passages[it], match.score) } }
    }

    /** Empties the index, for example when the user clears their data. */
    suspend fun clear() = lock.withLock { store.clear() }

    private suspend fun syncLocked(passages: List<Passage>): List<String> {
        if (store.version() != embedder.modelId) {
            store.clear()
            store.setVersion(embedder.modelId)
        }
        val known = store.hashes()
        val keys = passages.map { sha256(it.id) }
        val wanted = LinkedHashMap<String, String>()
        val fresh = ArrayList<VectorEntry>()
        val made = HashMap<String, FloatArray>()
        passages.forEachIndexed { i, passage ->
            val text = "${passage.label}\n${passage.text}"
            val hash = sha256(text)
            wanted[keys[i]] = hash
            if (known[keys[i]] != hash) {
                // Two passages with the same text share one embedding.
                val vector = made.getOrPut(hash) { embedder.embed(text, query = false) }
                fresh += VectorEntry(keys[i], hash, vector)
            }
        }
        val gone = known.keys - wanted.keys
        if (gone.isNotEmpty()) store.remove(gone)
        if (fresh.isNotEmpty()) store.put(fresh)
        return keys
    }

    private fun sha256(text: String) =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
