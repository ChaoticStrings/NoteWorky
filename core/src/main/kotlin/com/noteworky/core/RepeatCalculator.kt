package com.noteworky.core

import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Works out the next due date after something repeating is done.
 *
 * Pitfall avoided: adding "one month" to the previous due date drifts
 * (31 Jan -> 28 Feb -> 28 Mar). Fixed repeats are always counted from the
 * original anchor instead, so the 31st comes back in March.
 */
object RepeatCalculator {

    fun nextDue(
        anchor: LocalDateTime,
        currentDue: LocalDateTime,
        doneAt: LocalDateTime,
        rule: RepeatRule,
    ): LocalDateTime = when (rule.mode) {
        // Keep the reminder's time of day; only the date moves to "done + step".
        RepeatMode.FROM_DONE -> step(doneAt.toLocalDate().atTime(currentDue.toLocalTime()), rule, 1)
            .let { if (it.isAfter(doneAt)) it else step(it, rule, 1) }
        RepeatMode.FIXED -> nextFixed(anchor, maxOf(currentDue, doneAt), rule)
    }

    /** The first anchor + k * step that is strictly after [after]. */
    fun nextFixed(anchor: LocalDateTime, after: LocalDateTime, rule: RepeatRule): LocalDateTime {
        if (anchor.isAfter(after)) return anchor
        val elapsed = unit(rule.unit).between(anchor, after)
        // Start a little before the estimate: month/year clamping can make the
        // estimate one step too far.
        var k = maxOf(1L, elapsed / rule.every - 1)
        var occ = step(anchor, rule, k)
        while (!occ.isAfter(after)) {
            k++
            occ = step(anchor, rule, k)
        }
        return occ
    }

    private fun step(from: LocalDateTime, rule: RepeatRule, times: Long): LocalDateTime =
        from.plus(rule.every.toLong() * times, unit(rule.unit))

    private fun unit(u: RepeatUnit) = when (u) {
        RepeatUnit.DAY -> ChronoUnit.DAYS
        RepeatUnit.WEEK -> ChronoUnit.WEEKS
        RepeatUnit.MONTH -> ChronoUnit.MONTHS
        RepeatUnit.YEAR -> ChronoUnit.YEARS
    }
}
