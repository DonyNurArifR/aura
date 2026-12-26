package com.aura.app.data

import android.content.ContentValues
import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Note(val id: Long, val title: String, val body: String, val updated: Long)

/** Local notes store. Callers must run these off the main thread. */
class NotesDb(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS notes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT NOT NULL, " +
                "body TEXT NOT NULL, " +
                "updated INTEGER NOT NULL)"
        )
    }

    /**
     * Version 1 is the only schema. When the table changes, raise [DB_VERSION] and migrate here by step (`if (oldVersion < 2) …`);
     * without a step the old table would simply stay as it is. A test must open a version 1 file first.
     */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** Up to 10 notes whose title or body contains any word of [query], newest first. */
    fun search(query: String): List<Note> {
        val words = query.trim().split(WHITESPACE).filter { it.isNotEmpty() }.distinct()
        if (words.isEmpty()) return emptyList()

        val clauses = ArrayList<String>(words.size)
        val args = ArrayList<String>(words.size * 2)
        for (word in words) {
            val pattern = "%" + escapeLike(word) + "%"
            clauses += "(title LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\')"
            args += pattern
            args += pattern
        }
        val selection = clauses.joinToString(" OR ")
        return query(selection, args.toTypedArray(), SEARCH_LIMIT.toString())
    }

    /** Every note, newest first. For search that must see all of them, such as knowledge.search. */
    fun all(): List<Note> = query(null, null, null)

    private fun query(selection: String?, args: Array<String>?, limit: String?): List<Note> =
        readableDatabase.query(TABLE, null, selection, args, null, null, "updated DESC", limit).use { c ->
            val notes = ArrayList<Note>(c.count)
            val idIdx = c.getColumnIndexOrThrow("id")
            val titleIdx = c.getColumnIndexOrThrow("title")
            val bodyIdx = c.getColumnIndexOrThrow("body")
            val updatedIdx = c.getColumnIndexOrThrow("updated")
            while (c.moveToNext()) {
                notes += Note(
                    id = c.getLong(idIdx),
                    title = c.getString(titleIdx),
                    body = c.getString(bodyIdx),
                    updated = c.getLong(updatedIdx),
                )
            }
            notes
        }

    /** Returns the new row id, or -1 if the insert failed. */
    fun create(title: String, body: String): Long {
        val values = ContentValues().apply {
            put("title", title)
            put("body", body)
            put("updated", System.currentTimeMillis())
        }
        return writableDatabase.insert(TABLE, null, values)
    }

    fun delete(id: Long): Boolean =
        writableDatabase.delete(TABLE, "id = ?", arrayOf(id.toString())) > 0

    /** Changes only the non-null fields and bumps [Note.updated]. False if no note has [id]. */
    fun update(id: Long, title: String?, body: String?): Boolean {
        val values = ContentValues().apply {
            title?.let { put("title", it) }
            body?.let { put("body", it) }
            put("updated", System.currentTimeMillis())
        }
        return writableDatabase.update(TABLE, values, "id = ?", arrayOf(id.toString())) > 0
    }

    fun count(): Int = DatabaseUtils.queryNumEntries(readableDatabase, TABLE).toInt()

    private fun escapeLike(raw: String): String =
        raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    companion object {
        private const val DB_NAME = "aura.db"
        private const val DB_VERSION = 1
        private const val TABLE = "notes"
        private const val SEARCH_LIMIT = 10
        private val WHITESPACE = Regex("\\s+")
    }
}
