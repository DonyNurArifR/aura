# T10: Four missing native tools
Read core/.../ToolCatalog.kt (entries already added), Tool.kt, Tools.kt, and app/src/main/kotlin/com/aura/app/{tools,data}.
Add, following the style and safety rules already in each file:
- CalendarTools.kt: calendar.update_event. Only given fields change; end must stay after start; Failure if no such event or no
  field given; verify by reading the row back.
- ContactsTools.kt: contacts.get_details by name: each match with its numbers and emails (max 5 contacts).
- NoteTools.kt + NotesDb.kt: notes.update. Only given fields; Failure if no such note.
- FileTools.kt: files.read_authorized_document. Resolve `path` only by walking persisted read grants by display name (same paths
  files.search prints). Never accept a URI or "..". Text types only (text/*, json, xml, markdown, csv); at most 4000 characters,
  say when truncated. Anything else -> Failure saying why.
Also extend app/src/androidTestLive/kotlin/com/aura/app/tools/ToolsDeviceTest.kt for the four tools (errors, and round trips for
calendar and notes; contacts details for the seeded contact).
No build, no git, no graphify.
