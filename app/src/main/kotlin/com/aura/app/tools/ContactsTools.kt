package com.aura.app.tools

import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_CONTACTS = 10
private const val MAX_DETAIL_CONTACTS = 5
private const val DENIED = "Contacts access is off. The user can allow it in Android Settings, Apps, AURA, Permissions."

/** Contacts tools: name lookup of phone numbers, and full details of contacts by name. Runs on Dispatchers.IO. */
fun contactsTools(context: Context): List<Tool> = listOf(ContactsSearchTool(context), ContactsDetailsTool(context))

/** LIKE pattern matching [text] anywhere in a name, with SQL wildcards escaped. Use with ESCAPE '\'. */
private fun containsPattern(text: String): String =
    "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

private fun List<String>.orNone(): String = if (isEmpty()) "none" else joinToString(", ")

private class ContactsDetailsTool(private val context: Context) : Tool {
    override val spec: ToolSpec = ToolCatalog.byName("contacts.get_details")!!

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val granted = spec.platformPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return@withContext ToolResult.Failure(DENIED)
        val name = args["name"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@withContext ToolResult.Failure("Argument 'name' must not be empty. Give a name to look up.")
        val resolver = context.contentResolver
        try {
            val contacts = resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} LIKE ? ESCAPE '\\'",
                arrayOf(containsPattern(name)),
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
            )?.use { c ->
                buildList<Pair<Long, String>> {
                    while (size < MAX_DETAIL_CONTACTS && c.moveToNext()) add(c.getLong(0) to c.getString(1).orEmpty())
                }
            } ?: return@withContext ToolResult.Failure("The contacts provider did not respond.", retryable = true)
            if (contacts.isEmpty()) return@withContext ToolResult.Success("No contact matches that name.")

            val lines = contacts.map { (contactId, displayName) ->
                val numbers = ArrayList<String>()
                val emails = ArrayList<String>()
                resolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    arrayOf(ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1),
                    "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} IN (?, ?)",
                    arrayOf(contactId.toString(), Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE),
                    null,
                )?.use { d ->
                    while (d.moveToNext()) {
                        val value = d.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                        if (d.getString(0) == Phone.CONTENT_ITEM_TYPE) numbers += value else emails += value
                    }
                }
                "${oneLine(displayName)} | phone: ${numbers.orNone()} | email: ${emails.orNone()}"
            }
            ToolResult.Success(lines.joinToString("\n"))
        } catch (e: SecurityException) {
            // Permission revoked between the check above and the provider call.
            ToolResult.Failure(DENIED)
        }
    }
}

private class ContactsSearchTool(private val context: Context) : Tool {
    override val spec: ToolSpec = ToolCatalog.byName("contacts.search")!!

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val granted = spec.platformPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return@withContext ToolResult.Failure(DENIED)
        val query = args["query"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@withContext ToolResult.Failure("Argument 'query' must not be empty. Give a name to look up.")
        val pattern = containsPattern(query)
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
                        add("${oneLine(c.getString(0).orEmpty())} | ${oneLine(number)}")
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
