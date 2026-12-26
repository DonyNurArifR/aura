package com.aura.app.live

import com.aura.app.data.StoreState
import com.aura.core.Policy
import java.io.File
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class PersistedTest {
    private fun state(model: String) = StoreState(
        models = emptyList(), installs = emptyMap(), activeModelId = model, memories = emptyList(), sources = emptyList(), history = emptyList(),
    )

    @Test
    fun savingTwiceKeepsTheLatest() {
        val dir = File.createTempFile("aura-persisted", "").also { it.delete(); it.mkdirs() }
        try {
            val disk = Persisted(File(dir, "state.json"))
            disk.save(state("a"))
            disk.save(state("b"))
            assertEquals("b", Persisted(File(dir, "state.json")).load().activeModelId)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun anUnreadableFileDeniesEverythingAndIsKept() {
        val dir = File.createTempFile("aura-persisted", "").also { it.delete(); it.mkdirs() }
        try {
            val file = File(dir, "state.json")
            file.writeText("{ broken")
            val saved = Persisted(file).load()
            assertTrue(saved.policies.isNotEmpty() && saved.policies.values.all { it == Policy.DENIED })
            assertEquals("{ broken", File(file.path + ".unreadable").readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
