package com.aura.app.tools

import android.provider.CalendarContract
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.BaseColumns
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import com.aura.core.TimeArgs
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private const val MAX_EVENTS = 30
private const val DENIED = "Calendar access is off. The user can allow it in Android Settings, Apps, AURA, Permissions."
private const val REPEATING = "This event repeats. Changing or deleting it here would affect the whole series, so do it in the calendar app."
private const val DATE_FORMAT = "YYYY-MM-DD or YYYY-MM-DDTHH:MM"

/** Calendar tools: read events, find free time, create and delete events. All run on Dispatchers.IO. */
fun calendarTools(context: Context, zone: () -> ZoneId = ZoneId::systemDefault): List<Tool> = listOf(
    CalendarTool(context, ToolCatalog.byName("calendar.get_events")!!, zone) { args, z -> getEvents(context, z, args) },
    CalendarTool(context, ToolCatalog.byName("calendar.find_free_slot")!!, zone) { args, z -> findFreeSlot(context, z, args) },
    CalendarTool(context, ToolCatalog.byName("calendar.create_event")!!, zone) { args, z -> createEvent(context, z, args) },
    CalendarTool(context, ToolCatalog.byName("calendar.delete_event")!!, zone) { args, _ -> deleteEvent(context, args) },
    CalendarTool(context, ToolCatalog.byName("calendar.update_event")!!, zone) { args, z -> updateEvent(context, z, args) },
)

private class CalendarTool(
    private val context: Context,
    override val spec: ToolSpec,
    private val zone: () -> ZoneId,
    private val body: suspend (Map<String, String>, ZoneId) -> ToolResult,
) : Tool {
    override suspend fun describe(args: Map<String, String>): String? = withContext(Dispatchers.IO) {
        val id = args["event_id"]?.toLongOrNull() ?: return@withContext null
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
        val columns = arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART)
        try {
            context.contentResolver.query(uri, columns, null, null, null)?.use { c ->
                if (!c.moveToFirst()) null
                else "Event: ${oneLine(c.getString(0).orEmpty())}, ${local(c.getLong(1), zone())}"
            }
        } catch (e: SecurityException) {
            null
        }
    }

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val granted = spec.platformPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return@withContext ToolResult.Failure(DENIED)
        try {
            body(args, zone())
        } catch (e: SecurityException) {
            // Permission revoked between the check above and the provider call.
            ToolResult.Failure(DENIED)
        }
    }
}

private fun getEvents(context: Context, zone: ZoneId, args: Map<String, String>): ToolResult {
    val from = instantArg(args, "from", zone) ?: return badTime("from")
    val to = instantArg(args, "to", zone, asEnd = true) ?: return badTime("to")
    if (to <= from) return ToolResult.Failure("Argument 'to' must be after 'from'.")
    val events = context.instances(from, to).take(MAX_EVENTS)
    if (events.isEmpty()) {
        return ToolResult.Success("No events between ${local(from, zone)} and ${local(to, zone)}.")
    }
    return ToolResult.Success(
        events.joinToString("\n") { "id=${it.id} | ${oneLine(it.title)} | ${local(it.start, zone)} - ${local(it.end, zone)}" },
    )
}

private fun findFreeSlot(context: Context, zone: ZoneId, args: Map<String, String>): ToolResult {
    val from = instantArg(args, "from", zone) ?: return badTime("from")
    val to = instantArg(args, "to", zone, asEnd = true) ?: return badTime("to")
    if (to <= from) return ToolResult.Failure("Argument 'to' must be after 'from'.")
    val minutes = args["minutes"]
        ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?.toIntOrNull()
        ?.takeIf { it > 0 }
        ?: return ToolResult.Failure("Argument 'minutes' must be a whole number of minutes, digits only.")
    // All-day and free-time events do not block a slot.
    val busy = context.instances(from, to)
        .filterNot { it.allDay || it.free }
        .map { it.start to it.end }
    val slots = TimeArgs.freeSlots(busy, from, to, minutes, zone)
    if (slots.isEmpty()) {
        return ToolResult.Success("No free slot of $minutes minutes between 09:00 and 18:00 in this range.")
    }
    return ToolResult.Success(slots.joinToString("\n") { "${local(it.first, zone)} - ${local(it.second, zone)}" })
}

private fun createEvent(context: Context, zone: ZoneId, args: Map<String, String>): ToolResult {
    val title = args["title"]?.trim()?.takeIf { it.isNotEmpty() }
        ?: return ToolResult.Failure("Argument 'title' must not be empty.")
    val start = instantArg(args, "start", zone) ?: return badTime("start")
    val end = instantArg(args, "end", zone, asEnd = true) ?: return badTime("end")
    if (end <= start) return ToolResult.Failure("Argument 'end' must be after 'start'.")
    val calendarId = context.primaryWritableCalendarId()
        ?: return ToolResult.Failure("No writable calendar is available on this device.")
    val values = ContentValues().apply {
        put(Events.CALENDAR_ID, calendarId)
        put(Events.TITLE, title)
        put(Events.DTSTART, start)
        put(Events.DTEND, end)
        put(Events.EVENT_TIMEZONE, zone.id)
    }
    val uri = context.contentResolver.insert(Events.CONTENT_URI, values)
        ?: return ToolResult.Failure("The calendar did not save the event.", retryable = true)
    val id = ContentUris.parseId(uri)
    // Success only once the provider returns the stored row with the same values.
    val verified = context.contentResolver.query(
        ContentUris.withAppendedId(Events.CONTENT_URI, id),
        arrayOf(Events.TITLE, Events.DTSTART, Events.DTEND),
        null, null, null,
    )?.use { c ->
        c.moveToFirst() && c.getString(0) == title && c.getLong(1) == start && c.getLong(2) == end
    } == true
    if (!verified) {
        return ToolResult.Failure("The event was written but could not be verified. Check the calendar before retrying.")
    }
    return ToolResult.Success("Created event id=$id | $title | ${local(start, zone)} - ${local(end, zone)}")
}

