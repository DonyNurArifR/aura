package com.aura.core

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What every [VectorStore] must do. A new store (for example an embedded vector database) gets its own test class that
 * extends this and returns a fresh, empty store from [create]; if these pass, [SemanticIndex] can use it.
 */
abstract class VectorStoreContract {
    /** A new empty store. Call again with the same [reopenKey] to open the same data after a restart. */
    abstract fun create(reopenKey: String = "default"): VectorStore

    private fun e(key: String, hash: String, vararg v: Float) = VectorEntry(key, hash, v)

    @Test fun startsEmpty() = runTest {
        val s = create("empty")
        assertTrue(s.hashes().isEmpty())
        assertEquals("", s.version())
        assertTrue(s.nearest(floatArrayOf(1f, 0f), 3).isEmpty())
    }

    @Test fun nearestIsBestFirstAndHonoursLimit() = runTest {
        val s = create("near")
        s.put(listOf(e("a", "h", 1f, 0f), e("b", "h", 0.7f, 0.7f), e("c", "h", 0f, 1f)))
        assertEquals(listOf("a", "b"), s.nearest(floatArrayOf(1f, 0.1f), 2).map { it.key })
        assertTrue(s.nearest(floatArrayOf(1f, 0f), 1).single().score > 0.99f)
    }

    @Test fun aVectorOfAnotherSizeScoresZero() = runTest {
        val s = create("size")
        s.put(listOf(e("a", "h", 1f, 0f, 0f)))
        assertEquals(0f, s.nearest(floatArrayOf(1f, 0f), 1).single().score)
    }

    @Test fun putReplacesTheSameKeyAndRemoveForgets() = runTest {
        val s = create("replace")
        s.put(listOf(e("a", "one", 1f, 0f), e("b", "h", 0f, 1f)))
        s.put(listOf(e("a", "two", 0f, 1f)))
        assertEquals(mapOf("a" to "two", "b" to "h"), s.hashes())
        s.remove(listOf("a"))
        assertEquals(mapOf("b" to "h"), s.hashes())
    }

    @Test fun clearEmptiesButKeepsTheVersion() = runTest {
        val s = create("clear")
        s.setVersion("model-1")
        s.put(listOf(e("a", "h", 1f)))
        s.clear()
        assertTrue(s.hashes().isEmpty())
        assertEquals("model-1", s.version())
    }

    @Test fun dataSurvivesReopening() = runTest {
        create("again").apply { setVersion("m"); put(listOf(e("a", "h", 0.5f, 0.25f))) }
        val s = create("again")
        assertEquals("m", s.version())
        assertEquals(mapOf("a" to "h"), s.hashes())
        assertEquals("a", s.nearest(floatArrayOf(0.5f, 0.25f), 1).single().key)
    }
}
