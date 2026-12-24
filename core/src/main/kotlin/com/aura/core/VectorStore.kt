package com.aura.core

import java.io.File
import java.nio.ByteBuffer
import java.util.Base64
import kotlin.math.sqrt

/** One stored vector. [key] is opaque to the store; [hash] says which text the vector was made from. */
class VectorEntry(val key: String, val hash: String, val vector: FloatArray)

class VectorMatch(val key: String, val score: Float)

/**
 * Where [SemanticIndex] keeps vectors and how it finds the nearest ones. This is the one place a different vector
 * database plugs in: implement it, pass `VectorStoreChecks` (`core/src/contract`), as [FileVectorStore] does, and pass it to
 * [SemanticIndex].
 *
 * Rules for every implementation:
 * - It runs on the device and makes no network calls.
 * - It stores only keys, hashes, vectors and the version tag it is given. Never passage text, labels or file paths:
 *   the caller keeps the text, so removing a note cannot leave its words behind in the index.
 * - [nearest] returns best first. Scores are inner products, which equal cosine similarity because every vector is unit length
 *   (the embedder normalises). A store holds one vector size; after [clear] the size may change.
 * - Writes are all or nothing: after a crash the store holds the old data or the new data, never half.
 * - It is safe to call from one coroutine at a time; [SemanticIndex] takes care of that.
 */
interface VectorStore {
    /** What the store holds now: key to the text hash it was made from. */
    suspend fun hashes(): Map<String, String>

    /** Adds entries, replacing any with the same key. */
    suspend fun put(entries: List<VectorEntry>)

    suspend fun remove(keys: Collection<String>)

    suspend fun nearest(vector: FloatArray, limit: Int): List<VectorMatch>

    /** Removes every entry. The version tag is kept. */
    suspend fun clear()

    /** Names what made the vectors (the embedding model). Empty when never set. */
    suspend fun version(): String

    suspend fun setVersion(version: String)
}

/**
 * Brute force over vectors held in memory and saved to one file, which is enough for a few thousand passages.
 * One line per entry: `key hash base64-vector`. The first line is `#version`. A file it cannot read counts as empty.
 */
class FileVectorStore(private val file: File) : VectorStore {
    private var entries: LinkedHashMap<String, VectorEntry>? = null
    private var tag = ""

    private fun loaded(): LinkedHashMap<String, VectorEntry> = entries ?: LinkedHashMap<String, VectorEntry>().also { map ->
        entries = map
        if (!file.isFile) return@also
        runCatching {
            for (line in file.readLines()) {
                if (line.startsWith("#")) { tag = line.drop(1); continue }
                val parts = line.split(' ')
                if (parts.size != 3) continue
                val buffer = ByteBuffer.wrap(Base64.getDecoder().decode(parts[2]))
                map[parts[0]] = VectorEntry(parts[0], parts[1], FloatArray(buffer.remaining() / 4) { buffer.float })
            }
        }.onFailure { map.clear(); tag = "" }
    }

    private fun save() {
        val temp = File(file.path + ".tmp")
        temp.writeText("#$tag\n" + loaded().values.joinToString("") { e ->
            val buffer = ByteBuffer.allocate(e.vector.size * 4)
            e.vector.forEach { buffer.putFloat(it) }
            "${e.key} ${e.hash} ${Base64.getEncoder().encodeToString(buffer.array())}\n"
        })
        check(temp.renameTo(file) || (file.delete() && temp.renameTo(file))) { "Could not save the index" }
    }

    override suspend fun hashes(): Map<String, String> = loaded().mapValues { it.value.hash }

    override suspend fun put(entries: List<VectorEntry>) {
        entries.forEach { loaded()[it.key] = it }
        save()
    }

    override suspend fun remove(keys: Collection<String>) {
        keys.forEach { loaded().remove(it) }
        save()
    }

    override suspend fun nearest(vector: FloatArray, limit: Int): List<VectorMatch> =
        loaded().values.map { VectorMatch(it.key, cosine(vector, it.vector)) }.sortedByDescending { it.score }.take(limit)

    override suspend fun clear() {
        loaded().clear()
        save()
    }

    override suspend fun version(): String { loaded(); return tag }

    override suspend fun setVersion(version: String) {
        loaded()
        tag = version
        save()
    }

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
