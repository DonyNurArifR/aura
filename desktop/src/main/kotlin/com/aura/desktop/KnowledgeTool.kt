package com.aura.desktop

import com.aura.app.tools.MEANING_RESULTS
import com.aura.app.tools.notePassages
import com.aura.app.tools.wordMatch
import com.aura.core.Hit
import com.aura.core.Passage
import com.aura.core.Policy
import com.aura.core.SemanticIndex
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RESULT_CHARS = 500
private const val WORD_MATCH_NOTE = "(word match)"

/**
 * knowledge.search on the computer: finds passages in notes and saved facts by meaning. Without the embedding model it falls
 * back to word matching over the same passages and says so. Shared documents are a phone feature and are not searched here.
 */
fun knowledgeTool(store: DesktopStore): Tool = object : Tool {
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
                passages += notePassages(withContext(Dispatchers.IO) { store.notes.all() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return ToolResult.Failure("Notes database error", retryable = true)
            }
        }
        if (state.settings.memoryEnabled) {
            for (fact in state.memories) {
                if (fact.text.isNotBlank()) passages += Passage("fact:${fact.id}", "Saved fact", fact.text)
            }
        }
        if (passages.isEmpty()) return ToolResult.Success("No notes or saved facts to search.")

        // Null means the semantic path is unavailable: no model installed, or it failed.
        val semantic: List<Hit>? = try {
            store.embedder()?.let { embedder ->
                withContext(Dispatchers.IO) { SemanticIndex(store.vectorStore(), embedder).search(query, passages, MEANING_RESULTS) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        val hits = semantic?.map { it.passage } ?: wordMatch(query, passages)
        if (hits.isEmpty()) return ToolResult.Success("No matching notes or saved facts.")
        val header = if (semantic == null) "$WORD_MATCH_NOTE\n" else ""
        return ToolResult.Success(header + hits.joinToString("\n") { "${it.label}: ${it.text.take(RESULT_CHARS)}" })
    }
}
