# T7: Native calendar and contacts tools (live build)
Read core/.../Tool.kt, Tools.kt, ToolCatalog.kt, TimeArgs.kt first. Create in app/src/main/kotlin/com/aura/app/tools/:
- CalendarTools.kt: `fun calendarTools(context: Context, zone: () -> ZoneId = ZoneId::systemDefault): List<Tool>`
  calendar.get_events (CalendarContract.Instances; each line "id=<eventId> | <title> | <start> - <end>", local ISO, max 30),
  calendar.find_free_slot (TimeArgs.freeSlots over the same query; ignore all-day/free events),
  calendar.create_event (insert into Events in the primary visible writable calendar; verify by reading the row back),
  calendar.delete_event (delete by id; Failure if 0 rows).
- ContactsTools.kt: `fun contactsTools(context: Context): List<Tool>`
  contacts.search (CommonDataKinds.Phone filtered by name; "<name> | <number>", max 10).

Each Tool: spec = ToolCatalog.byName(...)!!. Check the runtime permission first; if missing return
ToolResult.Failure("Calendar permission is not granted. Allow it in Settings, Tool permissions.") (contacts likewise).
Bad date or number -> Failure naming the argument and the expected format. end must be after start.
Work on Dispatchers.IO. Close cursors with use{}. Never log personal data. Success only after the provider confirms.
Do not edit other files, no build, no git, no graphify.
