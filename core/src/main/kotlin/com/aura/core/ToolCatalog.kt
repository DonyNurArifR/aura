package com.aura.core

/** Every tool AURA knows about. Platform adapters implement them; this list is portable. */
object ToolCatalog {
    private const val TIME = "Local time as YYYY-MM-DD or YYYY-MM-DDTHH:MM"
    // Must be declared before [all], which reads it while initialising.
    private val GROUNDED = setOf("number", "recipient", "event_id", "note_id", "url")
    private val HINTS = mapOf(
        "from" to TIME, "to" to TIME, "start" to TIME, "end" to TIME,
        "minutes" to "Length in minutes, digits only",
        "event_id" to "Id returned by calendar.get_events",
        "note_id" to "Id returned by notes.search",
        "query" to "Words to look for",
        "path" to "Path exactly as returned by files.search",
        "number" to "Phone number from contacts.search",
        "body" to "Text of the message or note",
        "app" to "whatsapp or sms",
        "text" to "One short sentence",
        "recipient" to "Phone number with country code, from contacts.search",
        "hour" to "Hour of the day, 0 to 23, digits only",
        "minute" to "Minute, 0 to 59, digits only",
        "seconds" to "Length in seconds, digits only",
        "label" to "A few words naming it",
        "url" to "Address copied exactly from a web.search result",
    )

    private fun tool(name: String, description: String, effect: SideEffect, vararg params: String, permission: String? = null, network: Boolean = false) =
        ToolSpec(
            name = name,
            description = description,
            sideEffect = effect,
            // A trailing "?" marks an optional parameter.
            params = params.map { it.removeSuffix("?").let { name -> ParamSpec(name, HINTS[name] ?: name, required = !it.endsWith("?"), grounded = name in GROUNDED) } },
            platformPermissions = listOfNotNull(permission?.let { "android.permission.$it" }),
            network = network,
        )

    val all: List<ToolSpec> = listOf(
        tool("calendar.get_events", "Read events in a date range", SideEffect.READ, "from", "to", permission = "READ_CALENDAR"),
        tool("calendar.find_free_slot", "Find free time in a date range", SideEffect.READ, "from", "to", "minutes", permission = "READ_CALENDAR"),
        tool("calendar.create_event", "Create a calendar event", SideEffect.WRITE, "title", "start", "end", permission = "WRITE_CALENDAR"),
        tool("calendar.delete_event", "Delete a calendar event", SideEffect.DELETE, "event_id", permission = "WRITE_CALENDAR"),
        tool("calendar.update_event", "Change an existing calendar event", SideEffect.WRITE, "event_id", "title?", "start?", "end?", permission = "WRITE_CALENDAR"),
        tool("contacts.search", "Look up a contact by name", SideEffect.READ, "query", permission = "READ_CONTACTS"),
        tool("contacts.get_details", "Phone numbers and email addresses of one contact", SideEffect.READ, "name", permission = "READ_CONTACTS"),
        tool("knowledge.search", "Search saved notes, saved facts and shared documents by meaning", SideEffect.READ, "query"),
        tool("memory.save", "Remember a fact about the user for later", SideEffect.WRITE, "text"),
        tool("notes.search", "Search your notes", SideEffect.READ, "query"),
        tool("notes.create", "Create a note", SideEffect.WRITE, "title", "body"),
        tool("notes.delete", "Delete a note", SideEffect.DELETE, "note_id"),
        tool("notes.update", "Change the title or text of a note", SideEffect.WRITE, "note_id", "title?", "body?"),
        tool("files.search", "Search folders you have shared", SideEffect.READ, "query"),
        tool("files.read_authorized_document", "Read a text document from a shared folder", SideEffect.READ, "path"),
        tool("alarm.set", "Open the clock app with an alarm", SideEffect.WRITE, "hour", "minute", "label?"),
        tool("timer.set", "Open the clock app with a timer", SideEffect.WRITE, "seconds", "label?"),
        tool("phone.dial", "Open the dialer with a number", SideEffect.COMMUNICATE, "number"),
        tool("web.search", "Search the web", SideEffect.READ, "query", network = true),
        tool("web.read_page", "Read a web page found by web.search", SideEffect.READ, "url", network = true),
        tool("messaging.prepare_message", "Open a messaging app with a draft. You press send", SideEffect.COMMUNICATE, "recipient", "body", "app?"),
    )

    fun byName(name: String): ToolSpec? = all.firstOrNull { it.name == name }
}
