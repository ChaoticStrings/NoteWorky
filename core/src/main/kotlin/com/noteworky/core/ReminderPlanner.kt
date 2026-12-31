package com.noteworky.core

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class Snooze(val label: String) { TEN_MINUTES("Snooze 10 min"), ONE_HOUR("Snooze 1 hour"), TONIGHT("Tonight") }

object ReminderPlanner {
    val TONIGHT: LocalTime = LocalTime.of(20, 0)

    /** Future alert moments for one When time, soonest first. */
    fun alertTimes(whenAt: LocalDateTime, offsetsMinutes: List<Int>, now: LocalDateTime): List<LocalDateTime> {
        val offsets = offsetsMinutes.filter { it >= 0 }.ifEmpty { listOf(0) }
        return offsets.distinct()
            .map { whenAt.minusMinutes(it.toLong()) }
            .filter { it.isAfter(now) }
            .sorted()
    }

    fun nextAlert(whenAt: LocalDateTime, offsetsMinutes: List<Int>, now: LocalDateTime): LocalDateTime? =
        alertTimes(whenAt, offsetsMinutes, now).firstOrNull()

    /** When the alarm for one schedule should ring next. A live snooze wins. */
    fun nextFire(
        whenAt: LocalDateTime,
        offsetsMinutes: List<Int>,
        snoozedUntil: LocalDateTime?,
        now: LocalDateTime,
    ): LocalDateTime? {
        if (snoozedUntil != null && snoozedUntil.isAfter(now)) return snoozedUntil
        return nextAlert(whenAt, offsetsMinutes, now)
    }

    /** Null when that snooze makes no sense right now (Tonight, late in the evening). */
    fun snooze(now: LocalDateTime, option: Snooze): LocalDateTime? = when (option) {
        Snooze.TEN_MINUTES -> now.plusMinutes(10)
        Snooze.ONE_HOUR -> now.plusHours(1)
        Snooze.TONIGHT -> now.toLocalDate().atTime(TONIGHT).takeIf { now.plusHours(1).isBefore(it) }
    }

    fun snoozeOptions(now: LocalDateTime): List<Snooze> = Snooze.entries.filter { snooze(now, it) != null }

    /** Uses the zone's rules, so a time inside a daylight-saving gap moves just past it. */
    fun toEpochMillis(local: LocalDateTime, zone: ZoneId): Long = local.atZone(zone).toInstant().toEpochMilli()

    fun fromEpochMillis(millis: Long, zone: ZoneId): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
}
