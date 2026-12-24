package com.aura.core

import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FileVectorStoreTest {
    private val dir = java.nio.file.Files.createTempDirectory("vs").toFile().apply { deleteOnExit() }
    private fun open(name: String): VectorStore = FileVectorStore(File(dir, "$name.txt"))

    @Test fun passesTheStoreChecks() = runTest {
        for (c in VectorStoreChecks.all) runCatching { c.run(::open) }.onFailure { throw AssertionError("${c.name}: ${it.message}", it) }
    }

    @Test fun anUnreadableFileCountsAsEmpty() = runTest {
        val f = File(dir, "bad.txt").apply { writeText("%%%% not a vector file\nkey hash !!!notbase64\n") }
        val s = FileVectorStore(f)
        assertTrue(s.hashes().isEmpty())
        s.put(listOf(VectorEntry("a", "h", floatArrayOf(1f))))
        assertEquals(mapOf("a" to "h"), FileVectorStore(f).hashes())
    }

    @Test fun theOldCacheFormatIsIgnoredNotCrashedOn() = runTest {
        // The first version of the cache had "hash base64" lines and no tag.
        val f = File(dir, "old.txt").apply { writeText("abc123 AAAAAA==\n") }
        assertTrue(FileVectorStore(f).hashes().isEmpty())
    }
}
