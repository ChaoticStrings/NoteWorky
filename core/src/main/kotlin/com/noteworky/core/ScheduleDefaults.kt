package com.noteworky.core

import java.time.LocalDateTime
import java.time.LocalTime

/** Where the date and time pickers start when a tag gets its first time. */
object ScheduleDefaults {
    /**
     * If the note already has a time still ahead (say the appointment), start there, so a
     * task added to a meeting is due at the meeting rather than tomorrow morning.
     * Otherwise tomorrow at 09:00, or 10:00 for an appointment.
     */
    fun start(tag: Tag?, others: List<LocalDateTime>, now: LocalDateTime): LocalDateTime =
        others.filter { it > now }.minOrNull()
            ?: now.toLocalDate().plusDays(1).atTime(if (tag == Tag.APPOINTMENT) LocalTime.of(10, 0) else LocalTime.of(9, 0))
}
