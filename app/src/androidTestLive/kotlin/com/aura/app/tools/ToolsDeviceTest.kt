package com.aura.app.tools

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.os.ParcelFileDescriptor
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.view.KeyEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aura.app.MainActivity
import com.aura.app.data.NotesDb
import com.aura.core.Tool
import com.aura.core.ToolResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/**
 * Real native tools on a device. Every write is checked through ContentResolver or the
 * notes database, not only through the tool's result text. Dates are in 2031 and the
 * calendar tools use UTC so the expected epoch values are exact.
 */
@RunWith(AndroidJUnit4::class)
class ToolsDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver
    private val uiAutomation = instrumentation.uiAutomation
    private val zone: ZoneId = ZoneId.of("UTC")

    private val localAccount = "aura-test-local-${token()}"
    private var localCalendarId: Long = -1L
    private val createdEventIds = mutableListOf<Long>()
    private val createdNoteIds = mutableListOf<Long>()
    private val seededContactAccount = "com.aura.test"
    private val seededRawIds = mutableListOf<Long>()
    private var notesDb: NotesDb? = null

    private fun tool(list: List<Tool>, name: String): Tool =
        list.first { it.spec.name == name }

    private fun Tool.run(args: Map<String, String>): ToolResult = runBlocking { execute(args) }

    private fun ToolResult.summary(): String = when (this) {
        is ToolResult.Success -> summary
        is ToolResult.HandedOff -> summary
        is ToolResult.Failure -> message
    }

    private fun idFrom(summary: String): Long =
        Regex("id=(\\d+)").find(summary)?.groupValues?.get(1)?.toLong()
            ?: fail("No id= in summary: $summary").let { error("unreachable") }

    private fun epoch(local: String): Long =
        LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private fun token(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    private fun eventRowCount(title: String): Int =
        resolver.query(Events.CONTENT_URI, arrayOf(Events._ID), "${Events.TITLE} = ?", arrayOf(title), null)
            ?.use { it.count } ?: -1

    private fun eventRow(id: Long): Triple<String, Long, Long>? =
        resolver.query(
            ContentUris.withAppendedId(Events.CONTENT_URI, id),
            arrayOf(Events.TITLE, Events.DTSTART, Events.DTEND),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) Triple(c.getString(0), c.getLong(1), c.getLong(2)) else null }

    private fun shell(command: String): String {
        val pfd: ParcelFileDescriptor = uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }

    private fun insertLocalCalendar(): Long {
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, localAccount)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, localAccount)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, localAccount)
            put(Calendars.CALENDAR_DISPLAY_NAME, "AURA device test")
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, "UTC")
            put(Calendars.OWNER_ACCOUNT, localAccount)
        }
        val inserted = resolver.insert(uri, values) ?: fail("Local calendar insert returned null").let { error("unreachable") }
        return ContentUris.parseId(inserted)
    }

    private fun deleteLocalCalendar() {
        if (localCalendarId < 0) return
        resolver.delete(
            Events.CONTENT_URI,
            "${Events.CALENDAR_ID} = ?",
            arrayOf(localCalendarId.toString()),
        )
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, localAccount)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        resolver.delete(uri, "${Calendars._ID} = ?", arrayOf(localCalendarId.toString()))
    }

    private fun seededRawContactIds(): List<Long> =
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.ACCOUNT_TYPE} = ?",
            arrayOf(seededContactAccount),
            null,
        )?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } } ?: emptyList()

    private fun deleteSeededContacts() {
        // Sync-adapter form hard-deletes; a plain delete only sets DELETED=1 and leaves the row.
        seededRawContactIds().forEach {
            shell("content delete --uri content://com.android.contacts/raw_contacts/$it" +
                "?caller_is_syncadapter=true&account_name=aura-test&account_type=$seededContactAccount")
        }
        seededRawIds.clear()
    }

    private fun pressHome() {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_HOME)
    }

    @Before
    fun setUp() {
        val pkg = context.packageName
        uiAutomation.grantRuntimePermission(pkg, Manifest.permission.READ_CALENDAR)
        uiAutomation.grantRuntimePermission(pkg, Manifest.permission.WRITE_CALENDAR)
        uiAutomation.grantRuntimePermission(pkg, Manifest.permission.READ_CONTACTS)
        deleteSeededContacts() // leftovers from an interrupted run
        localCalendarId = insertLocalCalendar()
    }

    @After
    fun tearDown() {
        createdEventIds.forEach { id ->
            resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null)
        }
        deleteLocalCalendar()
        deleteSeededContacts()
        notesDb?.let { db ->
            createdNoteIds.forEach { id ->
                db.writableDatabase.delete("notes", "id = ?", arrayOf(id.toString()))
            }
            db.close()
        }
        notesDb = null
    }

    // ---- calendar ----

    @Test
    fun calendar_create_get_delete_round_trip() {
        val tools = calendarTools(context) { zone }
        val title = "aura test ${token()}"

        val created = tool(tools, "calendar.create_event").run(
            mapOf("title" to title, "start" to "2031-06-02T10:00", "end" to "2031-06-02T11:00"),
        )
        assertTrue("create should be Success, was $created", created is ToolResult.Success)
        val id = idFrom(created.summary())
        createdEventIds += id

        val row = eventRow(id)
        assertEquals("event row missing for id=$id", Triple(title, epoch("2031-06-02T10:00"), epoch("2031-06-02T11:00")), row)

        val listed = tool(tools, "calendar.get_events").run(
            mapOf("from" to "2031-06-02T00:00", "to" to "2031-06-02T23:59"),
        )
        assertTrue("get_events should be Success, was $listed", listed is ToolResult.Success)
        assertTrue("get_events does not list id=$id: ${listed.summary()}", listed.summary().contains("id=$id | $title |"))

        val deleted = tool(tools, "calendar.delete_event").run(mapOf("event_id" to id.toString()))
        assertTrue("delete should be Success, was $deleted", deleted is ToolResult.Success)
        assertEquals("event row still present after delete", null, eventRow(id))
        createdEventIds.remove(id)

        val again = tool(tools, "calendar.delete_event").run(mapOf("event_id" to id.toString()))
        assertTrue("second delete should be Failure, was $again", again is ToolResult.Failure)
    }

    @Test
    fun calendar_create_rejects_bad_date_and_writes_nothing() {
        val tools = calendarTools(context) { zone }
        val title = "aura bad date ${token()}"
        val result = tool(tools, "calendar.create_event").run(
            mapOf("title" to title, "start" to "next tuesday", "end" to "2031-06-02T11:00"),
        )
        assertTrue("bad date should be Failure, was $result", result is ToolResult.Failure)
        assertEquals("a row was written for a bad date", 0, eventRowCount(title))
    }

    @Test
    fun calendar_create_rejects_end_not_after_start_and_writes_nothing() {
        val tools = calendarTools(context) { zone }
        val title = "aura reversed ${token()}"
        val result = tool(tools, "calendar.create_event").run(
            mapOf("title" to title, "start" to "2031-06-04T12:00", "end" to "2031-06-04T11:00"),
        )
        assertTrue("end<=start should be Failure, was $result", result is ToolResult.Failure)
        assertEquals("a row was written for end<=start", 0, eventRowCount(title))
    }

    @Test
    fun calendar_get_events_rejects_range_ending_before_start() {
        val tools = calendarTools(context) { zone }
        val result = tool(tools, "calendar.get_events").run(
            mapOf("from" to "2031-06-05T10:00", "to" to "2031-06-05T09:00"),
        )
        assertTrue("to<=from should be Failure, was $result", result is ToolResult.Failure)
    }

    @Test
    fun calendar_find_free_slot_skips_busy_time() {
        val tools = calendarTools(context) { zone }
        val busyTitle = "aura busy ${token()}"
        val busy = tool(tools, "calendar.create_event").run(
            mapOf("title" to busyTitle, "start" to "2031-06-03T10:00", "end" to "2031-06-03T11:00"),
        )
        assertTrue("setup create should be Success, was $busy", busy is ToolResult.Success)
        createdEventIds += idFrom(busy.summary())

        val result = tool(tools, "calendar.find_free_slot").run(
            mapOf("from" to "2031-06-03T09:00", "to" to "2031-06-03T18:00", "minutes" to "30"),
        )
        assertTrue("find_free_slot should be Success, was $result", result is ToolResult.Success)
        val text = result.summary()
        assertTrue("09:00-10:00 gap missing: $text", text.contains("2031-06-03T09:00 - 2031-06-03T10:00"))
        assertTrue("11:00-18:00 gap missing: $text", text.contains("2031-06-03T11:00 - 2031-06-03T18:00"))
        assertFalse("busy 10:00-11:00 offered as free: $text", text.contains("2031-06-03T10:00 - 2031-06-03T11:00"))
    }

    @Test
    fun calendar_find_free_slot_rejects_bad_minutes() {
        val tools = calendarTools(context) { zone }
        val tool = tool(tools, "calendar.find_free_slot")
        for (bad in listOf("0", "half", "-5", "")) {
            val result = tool.run(mapOf("from" to "2031-06-06T09:00", "to" to "2031-06-06T18:00", "minutes" to bad))
            assertTrue("minutes='$bad' should be Failure, was $result", result is ToolResult.Failure)
        }
    }

    @Test
    fun calendar_repeating_event_is_not_changed_or_deleted_here() {
        val tools = calendarTools(context) { zone }
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, localCalendarId)
            put(Events.TITLE, "aura repeating ${token()}")
            put(Events.DTSTART, epoch("2031-06-09T10:00"))
            put(Events.DURATION, "PT1H")
            put(Events.RRULE, "FREQ=WEEKLY")
            put(Events.EVENT_TIMEZONE, "UTC")
        }
        val id = ContentUris.parseId(context.contentResolver.insert(Events.CONTENT_URI, values)!!)
        createdEventIds += id

        val deleted = tool(tools, "calendar.delete_event").run(mapOf("event_id" to id.toString()))
        assertTrue("delete of a repeating event should be Failure, was $deleted", deleted is ToolResult.Failure)
        assertTrue("the refusal should say it repeats: ${deleted.summary()}", deleted.summary().contains("repeats"))

        val updated = tool(tools, "calendar.update_event").run(mapOf("event_id" to id.toString(), "title" to "changed"))
        assertTrue("update of a repeating event should be Failure, was $updated", updated is ToolResult.Failure)

        val stillThere = context.contentResolver.query(
            ContentUris.withAppendedId(Events.CONTENT_URI, id), arrayOf(Events.TITLE, Events.DELETED), null, null, null,
        )?.use { if (it.moveToFirst()) it.getString(0) to it.getInt(1) else null }
        assertTrue("the series was changed or deleted: $stillThere", stillThere != null && stillThere.second == 0 && stillThere.first.startsWith("aura repeating"))
    }

    @Test
    fun calendar_delete_unknown_event_is_failure() {
        val tools = calendarTools(context) { zone }
        val result = tool(tools, "calendar.delete_event").run(mapOf("event_id" to "987654321"))
        assertTrue("unknown id should be Failure, was $result", result is ToolResult.Failure)
    }

    @Test
    fun calendar_update_round_trip_changes_only_given_fields() {
        val tools = calendarTools(context) { zone }
        val update = tool(tools, "calendar.update_event")
        val title = "aura update ${token()}"

        val created = tool(tools, "calendar.create_event").run(
            mapOf("title" to title, "start" to "2031-06-07T10:00", "end" to "2031-06-07T11:00"),
        )
        assertTrue("setup create should be Success, was $created", created is ToolResult.Success)
        val id = idFrom(created.summary())
        createdEventIds += id

        val moved = update.run(mapOf("event_id" to id.toString(), "title" to "$title moved", "end" to "2031-06-07T12:00"))
        assertTrue("update should be Success, was $moved", moved is ToolResult.Success)
        assertEquals(
            "row not updated for title and end",
            Triple("$title moved", epoch("2031-06-07T10:00"), epoch("2031-06-07T12:00")),
            eventRow(id),
        )

        val retitled = update.run(mapOf("event_id" to id.toString(), "title" to "$title again"))
        assertTrue("title-only update should be Success, was $retitled", retitled is ToolResult.Success)
        assertEquals(
            "title-only update changed the times",
            Triple("$title again", epoch("2031-06-07T10:00"), epoch("2031-06-07T12:00")),
            eventRow(id),
        )
    }

    @Test
    fun calendar_update_rejects_bad_input_and_writes_nothing() {
        val tools = calendarTools(context) { zone }
        val update = tool(tools, "calendar.update_event")
        val title = "aura update bad ${token()}"

        val created = tool(tools, "calendar.create_event").run(
            mapOf("title" to title, "start" to "2031-06-08T10:00", "end" to "2031-06-08T11:00"),
        )
        assertTrue("setup create should be Success, was $created", created is ToolResult.Success)
        val id = idFrom(created.summary())
        createdEventIds += id
        val before = Triple(title, epoch("2031-06-08T10:00"), epoch("2031-06-08T11:00"))

        val endBeforeStart = update.run(mapOf("event_id" to id.toString(), "end" to "2031-06-08T09:00"))
        assertTrue("end before start should be Failure, was $endBeforeStart", endBeforeStart is ToolResult.Failure)
        val startAfterEnd = update.run(mapOf("event_id" to id.toString(), "start" to "2031-06-08T12:00"))
        assertTrue("start after end should be Failure, was $startAfterEnd", startAfterEnd is ToolResult.Failure)
        val noField = update.run(mapOf("event_id" to id.toString()))
        assertTrue("no field given should be Failure, was $noField", noField is ToolResult.Failure)
        val badDate = update.run(mapOf("event_id" to id.toString(), "start" to "next tuesday"))
        assertTrue("bad date should be Failure, was $badDate", badDate is ToolResult.Failure)
        for (bad in listOf("", "abc", "12x")) {
            val result = update.run(mapOf("event_id" to bad, "title" to "x"))
            assertTrue("event_id='$bad' should be Failure, was $result", result is ToolResult.Failure)
        }
        assertEquals("a rejected update changed the row", before, eventRow(id))

        val unknown = update.run(mapOf("event_id" to "987654321", "title" to "x"))
        assertTrue("unknown id should be Failure, was $unknown", unknown is ToolResult.Failure)
    }

    // ---- contacts ----

    @Test
    fun contacts_search_empty_query_is_failure() {
        val tool = tool(contactsTools(context), "contacts.search")
        assertTrue(tool.run(mapOf("query" to "")) is ToolResult.Failure)
        assertTrue(tool.run(mapOf("query" to "   ")) is ToolResult.Failure)
    }

    @Test
    fun contacts_search_unknown_name_is_no_match_success() {
        val tool = tool(contactsTools(context), "contacts.search")
        val result = tool.run(mapOf("query" to "nobody-${token()}"))
        assertTrue("unknown name should be Success, was $result", result is ToolResult.Success)
        assertEquals("No contact with a phone number matches that name.", result.summary())
    }

    /** Seeds one contact with a name and a phone number through the shell and returns the name. */
    private fun seedContact(name: String, number: String) {
        // UiAutomation shell commands are split on whitespace, not run by a shell: no spaces or quotes in values.
        shell("content insert --uri content://com.android.contacts/raw_contacts " +
            "--bind account_type:s:$seededContactAccount --bind account_name:s:aura-test")
        val rawId = seededRawContactIds().maxOrNull()
            ?: fail("raw contact was not created").let { error("unreachable") }
        seededRawIds += rawId
        shell("content insert --uri content://com.android.contacts/data " +
            "--bind raw_contact_id:i:$rawId --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:$name")
        shell("content insert --uri content://com.android.contacts/data " +
            "--bind raw_contact_id:i:$rawId --bind mimetype:s:vnd.android.cursor.item/phone_v2 " +
            "--bind data1:s:$number --bind data2:i:2")
    }

    @Test
    fun contacts_search_finds_seeded_contact_and_provider_has_it() {
        val name = "AuraSeed${token()}"
        val number = "+15555550123"
        seedContact(name, number)

        val stored = resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER),
            "${Phone.DISPLAY_NAME_PRIMARY} = ?",
            arrayOf(name),
            null,
        )?.use { c -> if (c.moveToFirst()) c.getString(1) else null }
        assertEquals("seeded contact not in ContactsProvider", number, stored)

        val result = tool(contactsTools(context), "contacts.search").run(mapOf("query" to name))
        assertTrue("search should be Success, was $result", result is ToolResult.Success)
        assertTrue("search result lacks seeded contact: ${result.summary()}",
            result.summary().contains("$name | $number"))
    }

    @Test
    fun contacts_get_details_empty_name_is_failure() {
        val tool = tool(contactsTools(context), "contacts.get_details")
        assertTrue(tool.run(mapOf("name" to "")) is ToolResult.Failure)
        assertTrue(tool.run(mapOf("name" to "   ")) is ToolResult.Failure)
    }

    @Test
    fun contacts_get_details_unknown_name_is_no_match_success() {
        val tool = tool(contactsTools(context), "contacts.get_details")
        val result = tool.run(mapOf("name" to "nobody-${token()}"))
        assertTrue("unknown name should be Success, was $result", result is ToolResult.Success)
        assertEquals("No contact matches that name.", result.summary())
    }

    @Test
    fun contacts_get_details_lists_seeded_contact_numbers() {
        val name = "AuraDetail${token()}"
        val number = "+15555550124"
        seedContact(name, number)

        val result = tool(contactsTools(context), "contacts.get_details").run(mapOf("name" to name))
        assertTrue("get_details should be Success, was $result", result is ToolResult.Success)
        assertTrue("details lack seeded number: ${result.summary()}",
            result.summary().contains("$name | phone: $number | email: none"))
    }

    // ---- notes ----

    private fun notesTools(): Pair<NotesDb, List<Tool>> {
        val db = NotesDb(context)
        notesDb = db
        return db to noteTools(db)
    }

    private fun noteRow(db: NotesDb, id: Long): Pair<String, String>? =
        db.readableDatabase.rawQuery("SELECT title, body FROM notes WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) c.getString(0) to c.getString(1) else null
        }

    private fun noteRowExists(db: NotesDb, id: Long): Boolean =
        db.readableDatabase.rawQuery("SELECT title, body FROM notes WHERE id = ?", arrayOf(id.toString())).use {
            it.moveToFirst()
        }

    @Test
    fun notes_create_search_delete_round_trip() {
        val (db, tools) = notesTools()
        val word = "zkword${token()}"

        val created = tool(tools, "notes.create").run(
            mapOf("title" to "Device test $word", "body" to "Body text $word"),
        )
        assertTrue("create should be Success, was $created", created is ToolResult.Success)
        val id = idFrom(created.summary())
        createdNoteIds += id

        val row = db.readableDatabase.rawQuery("SELECT title, body FROM notes WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) c.getString(0) to c.getString(1) else null
        }
        assertEquals("note row not stored", "Device test $word" to "Body text $word", row)

        val found = tool(tools, "notes.search").run(mapOf("query" to word))
        assertTrue("search should be Success, was $found", found is ToolResult.Success)
        assertTrue("search does not return id=$id: ${found.summary()}", found.summary().contains("id=$id |"))

        val deleted = tool(tools, "notes.delete").run(mapOf("note_id" to id.toString()))
        assertTrue("delete should be Success, was $deleted", deleted is ToolResult.Success)
        assertFalse("note row still present after delete", noteRowExists(db, id))
        createdNoteIds.remove(id)

        val after = tool(tools, "notes.search").run(mapOf("query" to word))
        assertEquals("No matching notes.", after.summary())

        val again = tool(tools, "notes.delete").run(mapOf("note_id" to id.toString()))
        assertTrue("second delete should be Failure, was $again", again is ToolResult.Failure)
    }

    @Test
    fun notes_update_round_trip_changes_only_given_fields() {
        val (db, tools) = notesTools()
        val word = "zkupd${token()}"

        val created = tool(tools, "notes.create").run(
            mapOf("title" to "Update $word", "body" to "old $word"),
        )
        assertTrue("setup create should be Success, was $created", created is ToolResult.Success)
        val id = idFrom(created.summary())
        createdNoteIds += id

        val update = tool(tools, "notes.update")
        val retitled = update.run(mapOf("note_id" to id.toString(), "title" to "Updated $word"))
        assertTrue("title update should be Success, was $retitled", retitled is ToolResult.Success)
        assertEquals("title not updated, body changed", "Updated $word" to "old $word", noteRow(db, id))

        val rewritten = update.run(mapOf("note_id" to id.toString(), "body" to "new $word"))
        assertTrue("body update should be Success, was $rewritten", rewritten is ToolResult.Success)
        assertEquals("body not updated, title changed", "Updated $word" to "new $word", noteRow(db, id))

        val unknown = update.run(mapOf("note_id" to "987654321", "title" to "x"))
        assertTrue("unknown note should be Failure, was $unknown", unknown is ToolResult.Failure)
        val noField = update.run(mapOf("note_id" to id.toString()))
        assertTrue("no field given should be Failure, was $noField", noField is ToolResult.Failure)
        val blankTitle = update.run(mapOf("note_id" to id.toString(), "title" to "   "))
        assertTrue("blank title should be Failure, was $blankTitle", blankTitle is ToolResult.Failure)
        assertEquals("a rejected update changed the note", "Updated $word" to "new $word", noteRow(db, id))
    }

    @Test
    fun notes_search_treats_sql_wildcards_literally() {
        val (_, tools) = notesTools()
        val word = "zkwild${token()}"
        val created = tool(tools, "notes.create").run(
            mapOf("title" to "Wildcard $word", "body" to "plain text"),
        )
        assertTrue("setup create should be Success, was $created", created is ToolResult.Success)
        val id = idFrom(created.summary())
        createdNoteIds += id

        val search = tool(tools, "notes.search")
        for (wild in listOf("%", "_", "%%", "_%_")) {
            val result = search.run(mapOf("query" to wild))
            assertTrue("query '$wild' should be Success, was $result", result is ToolResult.Success)
            assertFalse("wildcard '$wild' matched our note: ${result.summary()}",
                result.summary().contains("id=$id |"))
        }
    }

    // ---- files ----

    @Test
    fun files_search_without_shared_folder_is_failure() {
        val result = tool(fileTools(context), "files.search").run(mapOf("query" to "anything"))
        assertTrue("no shared folder should be Failure, was $result", result is ToolResult.Failure)
    }

    @Test
    fun files_read_authorized_document_rejects_bad_paths() {
        val read = tool(fileTools(context), "files.read_authorized_document")
        for (bad in listOf(
            "",
            "   ",
            "content://com.android.externalstorage.documents/tree/primary%3ADocs",
            "file:///etc/passwd",
            "https://example.com/a.txt",
            "/etc/passwd",
            "../secret.txt",
            "docs/../secret.txt",
            "docs\\..\\secret.txt",
        )) {
            val result = read.run(mapOf("path" to bad))
            assertTrue("path='$bad' should be Failure, was $result", result is ToolResult.Failure)
        }
    }

    @Test
    fun files_read_authorized_document_without_grant_is_failure() {
        // No folder is shared in the test app, so even a well-formed name must be refused.
        val result = tool(fileTools(context), "files.read_authorized_document").run(mapOf("path" to "notes.txt"))
        assertTrue("no shared folder should be Failure, was $result", result is ToolResult.Failure)
    }

    // ---- phone and messaging ----

    @Test
    fun phone_dial_rejects_invalid_number() {
        val dial = tool(commsTools(context) { true }, "phone.dial")
        assertTrue(dial.run(mapOf("number" to "call mom")) is ToolResult.Failure)
        assertTrue(dial.run(mapOf("number" to "")) is ToolResult.Failure)
        assertTrue(dial.run(mapOf("number" to "+")) is ToolResult.Failure)
    }

    @Test
    fun phone_dial_background_is_failure() {
        val dial = tool(commsTools(context) { false }, "phone.dial")
        val result = dial.run(mapOf("number" to "+15555550123"))
        assertTrue("isForeground=false should be Failure, was $result", result is ToolResult.Failure)
    }

    @Test
    fun phone_dial_in_foreground_is_handed_off() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            val dial = tool(commsTools(context) { true }, "phone.dial")
            val result = dial.run(mapOf("number" to "+15555550123"))
            assertTrue("foreground dial should be HandedOff, was $result", result is ToolResult.HandedOff)
            assertFalse(result is ToolResult.Success)
        } finally {
            pressHome()
            scenario.close()
        }
    }

    @Test
    fun messaging_prepare_rejects_bad_input() {
        val prepare = tool(commsTools(context) { true }, "messaging.prepare_message")
        assertTrue(prepare.run(mapOf("recipient" to "bob", "body" to "hi")) is ToolResult.Failure)
        assertTrue(prepare.run(mapOf("recipient" to "+15555550123", "body" to "   ")) is ToolResult.Failure)
        assertTrue(prepare.run(mapOf("recipient" to "+15555550123", "body" to "hi", "app" to "telegram")) is ToolResult.Failure)
    }

    @Test
    fun messaging_prepare_background_is_failure() {
        val prepare = tool(commsTools(context) { false }, "messaging.prepare_message")
        val result = prepare.run(mapOf("recipient" to "+15555550123", "body" to "hi", "app" to "sms"))
        assertTrue("isForeground=false should be Failure, was $result", result is ToolResult.Failure)
    }

    @Test
    fun messaging_prepare_in_foreground_is_handed_off() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            val prepare = tool(commsTools(context) { true }, "messaging.prepare_message")
            val result = prepare.run(mapOf("recipient" to "+15555550123", "body" to "device test", "app" to "sms"))
            assertTrue("foreground sms should be HandedOff, was $result", result is ToolResult.HandedOff)
            assertFalse(result is ToolResult.Success)
        } finally {
            pressHome()
            scenario.close()
        }
    }

    @Test
    fun messaging_whatsapp_is_a_failure_when_whatsapp_is_not_installed() {
        val installed = runCatching { context.packageManager.getPackageInfo("com.whatsapp", 0) }.isSuccess
        org.junit.Assume.assumeFalse("WhatsApp is installed on this device", installed)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            val prepare = tool(commsTools(context) { true }, "messaging.prepare_message")
            val result = prepare.run(mapOf("recipient" to "+15555550123", "body" to "device test", "app" to "whatsapp"))
            assertTrue("a missing WhatsApp must be Failure, was $result", result is ToolResult.Failure)
            assertTrue(result.summary().contains("WhatsApp"))
        } finally {
            pressHome()
            scenario.close()
        }
    }
}
