package com.aura.core

import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SemanticIndexTest {
    /** Two dimensions: how much the text is about flying, and about food. */
    private class FakeEmbedder : Embedder {
        var calls = 0
        override suspend fun embed(text: String, query: Boolean): FloatArray {
            calls++
            return floatArrayOf(if ("flight" in text || "plane" in text) 1f else 0f, if ("rice" in text) 1f else 0.01f)
        }
    }

    private val docs = listOf(Passage("note:1", "Dinner", "buy rice"), Passage("note:2", "Trip", "flight at 06:40"))
    private fun cache() = File.createTempFile("index", ".json").apply { delete(); deleteOnExit() }

    @Test fun closestPassageComesFirst() = runTest {
        val hits = SemanticIndex(cache(), FakeEmbedder()).search("when does the plane leave", docs, limit = 1)
        assertEquals("note:2", hits.single().passage.id)
    }

    @Test fun unchangedPassagesAreNotEmbeddedAgainEvenAfterRestart() = runTest {
        val file = cache()
        SemanticIndex(file, FakeEmbedder()).search("plane", docs)
        val again = FakeEmbedder()
        SemanticIndex(file, again).search("plane", docs)
        assertEquals(1, again.calls) // the query only
    }

    @Test fun cacheHoldsNoTextAndForgetsRemovedPassages() = runTest {
        val file = cache()
        val index = SemanticIndex(file, FakeEmbedder())
        index.search("plane", docs)
        index.search("plane", docs.take(1))
        assertTrue("rice" !in file.readText() && "flight" !in file.readText())
        assertEquals(1, file.readLines().count { !it.startsWith("#") })
    }

    @Test fun changingTheEmbeddingModelEmptiesTheIndex() = runTest {
        val file = cache()
        val a = object : Embedder {
            override val modelId = "model-a"
            override suspend fun embed(text: String, query: Boolean) = floatArrayOf(1f, 0f)
        }
        SemanticIndex(file, a).search("x", docs)
        var embedded = 0
        val b = object : Embedder {
            override val modelId = "model-b"
            override suspend fun embed(text: String, query: Boolean): FloatArray { embedded++; return floatArrayOf(0f, 1f) }
        }
        SemanticIndex(file, b).search("x", docs)
        assertEquals(docs.size + 1, embedded) // every passage again, plus the query
    }

    @Test fun anyStoreCanBeUsed() = runTest {
        val kept = HashMap<String, VectorEntry>()
        var tag = ""
        val memory = object : VectorStore {
            override suspend fun hashes() = kept.mapValues { it.value.hash }
            override suspend fun put(entries: List<VectorEntry>) { entries.forEach { kept[it.key] = it } }
            override suspend fun remove(keys: Collection<String>) { keys.forEach { kept.remove(it) } }
            override suspend fun nearest(vector: FloatArray, limit: Int) =
                kept.values.map { VectorMatch(it.key, it.vector[0] * vector[0] + it.vector[1] * vector[1]) }.sortedByDescending { it.score }.take(limit)
            override suspend fun clear() = kept.clear()
            override suspend fun version() = tag
            override suspend fun setVersion(version: String) { tag = version }
        }
        val hits = SemanticIndex(memory, FakeEmbedder()).search("plane", docs, limit = 1)
        assertEquals("note:2", hits.single().passage.id)
        // The store never sees passage ids or text.
        assertTrue(kept.keys.none { "note" in it } && kept.values.none { "flight" in it.hash })
    }

    @Test fun matchesBelowTheEmbeddersCutOffAreDropped() = runTest {
        val strict = object : Embedder {
            override val minScore = 0.9f
            override suspend fun embed(text: String, query: Boolean) = FakeEmbedder().embed(text, query)
        }
        // "plane" is about flying only: the trip passage scores 1.0, the dinner passage far less.
        val hits = SemanticIndex(cache(), strict).search("when does the plane leave", docs, limit = 5)
        assertEquals(listOf("note:2"), hits.map { it.passage.id })
        // A question that is between the two topics finds nothing instead of the nearest wrong one.
        val vague = object : Embedder {
            override val minScore = 0.9f
            override suspend fun embed(text: String, query: Boolean) = if (query) floatArrayOf(0.7f, 0.7f) else FakeEmbedder().embed(text, query)
        }
        assertTrue(SemanticIndex(cache(), vague).search("capital of France", docs, limit = 5).isEmpty())
    }

    @Test fun longTextIsSplitWithOverlap() {
        val parts = chunk("a".repeat(2500), size = 1000, overlap = 100)
        assertEquals(listOf(1000, 1000, 700), parts.map { it.length })
    }
}
