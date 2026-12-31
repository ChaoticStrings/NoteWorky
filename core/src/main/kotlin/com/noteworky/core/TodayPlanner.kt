package com.noteworky.core

import java.time.LocalDateTime

/**
 * The Today strip on Home: things due today or overdue, plus anything whose
 * earliest reminder has already started (an appointment "3 days before").
 */
object TodayPlanner {
    data class Entry(val id: String, val whenAt: LocalDateTime, val offsetsMinutes: List<Int>, val done: Boolean)
    data class Shown(val id: String, val whenAt: LocalDateTime, val overdue: Boolean)

    fun today(entries: List<Entry>, now: LocalDateTime): List<Shown> {
        val endOfToday = now.toLocalDate().plusDays(1).atStartOfDay()
        return entries.asSequence()
            .filterNot { it.done }
            .filter { e ->
                val earliest = e.offsetsMinutes.filter { it >= 0 }.maxOrNull() ?: 0
                e.whenAt.isBefore(endOfToday) || !e.whenAt.minusMinutes(earliest.toLong()).isAfter(now)
            }
            .sortedBy { it.whenAt }
            .map { Shown(it.id, it.whenAt, overdue = it.whenAt.isBefore(now)) }
            .toList()
    }
}
