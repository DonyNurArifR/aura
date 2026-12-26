package com.aura.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class AtomicWriteTest {
    @Test
    fun writingTwiceReplacesTheFileAndLeavesNoTemporaryFile() {
        val dir = File.createTempFile("aura-atomic", "").also { it.delete(); it.mkdirs() }
        try {
            val file = File(dir, "state.json")
            file.writeTextAtomically("one")
            file.writeTextAtomically("two")
            assertEquals("two", file.readText())
            assertFalse(File(file.path + ".tmp").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
