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
import java.io.IOException
import java.io.Reader

private const val MAX_DEPTH = 4
private const val MAX_MATCHES = 20
private const val MAX_DOCUMENT_CHARS = 4000
private const val MAX_LISTED_FILES = 200
private const val MAX_LISTED_CHARS = 20_000
private val TEXT_MIME_TYPES = setOf("application/json", "application/xml")
// Anything that starts like a URI scheme (content:, file:, https:, ...).
private val URI_PREFIX = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

/** files.search and files.read_authorized_document: only folder trees the user has granted to AURA. */
fun fileTools(context: Context): List<Tool> = listOf(
    FileLambdaTool(ToolCatalog.byName("files.search")!!) { args -> searchFiles(context, args) },
    FileLambdaTool(ToolCatalog.byName("files.read_authorized_document")!!) { args -> readDocument(context, args) },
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
            val name = c.getString(1)?.takeIf { it.isNotEmpty() && '\n' !in it } ?: continue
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

/**
 * Reads a text document whose path is exactly a path files.search prints. The path is only matched
 * against names found by walking the persisted read grants; it never becomes a URI.
 */
private suspend fun readDocument(context: Context, args: Map<String, String>): ToolResult {
    val path = args["path"]?.trim().orEmpty()
    if (path.isEmpty()) return ToolResult.Failure("Missing path. Use a path returned by files.search.")
    if (URI_PREFIX.containsMatchIn(path) || path.startsWith("/") || path.split('/', '\\').any { it == ".." }) {
        return ToolResult.Failure("Path must be exactly as files.search prints it. URIs, absolute paths and '..' are not accepted.")
    }

    val resolver = context.contentResolver
    val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }
    if (grants.isEmpty()) return ToolResult.Failure("No folder is shared with AURA. Share one in Memory.")

    return withContext(Dispatchers.IO) {
        val (treeUri, docId, mime) = grants.firstNotNullOfOrNull { grant ->
            val treeUri = grant.uri
            try {
                val rootId = DocumentsContract.getTreeDocumentId(treeUri)
                findByPath(resolver, treeUri, rootId, depth = 1, prefix = "", target = path)
                    ?.let { (docId, mime) -> Triple(treeUri, docId, mime) }
            } catch (e: SecurityException) {
                null // Grant revoked or provider refused access: skip this folder.
            } catch (e: IllegalArgumentException) {
                null // Malformed tree URI or provider: skip this folder.
            }
        } ?: return@withContext ToolResult.Failure("No shared file has that path. Use a path returned by files.search.")

        if (!isTextMime(mime)) {
            return@withContext ToolResult.Failure("Only text documents can be read. This file is ${mime ?: "of unknown type"}.")
        }
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        try {
            val reader = resolver.openInputStream(docUri)?.bufferedReader(Charsets.UTF_8)
                ?: return@withContext ToolResult.Failure("The document could not be opened.", retryable = true)
            val (text, truncated) = reader.use { readCapped(it) }
            when {
                truncated -> ToolResult.Success("$text\n\n[Truncated: only the first $MAX_DOCUMENT_CHARS characters are shown.]")
                text.isEmpty() -> ToolResult.Success("The document is empty.")
                else -> ToolResult.Success(text)
            }
        } catch (e: IOException) {
            ToolResult.Failure("The document could not be read.", retryable = true)
        } catch (e: SecurityException) {
            ToolResult.Failure("Access to this document was refused. Share the folder again in Memory.")
        }
    }
}

/** Finds the document at exactly [target] under [docId], with the same depth limit as [walk]. Returns (docId, mime). */
private fun findByPath(
    resolver: ContentResolver,
    treeUri: Uri,
    docId: String,
    depth: Int,
    prefix: String,
    target: String,
): Pair<String, String?>? {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
    val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
    val subfolders = ArrayList<Pair<String, String>>()

    resolver.query(childrenUri, projection, null, null, null)?.use { c ->
        while (c.moveToNext()) {
            val childId = c.getString(0) ?: continue
            val name = c.getString(1)?.takeIf { it.isNotEmpty() } ?: continue
            val mime = c.getString(2)
            val path = prefix + name
            if (path == target) return childId to mime
            if (mime == Document.MIME_TYPE_DIR && depth < MAX_DEPTH && target.startsWith("$path/")) {
                subfolders += childId to "$path/"
            }
        }
    }

    for ((childId, childPrefix) in subfolders) {
        findByPath(resolver, treeUri, childId, depth + 1, childPrefix, target)?.let { return it }
    }
    return null
}

