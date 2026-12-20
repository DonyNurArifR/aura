# T8: Notes, files, dialer and message tools (live build)
Read core/.../Tool.kt, Tools.kt, ToolCatalog.kt first. Create in app/src/main/kotlin/com/aura/app/:
- data/NotesDb.kt: `class NotesDb(context: Context)` on SQLiteOpenHelper (db "aura.db", table notes(id, title, body, updated)).
  search(query) returns up to 10 notes matching any word (parameterised LIKE, never string-concatenated SQL),
  create(title, body): Long, delete(id): Boolean, count(): Int.
- tools/NoteTools.kt: `fun noteTools(db: NotesDb): List<Tool>` for notes.search / create / delete.
  Search lines: "id=<id> | <title> | <first 400 chars of body>".
- tools/FileTools.kt: `fun fileTools(context: Context): List<Tool>` for files.search. Search only trees the user granted
  (contentResolver.persistedUriPermissions, DocumentsContract child queries, depth <= 4, max 20 matches by file name).
  No grant -> Failure("No folder is shared with AURA. Share one in Memory.").
- tools/CommsTools.kt: `fun commsTools(context: Context, isForeground: () -> Boolean): List<Tool>`
  phone.dial: ACTION_DIAL tel: (number must be digits, spaces, + - ( ) only). Never ACTION_CALL.
  messaging.prepare_message: args recipient, body, app? ("whatsapp" -> https://wa.me/<digits>?text=, default "sms" ->
  ACTION_SENDTO smsto: with sms_body). Both return ToolResult.HandedOff, never Success. Not foreground or
  ActivityNotFoundException -> Failure. FLAG_ACTIVITY_NEW_TASK.

Each Tool: spec = ToolCatalog.byName(...)!!. Work off the main thread for db/file queries. No personal data in logs.
Do not edit other files, no build, no git, no graphify.
