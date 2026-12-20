package com.aura.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** Date arguments as the model is told to write them, and free-time arithmetic. */
object TimeArgs {
    fun start(text: String, zone: ZoneId): Long? = parse(text, zone, dayOffset = 0)

    /** A bare date as an end means "through that day". */
    fun end(text: String, zone: ZoneId): Long? = parse(text, zone, dayOffset = 1)

    private fun parse(text: String, zone: ZoneId, dayOffset: Long): Long? = try {
        val value = text.trim().replace(' ', 'T')
        val local = if ('T' in value) LocalDateTime.parse(value) else LocalDate.parse(value).plusDays(dayOffset).atStartOfDay()
        local.atZone(zone).toInstant().toEpochMilli()
    } catch (e: DateTimeParseException) {
        null
    }

    /** Gaps of at least [minutes] between 09:00 and 18:00, within [from, to). */
    fun freeSlots(busy: List<Pair<Long, Long>>, from: Long, to: Long, minutes: Int, zone: ZoneId): List<Pair<Long, Long>> {
        val need = minutes * 60_000L
        val result = mutableListOf<Pair<Long, Long>>()
        var day = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        while (day.atStartOfDay(zone).toInstant().toEpochMilli() < to) {
            fun at(hour: Int) = day.atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()
            var cursor = maxOf(at(9), from)
            val close = minOf(at(18), to)
            for ((begin, finish) in busy.sortedBy { it.first }) {
                if (finish <= cursor || begin >= close) continue
                if (begin - cursor >= need) result += cursor to begin
                cursor = maxOf(cursor, finish)
            }
            if (close - cursor >= need) result += cursor to close
            day = day.plusDays(1)
        }
        return result
    }
}
