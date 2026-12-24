package com.aura.app.tools

import com.aura.app.data.NotesDb
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** notes.search, notes.create, notes.update and notes.delete backed by [NotesDb]. */
fun noteTools(db: NotesDb): List<Tool> = listOf(
    NoteLambdaTool(ToolCatalog.byName("notes.search")!!) { args -> searchNotes(db, args) },
    NoteLambdaTool(ToolCatalog.byName("notes.create")!!, { args -> newNoteTarget(args) }) { args -> createNote(db, args) },
    NoteLambdaTool(ToolCatalog.byName("notes.update")!!, { args -> noteTarget(db, args) }) { args -> updateNote(db, args) },
    NoteLambdaTool(ToolCatalog.byName("notes.delete")!!, { args -> noteTarget(db, args) }) { args -> deleteNote(db, args) },
)

private class NoteLambdaTool(
    override val spec: ToolSpec,
    private val target: suspend (Map<String, String>) -> String? = { null },
    private val run: suspend (Map<String, String>) -> ToolResult,
) : Tool {
    override suspend fun describe(args: Map<String, String>): String? = target(args)

    override suspend fun execute(args: Map<String, String>): ToolResult = run(args)
}

private fun newNoteTarget(args: Map<String, String>): String {
    val title = oneLine(args["title"].orEmpty()).ifBlank { "Untitled" }
    val body = oneLine(args["body"].orEmpty()).take(200)
    return "Title: $title\nText: $body"
}

private suspend fun noteTarget(db: NotesDb, args: Map<String, String>): String? = withContext(Dispatchers.IO) {
    val id = args["note_id"]?.toLongOrNull()
    db.all().firstOrNull { it.id == id }?.let { "Note: ${oneLine(it.title)}" }
}

private suspend fun searchNotes(db: NotesDb, args: Map<String, String>): ToolResult {
    val query = args["query"]?.trim().orEmpty()
    if (query.isEmpty()) return ToolResult.Failure("Missing query")
    return withContext(Dispatchers.IO) {
        try {
            val notes = db.search(query)
            if (notes.isEmpty()) {
                ToolResult.Success("No matching notes.")
            } else {
                ToolResult.Success(notes.joinToString("\n") { noteLine(it) })
            }
        } catch (e: Exception) {
            // A store failure is reported to the model; being cancelled is not a failure.
            if (e is CancellationException) throw e
            ToolResult.Failure("Notes database error", retryable = true)
        }
    }
}

private suspend fun createNote(db: NotesDb, args: Map<String, String>): ToolResult {
    val title = args["title"]?.trim().orEmpty()
    if (title.isEmpty()) return ToolResult.Failure("Missing title")
    val body = args["body"].orEmpty()
    return withContext(Dispatchers.IO) {
        try {
            val id = db.create(title, body)
            if (id < 0) {
                ToolResult.Failure("Note could not be saved", retryable = true)
            } else {
                ToolResult.Success("Note saved as id=$id")
            }
        } catch (e: Exception) {
            // A store failure is reported to the model; being cancelled is not a failure.
            if (e is CancellationException) throw e
            ToolResult.Failure("Notes database error", retryable = true)
        }
    }
}

private suspend fun updateNote(db: NotesDb, args: Map<String, String>): ToolResult {
    val id = args["note_id"]?.trim()?.toLongOrNull()
        ?: return ToolResult.Failure("note_id must be a number from notes.search")
    val title = args["title"]?.trim()
    if (title != null && title.isEmpty()) return ToolResult.Failure("Argument 'title' must not be empty.")
    val body = args["body"]
    if (title == null && body == null) return ToolResult.Failure("Give a new title or body to change.")
    return withContext(Dispatchers.IO) {
        try {
            if (db.update(id, title, body)) {
                ToolResult.Success("Note id=$id updated")
            } else {
                ToolResult.Failure("No note with id=$id")
            }
        } catch (e: Exception) {
            // A store failure is reported to the model; being cancelled is not a failure.
            if (e is CancellationException) throw e
            ToolResult.Failure("Notes database error", retryable = true)
        }
    }
}

private suspend fun deleteNote(db: NotesDb, args: Map<String, String>): ToolResult {
    val id = args["note_id"]?.trim()?.toLongOrNull()
        ?: return ToolResult.Failure("note_id must be a number from notes.search")
    return withContext(Dispatchers.IO) {
        try {
            if (db.delete(id)) {
                ToolResult.Success("Note id=$id deleted")
            } else {
                ToolResult.Failure("No note with id=$id")
            }
        } catch (e: Exception) {
            // A store failure is reported to the model; being cancelled is not a failure.
            if (e is CancellationException) throw e
            ToolResult.Failure("Notes database error", retryable = true)
        }
    }
}

private const val SNIPPET_CHARS = 400

/** One result row: the id the model needs to update or delete the note, its title and the start of its text. */
internal fun noteLine(note: com.aura.app.data.Note): String =
    "id=${note.id} | ${oneLine(note.title)} | ${oneLine(note.body.take(SNIPPET_CHARS))}"

/** Keeps each search result on one line so the "id=... | ..." format holds. */
internal fun oneLine(text: String): String = text.replace(LINE_BREAKS, " ").trim()

private val LINE_BREAKS = Regex("\\s*[\\r\\n]+\\s*")
