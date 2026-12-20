package com.aura.core

import java.io.File
import java.security.MessageDigest
import java.util.Base64
import kotlin.math.sqrt

/** Turns text into a vector. Implementations must run on the device. */
interface Embedder {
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
 * Nearest-neighbour search by brute force, which is enough for a few thousand passages. The cache file maps a hash of each
 * passage to its vector, so it holds no user text and only new or edited passages are embedded again.
 */
class SemanticIndex(private val cacheFile: File, private val embedder: Embedder) {
    suspend fun search(query: String, passages: List<Passage>, limit: Int = 5): List<Hit> {
        val known = load()
        val current = LinkedHashMap<String, FloatArray>()
        val vectors = passages.map { passage ->
            val text = "${passage.label}\n${passage.text}"
            val key = sha256(text)
            current.getOrPut(key) { known[key] ?: embedder.embed(text, query = false) }
        }
        if (current.keys != known.keys) save(current)
        val target = embedder.embed(query, query = true)
        return passages.indices.map { Hit(passages[it], cosine(target, vectors[it])) }.sortedByDescending { it.score }.take(limit)
    }

    private fun load(): Map<String, FloatArray> = if (!cacheFile.isFile) emptyMap() else runCatching {
        cacheFile.readLines().associate { line ->
            val (key, data) = line.split(' ', limit = 2)
            val buffer = java.nio.ByteBuffer.wrap(Base64.getDecoder().decode(data))
            key to FloatArray(buffer.remaining() / 4) { buffer.float }
        }
    }.getOrDefault(emptyMap())

    private fun save(vectors: Map<String, FloatArray>) {
        val temp = File(cacheFile.path + ".tmp")
        temp.writeText(vectors.entries.joinToString("") { (key, vector) ->
            val buffer = java.nio.ByteBuffer.allocate(vector.size * 4)
            vector.forEach { buffer.putFloat(it) }
            "$key ${Base64.getEncoder().encodeToString(buffer.array())}\n"
        })
        temp.renameTo(cacheFile)
    }

    private fun sha256(text: String) =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        return if (na == 0f || nb == 0f) 0f else dot / sqrt(na * nb)
    }
}
