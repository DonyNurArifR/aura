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
        assertEquals(1, file.readLines().size)
    }

    @Test fun longTextIsSplitWithOverlap() {
        val parts = chunk("a".repeat(2500), size = 1000, overlap = 100)
        assertEquals(listOf(1000, 1000, 700), parts.map { it.length })
    }
}
