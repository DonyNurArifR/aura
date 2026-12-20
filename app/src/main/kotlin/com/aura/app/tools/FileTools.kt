package com.aura.app.tools

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_DEPTH = 4
private const val MAX_MATCHES = 20

/** files.search: searches only the folder trees the user has granted to AURA. */
fun fileTools(context: Context): List<Tool> = listOf(
    FileLambdaTool(ToolCatalog.byName("files.search")!!) { args -> searchFiles(context, args) },
)

private class FileLambdaTool(
    override val spec: ToolSpec,
    private val run: suspend (Map<String, String>) -> ToolResult,
) : Tool {
    override suspend fun execute(args: Map<String, String>): ToolResult = run(args)
}

private suspend fun searchFiles(context: Context, args: Map<String, String>): ToolResult {
    val words = args["query"].orEmpty().lowercase().split(WHITESPACE).filter { it.isNotEmpty() }.distinct()
    if (words.isEmpty()) return ToolResult.Failure("Missing query")

    val resolver = context.contentResolver
    val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }
    if (grants.isEmpty()) return ToolResult.Failure("No folder is shared with AURA. Share one in Memory.")

    return withContext(Dispatchers.IO) {
        val matches = ArrayList<String>()
        for (grant in grants) {
            if (matches.size >= MAX_MATCHES) break
            val treeUri = grant.uri
            try {
                val rootId = DocumentsContract.getTreeDocumentId(treeUri)
                walk(resolver, treeUri, rootId, depth = 1, prefix = "", words = words, matches = matches)
            } catch (e: SecurityException) {
                // Grant revoked or provider refused access: skip this folder.
            } catch (e: IllegalArgumentException) {
                // Malformed tree URI or provider: skip this folder.
            }
        }
        if (matches.isEmpty()) {
            ToolResult.Success("No matching files in shared folders.")
        } else {
            ToolResult.Success(matches.joinToString("\n"))
        }
    }
}

/** Lists one folder level, records name matches, then recurses into subfolders up to [MAX_DEPTH]. */
private fun walk(
    resolver: ContentResolver,
    treeUri: Uri,
    docId: String,
    depth: Int,
    prefix: String,
    words: List<String>,
    matches: MutableList<String>,
) {
    if (matches.size >= MAX_MATCHES) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
    val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
    val subfolders = ArrayList<Pair<String, String>>()

    resolver.query(childrenUri, projection, null, null, null)?.use { c ->
        while (c.moveToNext() && matches.size < MAX_MATCHES) {
            val childId = c.getString(0) ?: continue
            val name = c.getString(1)?.takeIf { it.isNotEmpty() } ?: continue
            val mime = c.getString(2)
            val path = prefix + name
            if (words.any { name.lowercase().contains(it) }) {
                matches += path
            }
            if (mime == Document.MIME_TYPE_DIR && depth < MAX_DEPTH) {
                subfolders += childId to "$path/"
            }
        }
    }

    for ((childId, childPrefix) in subfolders) {
        if (matches.size >= MAX_MATCHES) return
        walk(resolver, treeUri, childId, depth + 1, childPrefix, words, matches)
    }
}

private val WHITESPACE = Regex("\\s+")
