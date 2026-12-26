package com.aura.desktop

import com.aura.core.ToolResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KnowledgeToolTest {
    private val dir = File.createTempFile("aura-knowledge", "").also { it.delete(); it.mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = DesktopStore(dir, scope, com.aura.app.data.NotesDb(File(dir, "notes.json")))

    @AfterTest
    fun cleanUp() {
        store.close()
        scope.cancel()
        dir.deleteRecursively()
    }

    private fun search(query: String) = runBlocking { knowledgeTool(store).execute(mapOf("query" to query)) }

    @Test
    fun withoutTheSearchModelItMatchesWordsAndSaysSo() {
        store.updateSettings { it.copy(useNotes = true) }
        store.notes.create("Trip", "My flight to Tokyo leaves at 9am")
        val result = search("flight")
        assertIs<ToolResult.Success>(result)
        assertTrue(result.summary.startsWith("(word match)"), result.summary)
        assertTrue("Tokyo" in result.summary)
    }

    @Test
    fun notesAreNotSearchedWhileTheNotesSwitchIsOff() {
        store.notes.create("Trip", "My flight to Tokyo leaves at 9am")
        val result = search("flight")
        assertIs<ToolResult.Success>(result)
        assertTrue("Tokyo" !in result.summary, result.summary)
        store.updateSettings { it.copy(useNotes = true) }
        assertTrue("Tokyo" in (search("flight") as ToolResult.Success).summary)
    }

    @Test
    fun withoutAModelThereIsNoEmbedderAndNothingIsIndexed() {
        assertNull(runBlocking { store.embedder() })
        assertEquals(false, File(dir, "index.txt").exists())
    }

    @Test
    fun anEmptyQueryIsRefusedAndNoSourcesSaysSo() {
        assertIs<ToolResult.Failure>(search("  "))
        val none = search("anything")
        assertIs<ToolResult.Success>(none)
        assertTrue(none.summary.startsWith("No notes"))
    }

    @Test
    fun searchByMeaningIsAToolTheDesktopHas() {
        assertTrue(hasDesktopTool(com.aura.core.ToolCatalog.byName("knowledge.search")!!))
    }
}
