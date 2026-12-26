package com.aura.desktop

import com.aura.app.data.NotesDb
import com.aura.app.tools.noteTools
import com.aura.core.ToolResult
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NotesDbTest {
    private val dir = File.createTempFile("aura-notes", "").also { it.delete(); it.mkdirs() }
    private val file = File(dir, "notes.json")

    @AfterTest
    fun cleanUp() { dir.deleteRecursively() }

    @Test
    fun anUnreadableFileIsKeptNotOverwritten() {
        file.writeText("{ not json")
        val db = NotesDb(file)
        db.create("New", "text")
        assertEquals("{ not json", File(file.path + ".unreadable").readText())
        assertEquals(listOf("New"), NotesDb(file).all().map { it.title })
    }

    @Test
    fun savedNotesComeBackAfterARestart() {
        val first = NotesDb(file)
        val id = first.create("Shopping", "milk, eggs")
        assertTrue(id > 0)
        val second = NotesDb(file)
        assertEquals(listOf("Shopping"), second.all().map { it.title })
        // Ids are never reused after a restart.
        assertTrue(second.create("Next", "") > id)
    }

    @Test
    fun searchFindsAnyWordInTitleOrBodyAndIgnoresCase() {
        val db = NotesDb(file)
        db.create("Trip", "Pack the PASSPORT")
        db.create("Dinner", "pasta")
        assertEquals(listOf("Trip"), db.search("passport").map { it.title })
        assertEquals(setOf("Trip", "Dinner"), db.search("passport pasta").map { it.title }.toSet())
        assertEquals(emptyList(), db.search("   "))
    }

    @Test
    fun searchReturnsAtMostTenNewestFirst() {
        val db = NotesDb(file)
        repeat(12) { db.create("note $it", "common"); Thread.sleep(2) }
        val found = db.search("common")
        assertEquals(10, found.size)
        assertEquals("note 11", found.first().title)
    }

    @Test
    fun updateChangesOnlyWhatIsGivenAndDeleteRemoves() {
        val db = NotesDb(file)
        val id = db.create("A", "body")
        assertTrue(db.update(id, "B", null))
        assertEquals("B" to "body", db.all().first().let { it.title to it.body })
        assertFalse(db.update(999, "x", null))
        assertTrue(db.delete(id))
        assertFalse(db.delete(id))
        assertEquals(0, db.count())
    }

    @Test
    fun anUnreadableFileStartsEmptyInsteadOfCrashing() {
        file.writeText("not json")
        assertEquals(0, NotesDb(file).count())
    }

    @Test
    fun theSameNoteToolsWorkOnTheDesktopStore() = runBlocking {
        val db = NotesDb(file)
        val tools = noteTools(db).associateBy { it.spec.name }
        val created = tools.getValue("notes.create").execute(mapOf("title" to "Idea", "body" to "build a desktop app"))
        assertIs<ToolResult.Success>(created)
        val found = tools.getValue("notes.search").execute(mapOf("query" to "desktop"))
        assertIs<ToolResult.Success>(found)
        assertTrue("Idea" in found.summary)
        val bad = tools.getValue("notes.update").execute(mapOf("note_id" to "abc", "title" to "x"))
        assertIs<ToolResult.Failure>(bad)
    }
}
