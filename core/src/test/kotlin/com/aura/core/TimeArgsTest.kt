package com.aura.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TimeArgsTest {
    private val zone = ZoneId.of("Asia/Jakarta")
    private fun ms(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    @Test fun dateOnlyCoversTheWholeDay() {
        assertEquals(ms("2026-12-21T00:00"), TimeArgs.start("2026-12-21", zone))
        assertEquals(ms("2026-12-22T00:00"), TimeArgs.end("2026-12-21", zone))
    }

    @Test fun dateTimeIsTakenAsLocal() {
        assertEquals(ms("2026-12-21T15:30"), TimeArgs.start("2026-12-21T15:30", zone))
        assertEquals(ms("2026-12-21T15:30"), TimeArgs.end("2026-12-21 15:30:00", zone))
    }

    @Test fun anythingElseIsRejected() {
        for (bad in listOf("", "tomorrow", "21/12/2026", "2026-13-01")) assertNull(TimeArgs.start(bad, zone), bad)
    }

    @Test fun freeSlotsSkipBusyTimeAndStayInWorkingHours() {
        val busy = listOf(ms("2026-12-21T09:00") to ms("2026-12-21T10:00"), ms("2026-12-21T09:30") to ms("2026-12-21T12:00"))
        val slots = TimeArgs.freeSlots(busy, ms("2026-12-21T00:00"), ms("2026-12-22T00:00"), 30, zone)
        assertEquals(listOf(ms("2026-12-21T12:00") to ms("2026-12-21T18:00")), slots)
        assertEquals(emptyList(), TimeArgs.freeSlots(busy, ms("2026-12-21T09:00"), ms("2026-12-21T12:00"), 30, zone))
    }
}
