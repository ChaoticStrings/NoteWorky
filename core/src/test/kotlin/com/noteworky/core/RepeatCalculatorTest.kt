package com.noteworky.core

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RepeatCalculatorTest {
    private fun at(y: Int, m: Int, d: Int, h: Int = 8, min: Int = 0) = LocalDateTime.of(y, m, d, h, min)
    private fun rule(every: Int, unit: RepeatUnit, mode: RepeatMode) = RepeatRule(every, unit, mode)

    // ---- From when done (story 10) ----

    @Test fun `from done - bought two days late, next month counts from the purchase`() {
        // Mock-up: due Tue 5 Jan, bought Thu 7 Jan, next due 7 Feb.
        val due = at(2027, 1, 5)
        val next = RepeatCalculator.nextDue(due, due, at(2027, 1, 7, 18, 30), rule(1, RepeatUnit.MONTH, RepeatMode.FROM_DONE))
        assertEquals(at(2027, 2, 7), next)
    }

    @Test fun `from done keeps the reminder's time of day, not the moment you ticked it`() {
        val due = at(2027, 1, 5, 8, 0)
        val next = RepeatCalculator.nextDue(due, due, at(2027, 1, 5, 23, 59), rule(2, RepeatUnit.DAY, RepeatMode.FROM_DONE))
        assertEquals(at(2027, 1, 7, 8, 0), next)
    }

    @Test fun `from done - milk every two days, done early still counts from done`() {
        val due = at(2027, 1, 10)
        val next = RepeatCalculator.nextDue(due, due, at(2027, 1, 9, 7), rule(2, RepeatUnit.DAY, RepeatMode.FROM_DONE))
        assertEquals(at(2027, 1, 11), next)
    }

    @Test fun `from done on 31 Jan plus one month clamps to end of February`() {
        val due = at(2027, 1, 31)
        val next = RepeatCalculator.nextDue(due, due, at(2027, 1, 31, 9), rule(1, RepeatUnit.MONTH, RepeatMode.FROM_DONE))
        assertEquals(at(2027, 2, 28), next)
    }

    @Test fun `from done - wheat every two months`() {
        val due = at(2026, 12, 28)
        val next = RepeatCalculator.nextDue(due, due, at(2026, 12, 28, 12), rule(2, RepeatUnit.MONTH, RepeatMode.FROM_DONE))
        assertEquals(at(2027, 2, 28), next)
    }

    // ---- Fixed dates ----

    @Test fun `fixed - insurance done three days late stays on 9 Jan next year`() {
        val due = at(2027, 1, 9)
        val next = RepeatCalculator.nextDue(due, due, at(2027, 1, 12), rule(1, RepeatUnit.YEAR, RepeatMode.FIXED))
        assertEquals(at(2028, 1, 9), next)
    }

    @Test fun `fixed - done early moves to the occurrence after the current one, not after today`() {
        val due = at(2027, 1, 9)
        val next = RepeatCalculator.nextDue(due, due, at(2027, 1, 2), rule(1, RepeatUnit.YEAR, RepeatMode.FIXED))
        assertEquals(at(2028, 1, 9), next)
    }

    @Test fun `fixed - weekly class missed for three weeks skips to the next future class`() {
        val anchor = at(2027, 1, 4, 18)
        val next = RepeatCalculator.nextDue(anchor, anchor, at(2027, 1, 26, 10), rule(1, RepeatUnit.WEEK, RepeatMode.FIXED))
        assertEquals(at(2027, 2, 1, 18), next)
    }

    @Test fun `fixed - monthly on the 31st does not drift to the 28th after February`() {
        // Pitfall: adding one month repeatedly gives 31 Jan, 28 Feb, 28 Mar...
        val anchor = at(2027, 1, 31)
        val feb = RepeatCalculator.nextDue(anchor, anchor, at(2027, 1, 31, 9), rule(1, RepeatUnit.MONTH, RepeatMode.FIXED))
        assertEquals(at(2027, 2, 28), feb)
        val mar = RepeatCalculator.nextDue(anchor, feb, at(2027, 2, 28, 9), rule(1, RepeatUnit.MONTH, RepeatMode.FIXED))
        assertEquals(at(2027, 3, 31), mar)
    }

    @Test fun `fixed - yearly on 29 Feb lands on 28 Feb in normal years and back on 29 in leap years`() {
        val anchor = at(2028, 2, 29)
        val y2029 = RepeatCalculator.nextDue(anchor, anchor, at(2028, 2, 29, 9), rule(1, RepeatUnit.YEAR, RepeatMode.FIXED))
        assertEquals(at(2029, 2, 28), y2029)
        val y2032 = RepeatCalculator.nextDue(anchor, at(2031, 2, 28), at(2031, 2, 28, 9), rule(1, RepeatUnit.YEAR, RepeatMode.FIXED))
        assertEquals(at(2032, 2, 29), y2032)
    }

    @Test fun `fixed - daily done years late terminates quickly and lands in the future`() {
        val anchor = at(2000, 1, 1)
        val next = RepeatCalculator.nextDue(anchor, anchor, at(2027, 6, 15, 10), rule(1, RepeatUnit.DAY, RepeatMode.FIXED))
        assertEquals(at(2027, 6, 16), next)
    }

    @Test fun `next is always strictly after both the current due and the done time`() {
        val due = at(2027, 1, 9, 8)
        for (mode in RepeatMode.entries) for (unit in RepeatUnit.entries) {
            val done = at(2027, 1, 9, 8) // done exactly on time
            val next = RepeatCalculator.nextDue(due, due, done, rule(1, unit, mode))
            assert(next.isAfter(due) && next.isAfter(done)) { "$mode $unit gave $next" }
        }
    }

    @Test fun `repeat every must be between 1 and 999`() {
        assertFailsWith<IllegalArgumentException> { RepeatRule(0, RepeatUnit.DAY, RepeatMode.FIXED) }
        assertFailsWith<IllegalArgumentException> { RepeatRule(-3, RepeatUnit.DAY, RepeatMode.FIXED) }
        assertFailsWith<IllegalArgumentException> { RepeatRule(1000, RepeatUnit.DAY, RepeatMode.FIXED) }
    }
}
