package com.aura.app.live

import android.content.Context
import android.database.sqlite.SQLiteException
import com.aura.app.data.Note
import com.aura.app.tools.listTextDocuments
import com.aura.app.tools.noteLine
import com.aura.core.Hit
import com.aura.core.Passage
import com.aura.core.Policy
import com.aura.core.SemanticIndex
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import com.aura.core.chunk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RESULTS = 4
private const val RESULT_CHARS = 500
private const val WORD_MATCH_NOTE = "(word match)"

/**
 * knowledge.search: finds passages in notes, saved facts and shared documents by meaning. Without the embedding
 * model it falls back to word matching over the same passages and says so.
 */
fun knowledgeTool(context: Context, store: LiveStore): Tool = object : Tool {
    override val spec: ToolSpec = ToolCatalog.byName("knowledge.search")!!

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val query = args["query"]?.trim().orEmpty()
        if (query.isEmpty()) return ToolResult.Failure("Missing query")

        val policy = store.policyEngine()
        val state = store.state.value
        val passages = ArrayList<Passage>()

        // Stored policies decide which sources may be read, the same as their own tools.
        if (policy.policyFor(ToolCatalog.byName("notes.search")!!) != Policy.DENIED) {
            try {
                val notes = withContext(Dispatchers.IO) { store.notes.all() }
                passages += notePassages(notes)
            } catch (e: SQLiteException) {
                return ToolResult.Failure("Notes database error", retryable = true)
            }
        }

        if (state.settings.memoryEnabled) {
            for (fact in state.memories) {
                if (fact.text.isNotBlank()) passages += Passage("fact:${fact.id}", "Saved fact", fact.text)
            }
        }

        if (listOf("files.search", "files.read_authorized_document").none { policy.policyFor(ToolCatalog.byName(it)!!) == Policy.DENIED }) {
            for ((path, text) in listTextDocuments(context)) {
                if (text.isBlank()) continue
                chunk(text).forEachIndexed { i, part -> passages += Passage("doc:$path#$i", "Document: $path", part) }
            }
        }

        if (passages.isEmpty()) return ToolResult.Success("No notes, saved facts or shared documents to search.")

        // Null means the semantic path is unavailable: no model installed, or it failed.
        val semantic: List<Hit>? = try {
            store.embedder()?.let { embedder ->
                withContext(Dispatchers.IO) {
                    SemanticIndex(store.vectorStore(), embedder).search(query, passages, RESULTS)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        val hits = semantic?.map { it.passage } ?: wordMatch(query, passages)
        if (hits.isEmpty()) return ToolResult.Success("No matching notes, saved facts or documents.")

        val header = if (semantic == null) "$WORD_MATCH_NOTE\n" else ""
        return ToolResult.Success(header + hits.joinToString("\n") { "${it.label}: ${it.text.take(RESULT_CHARS)}" })
    }
}

/** The passages one note is searched as. Shared with the notes tool so both use the same index entries. */
internal fun notePassages(notes: List<Note>): List<Passage> = notes.filter { it.body.isNotBlank() }.flatMap { note ->
    val label = "Note: " + note.title.replace(WHITESPACE, " ").trim()
    chunk(note.body).mapIndexed { i, part -> Passage("note:${note.id}:$i", label, part) }
}

/**
 * notes.search with meaning search on top. The model often picks "Search your notes" over knowledge.search, and a word match
 * misses "when do I fly" for a note that says "flight". Word matches come first (they are exact), then notes the embedding model
 * finds above its score cut-off. Without the embedding model, or if it fails, it is the plain word match.
 */
fun meaningNotesSearch(inner: Tool, store: LiveStore): Tool = object : Tool by inner {
    override suspend fun execute(args: Map<String, String>): ToolResult {
        val words = inner.execute(args)
        val query = args["query"]?.trim().orEmpty()
        if (query.isEmpty() || words !is ToolResult.Success) return words
        val byMeaning: List<Note> = try {
            val embedder = store.embedder() ?: return words
            withContext(Dispatchers.IO) {
                val notes = store.notes.all()
                val hits = SemanticIndex(store.vectorStore(), embedder).search(query, notePassages(notes), RESULTS * 3)
                val order = hits.mapNotNull { it.passage.id.removePrefix("note:").substringBefore(':').toLongOrNull() }.distinct()
                order.mapNotNull { id -> notes.firstOrNull { it.id == id } }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return words
        }
        val lines = words.summary.lines().filter { it.startsWith("id=") }.toMutableList()
        val seen = lines.mapNotNull { it.removePrefix("id=").substringBefore(' ').toLongOrNull() }.toMutableSet()
        for (note in byMeaning) if (seen.add(note.id)) lines += noteLine(note)
        return if (lines.isEmpty()) words else ToolResult.Success(lines.take(RESULTS + 1).joinToString("\n"))
    }
}

/** Passages that contain the most query words, ignoring case. Used when no embedding model is available. */
private fun wordMatch(query: String, passages: List<Passage>): List<Passage> {
    val words = query.lowercase().split(WHITESPACE).filter { it.isNotEmpty() }.distinct()
    return passages
        .map { passage -> passage to words.count { (passage.label + " " + passage.text).lowercase().contains(it) } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(RESULTS)
        .map { it.first }
}

private val WHITESPACE = Regex("\\s+")
