package com.aura.core

/** Every tool AURA knows about. Platform adapters implement them; this list is portable. */
object ToolCatalog {
    private fun tool(name: String, description: String, effect: SideEffect, vararg params: String, permission: String? = null) =
        ToolSpec(
            name = name,
            description = description,
            sideEffect = effect,
            // A trailing "?" marks an optional parameter.
            params = params.map { ParamSpec(it.removeSuffix("?"), it.removeSuffix("?"), required = !it.endsWith("?")) },
            platformPermissions = listOfNotNull(permission?.let { "android.permission.$it" }),
        )

    val all: List<ToolSpec> = listOf(
        tool("calendar.get_events", "Read events in a date range", SideEffect.READ, "from", "to", permission = "READ_CALENDAR"),
        tool("calendar.find_free_slot", "Find free time in a date range", SideEffect.READ, "from", "to", "minutes", permission = "READ_CALENDAR"),
        tool("calendar.create_event", "Create a calendar event", SideEffect.WRITE, "title", "start", "end", permission = "WRITE_CALENDAR"),
        tool("calendar.delete_event", "Delete a calendar event", SideEffect.DELETE, "event_id", permission = "WRITE_CALENDAR"),
        tool("contacts.search", "Look up a contact by name", SideEffect.READ, "query", permission = "READ_CONTACTS"),
        tool("notes.search", "Search your notes", SideEffect.READ, "query"),
        tool("notes.create", "Create a note", SideEffect.WRITE, "title", "body"),
        tool("notes.delete", "Delete a note", SideEffect.DELETE, "note_id"),
        tool("files.search", "Search folders you have shared", SideEffect.READ, "query"),
        tool("phone.dial", "Open the dialer with a number", SideEffect.COMMUNICATE, "number"),
        tool("messaging.prepare_message", "Open a messaging app with a draft. You press send", SideEffect.COMMUNICATE, "to", "body", "app?"),
    )

    fun byName(name: String): ToolSpec? = all.firstOrNull { it.name == name }
}
