package com.aura.app.tools

import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_CONTACTS = 10
private const val DENIED = "Contacts permission is not granted. Allow it in Settings, Tool permissions."

/** Contacts tools: name lookup of phone numbers. Runs on Dispatchers.IO. */
fun contactsTools(context: Context): List<Tool> = listOf(ContactsSearchTool(context))

private class ContactsSearchTool(private val context: Context) : Tool {
    override val spec: ToolSpec = ToolCatalog.byName("contacts.search")!!

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val granted = spec.platformPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return@withContext ToolResult.Failure(DENIED)
        val query = args["query"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@withContext ToolResult.Failure("Argument 'query' must not be empty. Give a name to look up.")
        // Escape LIKE wildcards so the name is matched literally.
        val pattern = "%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        try {
            val rows = context.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER),
                "${Phone.DISPLAY_NAME_PRIMARY} LIKE ? ESCAPE '\\'",
                arrayOf(pattern),
                "${Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
            )?.use { c ->
                buildList<String> {
                    while (size < MAX_CONTACTS && c.moveToNext()) {
                        val number = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                        add("${c.getString(0).orEmpty()} | $number")
                    }
                }
            } ?: return@withContext ToolResult.Failure("The contacts provider did not respond.", retryable = true)
            if (rows.isEmpty()) {
                ToolResult.Success("No contact with a phone number matches that name.")
            } else {
                ToolResult.Success(rows.joinToString("\n"))
            }
        } catch (e: SecurityException) {
            // Permission revoked between the check above and the provider call.
            ToolResult.Failure(DENIED)
        }
    }
}
