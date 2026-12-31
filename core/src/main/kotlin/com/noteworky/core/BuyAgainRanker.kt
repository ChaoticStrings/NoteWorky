package com.noteworky.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Orders past items for the Buy again screen (story 7). A long unsorted
 * history is as slow as typing, so due items come first, then frequent ones.
 */
object BuyAgainRanker {
    data class History(val id: String, val name: String, val boughtOn: List<LocalDate>)
    data class Ranked(val id: String, val name: String, val timesBought: Int, val daysSinceLast: Int, val usualGapDays: Int?)
    data class Result(val due: List<Ranked>, val often: List<Ranked>)

    /** Due once this share of the usual gap has passed: a little early beats running out. */
    const val DUE_AT = 0.9

    fun rank(items: List<History>, today: LocalDate, exclude: Set<String> = emptySet(), query: String = ""): Result {
        val q = query.trim().lowercase()
        val ranked = items.asSequence()
            .filter { it.id !in exclude && it.boughtOn.isNotEmpty() }
            .filter { q.isEmpty() || q in it.name.lowercase() }
            .map { h ->
                val days = h.boughtOn.distinct().sortedDescending()
                val gaps = days.zipWithNext { a, b -> ChronoUnit.DAYS.between(b, a).toInt() }.filter { it > 0 }.sorted()
                val usual = if (gaps.isEmpty()) null else gaps[(gaps.size - 1) / 2]
                Ranked(h.id, h.name, h.boughtOn.size, ChronoUnit.DAYS.between(days.first(), today).toInt(), usual)
            }
            .toList()
        val (due, rest) = ranked.partition { it.usualGapDays != null && it.daysSinceLast >= it.usualGapDays * DUE_AT }
        return Result(
            due = due.sortedByDescending { it.daysSinceLast.toDouble() / it.usualGapDays!! },
            often = rest.sortedWith(compareByDescending<Ranked> { it.timesBought }.thenBy { it.daysSinceLast }),
        )
    }
}
