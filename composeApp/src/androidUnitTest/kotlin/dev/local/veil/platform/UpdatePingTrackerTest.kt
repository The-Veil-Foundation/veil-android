package dev.local.veil.platform

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UpdatePingTrackerTest {

    private class MemoryStore : UpdatePingTracker.Store {
        private val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putStrings(entries: Map<String, String>) {
            map.putAll(entries)
        }
    }

    private fun utcMillis(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun firstPingEmitsAllPeriodsAndDeduplicatesSameDay() {
        val tracker = UpdatePingTracker(MemoryStore())
        val morning = UpdatePingTracker.periods(utcMillis("2026-12-19T08:00:00Z"))
        val evening = UpdatePingTracker.periods(utcMillis("2026-12-19T23:55:00Z"))

        assertEquals(
            UpdatePingTracker.Periods(day = "2026-12-19", week = "2026-W51", month = "2026-12"),
            morning,
        )
        assertEquals("d,w,m", tracker.pendingHeader(morning))

        // If the request fails, nothing is marked counted and retry still emits d,w,m.
        assertEquals("d,w,m", tracker.pendingHeader(morning))

        tracker.markCounted(morning)
        assertNull(tracker.pendingHeader(morning))
        assertNull(tracker.pendingHeader(evening))
    }

    @Test
    fun nextDayInSameWeekEmitsOnlyDay() {
        val tracker = UpdatePingTracker(MemoryStore())
        // Saturday 2026-12-19 and Sunday 2026-12-20 are both ISO week 2026-W51.
        val saturday = UpdatePingTracker.periods(utcMillis("2026-12-19T12:00:00Z"))
        val sunday = UpdatePingTracker.periods(utcMillis("2026-12-20T12:00:00Z"))

        tracker.markCounted(saturday)
        assertEquals("d", tracker.pendingHeader(sunday))
    }

    @Test
    fun nextIsoWeekInSameMonthEmitsDayAndWeek() {
        val tracker = UpdatePingTracker(MemoryStore())
        // Sunday 2026-12-20 is W51; Monday 2026-12-21 starts W52 in December.
        val sunday = UpdatePingTracker.periods(utcMillis("2026-12-20T22:00:00Z"))
        val monday = UpdatePingTracker.periods(utcMillis("2026-12-21T01:00:00Z"))

        tracker.markCounted(sunday)
        assertEquals("2026-W52", monday.week)
        assertEquals("d,w", tracker.pendingHeader(monday))
    }

    @Test
    fun newMonthWithinSameIsoWeekEmitsDayAndMonth() {
        val tracker = UpdatePingTracker(MemoryStore())
        // Thursday 2026-12-31 and Friday 2027-01-01 share ISO week 2026-W53.
        val dec31 = UpdatePingTracker.periods(utcMillis("2026-12-31T20:00:00Z"))
        val jan01 = UpdatePingTracker.periods(utcMillis("2027-01-01T02:00:00Z"))

        assertEquals("2026-W53", dec31.week)
        assertEquals("2026-W53", jan01.week)

        tracker.markCounted(dec31)
        assertEquals("d,m", tracker.pendingHeader(jan01))
    }

    @Test
    fun newMonthAndNewWeekEmitsAllPeriods() {
        val tracker = UpdatePingTracker(MemoryStore())
        val dec19 = UpdatePingTracker.periods(utcMillis("2026-12-19T12:00:00Z"))
        val jan04 = UpdatePingTracker.periods(utcMillis("2027-01-04T12:00:00Z"))

        assertEquals("2027-W01", jan04.week)
        tracker.markCounted(dec19)
        assertEquals("d,w,m", tracker.pendingHeader(jan04))
    }
}