private fun isTextMime(mime: String?): Boolean =
    mime != null && (mime.startsWith("text/") || mime in TEXT_MIME_TYPES)

/** Reads at most [limit] characters. Returns the text and whether more was available. */
private fun readCapped(reader: Reader, limit: Int = MAX_DOCUMENT_CHARS): Pair<String, Boolean> {
    val buffer = CharArray(limit + 1)
    var total = 0
    while (total < buffer.size) {
        val n = reader.read(buffer, total, buffer.size - total)
        if (n < 0) break
        total += n
    }
    val truncated = total > limit
    return String(buffer, 0, minOf(total, limit)) to truncated
}

/**
 * Every text document under the persisted read grants, as (path, content). Same depth and type rules as
 * files.search; at most [MAX_LISTED_FILES] documents, each cut to [MAX_LISTED_CHARS] characters.
 * Used by knowledge.search, which never returns a URI.
 */
internal suspend fun listTextDocuments(context: Context): List<Pair<String, String>> {
    val resolver = context.contentResolver
    val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }
    if (grants.isEmpty()) return emptyList()

    return withContext(Dispatchers.IO) {
        val found = ArrayList<Pair<String, String>>()
        for (grant in grants) {
            if (found.size >= MAX_LISTED_FILES) break
            val treeUri = grant.uri
            try {
                val rootId = DocumentsContract.getTreeDocumentId(treeUri)
                collectDocuments(resolver, treeUri, rootId, depth = 1, prefix = "", found = found)
            } catch (e: SecurityException) {
                // Grant revoked or provider refused access: skip this folder.
            } catch (e: IllegalArgumentException) {
                // Malformed tree URI or provider: skip this folder.
            }
        }
        found
    }
}

private fun collectDocuments(
    resolver: ContentResolver,
    treeUri: Uri,
    docId: String,
    depth: Int,
    prefix: String,
    found: MutableList<Pair<String, String>>,
) {
    if (found.size >= MAX_LISTED_FILES) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
    val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
    val subfolders = ArrayList<Pair<String, String>>()
    val textFiles = ArrayList<Pair<String, String>>()

    // Collect the listing first and read file contents after the cursor is closed.
    resolver.query(childrenUri, projection, null, null, null)?.use { c ->
        while (c.moveToNext()) {
            val childId = c.getString(0) ?: continue
            val name = c.getString(1)?.takeIf { it.isNotEmpty() } ?: continue
            val mime = c.getString(2)
            val path = prefix + name
            if (mime == Document.MIME_TYPE_DIR) {
                if (depth < MAX_DEPTH) subfolders += childId to "$path/"
            } else if (isTextMime(mime)) {
                textFiles += childId to path
            }
        }
    }

    for ((childId, path) in textFiles) {
        if (found.size >= MAX_LISTED_FILES) return
        val text = readText(resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)) ?: continue
        found += path to text
    }
    for ((childId, childPrefix) in subfolders) {
        if (found.size >= MAX_LISTED_FILES) return
        collectDocuments(resolver, treeUri, childId, depth + 1, childPrefix, found)
    }
}

/** Text of one document, cut to [MAX_LISTED_CHARS]. Null if it cannot be opened or read. */
private fun readText(resolver: ContentResolver, uri: Uri): String? = try {
    resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { readCapped(it, MAX_LISTED_CHARS).first }
} catch (e: IOException) {
    null
} catch (e: SecurityException) {
    null
}

private val WHITESPACE = Regex("\\s+")
