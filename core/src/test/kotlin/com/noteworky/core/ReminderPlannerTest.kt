package com.noteworky.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderPlannerTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private fun at(m: Int, d: Int, h: Int = 8, min: Int = 0) = LocalDateTime.of(2027, m, d, h, min)

    @Test fun `alerts are the event time minus each offset, soonest first, no duplicates`() {
        val times = ReminderPlanner.alertTimes(
            whenAt = at(1, 9, 10),
            offsetsMinutes = listOf(0, 7 * 24 * 60, 0, 60),
            now = at(1, 1),
        )
        assertEquals(listOf(at(1, 2, 10), at(1, 9, 9), at(1, 9, 10)), times)
    }

    @Test fun `alerts already in the past are dropped`() {
        val times = ReminderPlanner.alertTimes(at(1, 9, 10), listOf(0, 24 * 60), now = at(1, 8, 12))
        assertEquals(listOf(at(1, 9, 10)), times)
    }

    @Test fun `negative offsets are ignored rather than ringing after the event`() {
        assertEquals(listOf(at(1, 9, 10)), ReminderPlanner.alertTimes(at(1, 9, 10), listOf(-30, 0), now = at(1, 1)))
    }

    @Test fun `no offsets means ring at the time itself`() {
        assertEquals(listOf(at(1, 9, 10)), ReminderPlanner.alertTimes(at(1, 9, 10), emptyList(), now = at(1, 1)))
    }

    @Test fun `next alert is the first future one or null`() {
        assertEquals(at(1, 9, 9), ReminderPlanner.nextAlert(at(1, 9, 10), listOf(60, 0), now = at(1, 9, 8)))
        assertNull(ReminderPlanner.nextAlert(at(1, 9, 10), listOf(0), now = at(1, 9, 11)))
    }

    @Test fun `snooze ten minutes and one hour`() {
        val now = at(1, 5, 8, 0)
        assertEquals(at(1, 5, 8, 10), ReminderPlanner.snooze(now, Snooze.TEN_MINUTES))
        assertEquals(at(1, 5, 9, 0), ReminderPlanner.snooze(now, Snooze.ONE_HOUR))
    }

    @Test fun `tonight means 20 00 today, and is not offered once it is evening`() {
        assertEquals(at(1, 5, 20, 0), ReminderPlanner.snooze(at(1, 5, 8), Snooze.TONIGHT))
        assertNull(ReminderPlanner.snooze(at(1, 5, 19, 1), Snooze.TONIGHT))
        assertTrue(Snooze.TONIGHT !in ReminderPlanner.snoozeOptions(at(1, 5, 21)))
        assertTrue(Snooze.TONIGHT in ReminderPlanner.snoozeOptions(at(1, 5, 9)))
    }

    @Test fun `local time is converted with the zone so 8 00 rings at 8 00 local`() {
        val millis = ReminderPlanner.toEpochMillis(at(1, 5, 8), ist)
        assertEquals(at(1, 5, 8), ReminderPlanner.fromEpochMillis(millis, ist))
    }

    @Test fun `a time skipped by daylight saving rings just after the gap instead of being lost`() {
        val ny = ZoneId.of("America/New_York")
        val gap = LocalDateTime.of(2027, 3, 14, 2, 30) // does not exist in New York
        val back = ReminderPlanner.fromEpochMillis(ReminderPlanner.toEpochMillis(gap, ny), ny)
        assertEquals(LocalDateTime.of(2027, 3, 14, 3, 30), back)
    }
}

class NextFireTest {
    private fun at(d: Int, h: Int, m: Int = 0) = java.time.LocalDateTime.of(2027, 1, d, h, m)

    @Test fun `a snooze in the future wins over the plan`() {
        assertEquals(at(5, 8, 10), ReminderPlanner.nextFire(at(5, 8), listOf(0), snoozedUntil = at(5, 8, 10), now = at(5, 8, 1)))
    }

    @Test fun `a snooze that has passed is ignored`() {
        assertEquals(at(9, 8), ReminderPlanner.nextFire(at(9, 8), listOf(0), snoozedUntil = at(5, 8, 10), now = at(5, 9)))
    }

    @Test fun `after the last alert nothing more fires until the note is snoozed or done`() {
        assertNull(ReminderPlanner.nextFire(at(5, 8), listOf(0, 60), snoozedUntil = null, now = at(5, 8, 1)))
    }
}
