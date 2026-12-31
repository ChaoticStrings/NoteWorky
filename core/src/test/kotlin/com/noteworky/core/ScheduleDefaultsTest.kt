package com.noteworky.core

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ScheduleDefaultsTest {
    private val now = LocalDateTime.of(2026, 12, 31, 17, 0)

    // Field bug: adding #Task to "Google Meet, today 21:00" offered a due date of tomorrow 09:00.
    @Test fun `a new time on a note that already has one starts at that time`() {
        val meet = LocalDateTime.of(2026, 12, 31, 21, 0)
        assertEquals(meet, ScheduleDefaults.start(Tag.TASK, others = listOf(meet), now = now))
    }

    @Test fun `with several, the soonest one still ahead wins`() {
        val a = LocalDateTime.of(2027, 1, 5, 10, 0)
        val b = LocalDateTime.of(2027, 1, 2, 18, 30)
        assertEquals(b, ScheduleDefaults.start(Tag.TASK, others = listOf(a, b), now = now))
    }

    @Test fun `times already past are ignored, so the default is never in the past`() {
        val past = LocalDateTime.of(2026, 12, 30, 9, 0)
        assertEquals(LocalDateTime.of(2027, 1, 1, 9, 0), ScheduleDefaults.start(Tag.TASK, others = listOf(past), now = now))
    }

    @Test fun `with no other time, tasks default to tomorrow 09 00 and appointments to 10 00`() {
        assertEquals(LocalDateTime.of(2027, 1, 1, 9, 0), ScheduleDefaults.start(Tag.TASK, emptyList(), now))
        assertEquals(LocalDateTime.of(2027, 1, 1, 9, 0), ScheduleDefaults.start(null, emptyList(), now))
        assertEquals(LocalDateTime.of(2027, 1, 1, 10, 0), ScheduleDefaults.start(Tag.APPOINTMENT, emptyList(), now))
    }
}
