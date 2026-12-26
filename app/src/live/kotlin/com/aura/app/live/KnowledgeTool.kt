package com.aura.app.live

import android.content.Context
import android.database.sqlite.SQLiteException
import com.aura.app.tools.MEANING_RESULTS
import com.aura.app.tools.notePassages
import com.aura.app.tools.wordMatch
import com.aura.app.tools.listTextDocuments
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

        // Notes are read only when the user turned notes on and did not refuse the notes tool. The stored policy alone is not enough:
        // an untouched notes tool defaults to allowed while the notes switch is off.
        if (state.settings.useNotes && policy.policyFor(ToolCatalog.byName("notes.search")!!) != Policy.DENIED) {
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
                    SemanticIndex(store.vectorStore(), embedder).search(query, passages, MEANING_RESULTS)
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
