package com.aura.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Note(val id: Long, val title: String, val body: String, val updated: Long)

/**
 * The desktop notes store: one small JSON file in the app's folder, replaced as a whole on every change.
 * Same calls as the phone's database, so the same note tools run on both. Callers run these off the main thread.
 */
class NotesDb(private val file: File) {
    private val lock = Any()
    private var notes: MutableList<Note> = read()
    private var nextId: Long = (notes.maxOfOrNull { it.id } ?: 0L) + 1

    private fun read(): MutableList<Note> = try {
        val array = JSONArray(file.readText())
        MutableList(array.length()) {
            val n = array.getJSONObject(it)
            Note(n.getLong("id"), n.getString("title"), n.getString("body"), n.getLong("updated"))
        }
    } catch (e: Exception) {
        // Keep an unreadable file instead of overwriting it with the next change.
        if (file.exists()) runCatching { java.nio.file.Files.move(file.toPath(), File(file.path + ".unreadable").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        mutableListOf()
    }

    private fun write() {
        val json = JSONArray(notes.map { JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("updated", it.updated) })
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.writeText(json.toString())
        check(temp.renameTo(file) || run { file.delete(); temp.renameTo(file) }) { "Could not save notes" }
    }

    /** Up to 10 notes whose title or body contains any word of [query], newest first. */
    fun search(query: String): List<Note> = synchronized(lock) {
        val words = query.trim().split(WHITESPACE).filter { it.isNotEmpty() }.distinct()
        if (words.isEmpty()) return emptyList()
        notes.filter { n -> words.any { n.title.contains(it, ignoreCase = true) || n.body.contains(it, ignoreCase = true) } }
            .sortedByDescending { it.updated }.take(SEARCH_LIMIT)
    }

    /** Every note, newest first. */
    fun all(): List<Note> = synchronized(lock) { notes.sortedByDescending { it.updated } }

    /** Returns the new id, or -1 if it could not be saved. */
    fun create(title: String, body: String): Long = synchronized(lock) {
        val note = Note(nextId, title, body, System.currentTimeMillis())
        notes.add(note)
        try {
            write()
            nextId++
            note.id
        } catch (e: Exception) {
            notes.remove(note)
            -1L
        }
    }

    fun delete(id: Long): Boolean = synchronized(lock) {
        val note = notes.firstOrNull { it.id == id } ?: return false
        notes.remove(note)
        try { write(); true } catch (e: Exception) { notes.add(note); throw e }
    }

    /** Changes only the non-null fields and bumps the time. False if no note has [id]. */
    fun update(id: Long, title: String?, body: String?): Boolean = synchronized(lock) {
        val index = notes.indexOfFirst { it.id == id }
        if (index < 0) return false
        val before = notes[index]
        notes[index] = before.copy(title = title ?: before.title, body = body ?: before.body, updated = System.currentTimeMillis())
        try { write(); true } catch (e: Exception) { notes[index] = before; throw e }
    }

    fun count(): Int = synchronized(lock) { notes.size }

    private companion object {
        const val SEARCH_LIMIT = 10
        val WHITESPACE = Regex("\\s+")
    }
}
