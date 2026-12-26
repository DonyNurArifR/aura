package com.aura.app.tools

import com.aura.app.data.Note
import com.aura.app.data.NotesDb
import com.aura.core.Embedder
import com.aura.core.Passage
import com.aura.core.SemanticIndex
import com.aura.core.Tool
import com.aura.core.ToolResult
import com.aura.core.VectorStore
import com.aura.core.chunk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val MEANING_RESULTS = 4

// EmbeddingGemma scores related text at about 0.70 to 0.78 and unrelated text at 0.50 to 0.68. 0.65 prefers an extra note over a missed one (see docs/VECTOR_STORE.md).
const val MIN_MEANING_SCORE = 0.65f

/** What search by meaning needs from a store: the notes, the embedding model (null if none is installed) and a place for vectors. */
interface MeaningSearchHost {
    val notes: NotesDb
    suspend fun embedder(): Embedder?
    suspend fun vectorStore(): VectorStore
}

/** The passages one note is searched as. Shared with the knowledge tool so both use the same index entries. */
internal fun notePassages(notes: List<Note>): List<Passage> = notes.filter { it.body.isNotBlank() }.flatMap { note ->
    val label = "Note: " + note.title.replace(WHITESPACE, " ").trim()
    chunk(note.body).mapIndexed { i, part -> Passage("note:${note.id}:$i", label, part) }
}

/**
 * notes.search with meaning search on top. The model often picks "Search your notes" over knowledge.search, and a word match
 * misses "when do I fly" for a note that says "flight". Word matches come first (they are exact), then notes the embedding model
 * finds above its score cut-off. Without the embedding model, or if it fails, it is the plain word match.
 */
fun meaningNotesSearch(inner: Tool, host: MeaningSearchHost): Tool = object : Tool by inner {
    override suspend fun execute(args: Map<String, String>): ToolResult {
        val words = inner.execute(args)
        val query = args["query"]?.trim().orEmpty()
        if (query.isEmpty() || words !is ToolResult.Success) return words
        val byMeaning: List<Note> = try {
            val embedder = host.embedder() ?: return words
            withContext(Dispatchers.IO) {
                val notes = host.notes.all()
                val hits = SemanticIndex(host.vectorStore(), embedder).search(query, notePassages(notes), MEANING_RESULTS * 3)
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
        return if (lines.isEmpty()) words else ToolResult.Success(lines.take(MEANING_RESULTS + 1).joinToString("\n"))
    }
}

/** Passages that contain the most query words, ignoring case. Used when no embedding model is available. */
internal fun wordMatch(query: String, passages: List<Passage>): List<Passage> {
    val words = query.lowercase().split(WHITESPACE).filter { it.isNotEmpty() }.distinct()
    return passages
        .map { passage -> passage to words.count { (passage.label + " " + passage.text).lowercase().contains(it) } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(MEANING_RESULTS)
        .map { it.first }
}

private val WHITESPACE = Regex("\\s+")