/** Changes only the fields that are present in [args]. Reads the row back to verify the stored values. */
private fun updateEvent(context: Context, zone: ZoneId, args: Map<String, String>): ToolResult {
    val id = args["event_id"]
        ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?.toLongOrNull()
        ?: return ToolResult.Failure("Argument 'event_id' must be the id returned by calendar.get_events, digits only.")
    val newTitle = args["title"]?.trim()
    if (newTitle != null && newTitle.isEmpty()) return ToolResult.Failure("Argument 'title' must not be empty.")
    val newStart = if ("start" in args) (instantArg(args, "start", zone) ?: return badTime("start")) else null
    val newEnd = if ("end" in args) (instantArg(args, "end", zone, asEnd = true) ?: return badTime("end")) else null
    if (newTitle == null && newStart == null && newEnd == null) {
        return ToolResult.Failure("Give at least one field to change: title, start or end.")
    }
    if (context.isRepeating(id)) return ToolResult.Failure(REPEATING)
    val current = context.readEvent(id) ?: return ToolResult.Failure("No event with id=$id was found.")
    val title = newTitle ?: current.first
    val start = newStart ?: current.second
    val end = newEnd ?: current.third
    if (end <= start) return ToolResult.Failure("Argument 'end' must be after 'start'.")

    val values = ContentValues().apply {
        newTitle?.let { put(Events.TITLE, it) }
        newStart?.let { put(Events.DTSTART, it) }
        newEnd?.let { put(Events.DTEND, it) }
    }
    val rows = context.contentResolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, id), values, null, null)
    if (rows == 0) return ToolResult.Failure("No event with id=$id was found.")

    // Success only once the provider returns the stored row with the expected values.
    if (context.readEvent(id) != Triple(title, start, end)) {
        return ToolResult.Failure("The event was written but could not be verified. Check the calendar before retrying.")
    }
    return ToolResult.Success("Updated event id=$id | ${title ?: "(no title)"} | ${local(start, zone)} - ${local(end, zone)}")
}

private fun deleteEvent(context: Context, args: Map<String, String>): ToolResult {
    val id = args["event_id"]
        ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?.toLongOrNull()
        ?: return ToolResult.Failure("Argument 'event_id' must be the id returned by calendar.get_events, digits only.")
    if (context.isRepeating(id)) return ToolResult.Failure(REPEATING)
    val rows = context.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null)
    return if (rows > 0) {
        ToolResult.Success("Deleted event id=$id.")
    } else {
        ToolResult.Failure("No event with id=$id was found.")
    }
}

private class Instance(
    val id: Long,
    val title: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val free: Boolean,
)

private val INSTANCE_COLUMNS = arrayOf(
    Instances.EVENT_ID,
    Instances.TITLE,
    Instances.BEGIN,
    Instances.END,
    Instances.ALL_DAY,
    Instances.AVAILABILITY,
)

/** Event instances overlapping [from, to), sorted by start. Closes the cursor. */
private fun Context.instances(from: Long, to: Long): List<Instance> {
    val cursor = Instances.query(contentResolver, INSTANCE_COLUMNS, from, to) ?: return emptyList()
    return cursor.use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    Instance(
                        id = c.getLong(0),
                        title = (c.getString(1) ?: "").ifBlank { "(no title)" },
                        start = c.getLong(2),
                        end = c.getLong(3),
                        allDay = c.getInt(4) != 0,
                        free = c.getInt(5) == Events.AVAILABILITY_FREE,
                    ),
                )
            }
        }.sortedBy { it.start }
    }
}

/** True when the event has a repeat rule, so a change or delete would reach every occurrence. */
private fun Context.isRepeating(id: Long): Boolean =
    contentResolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, id), arrayOf(Events.RRULE), null, null, null)
        ?.use { c -> c.moveToFirst() && !c.getString(0).isNullOrEmpty() } == true

/** Title, start and end of one event row, or null if no row has [id]. */
private fun Context.readEvent(id: Long): Triple<String?, Long, Long>? =
    contentResolver.query(
        ContentUris.withAppendedId(Events.CONTENT_URI, id),
        arrayOf(Events.TITLE, Events.DTSTART, Events.DTEND),
        null, null, null,
    )?.use { c -> if (c.moveToFirst()) Triple(c.getString(0), c.getLong(1), c.getLong(2)) else null }

/** Id of the primary visible calendar the user can write to, or null if there is none. */
private fun Context.primaryWritableCalendarId(): Long? {
    val selection = "${Calendars.VISIBLE} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}"
    return contentResolver.query(
        Calendars.CONTENT_URI,
        arrayOf(BaseColumns._ID),
        selection,
        null,
        "${Calendars.IS_PRIMARY} DESC",
    )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
}

/** Parses a date argument. A bare date as an end means through that day. Null if missing or malformed. */
private fun instantArg(args: Map<String, String>, name: String, zone: ZoneId, asEnd: Boolean = false): Long? {
    val text = args[name] ?: return null
    return if (asEnd) TimeArgs.end(text, zone) else TimeArgs.start(text, zone)
}

private fun badTime(name: String): ToolResult.Failure =
    ToolResult.Failure("Argument '$name' must be a local date or date-time as $DATE_FORMAT.")

private fun local(millis: Long, zone: ZoneId): String =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone).truncatedTo(ChronoUnit.MINUTES).toString()
