package com.noteworky.core

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class TodayPlannerTest {
    private val now = LocalDateTime.of(2027, 1, 1, 9, 0)
    private fun at(m: Int, d: Int, h: Int = 10) = LocalDateTime.of(2027, m, d, h, 0)

    private fun e(id: String, whenAt: LocalDateTime, offsets: List<Int> = emptyList(), done: Boolean = false) =
        TodayPlanner.Entry(id, whenAt, offsets, done)

    @Test fun `due today, overdue and items whose early reminder has started are shown`() {
        val list = TodayPlanner.today(
            listOf(
                e("milk", at(1, 1, 18)),
                e("overdue", LocalDateTime.of(2026, 12, 30, 8, 0)),
                // AI seminar on 3 Jan, remind 3 days before: shows from 31 Dec (story 5)
                e("seminar", at(1, 3), offsets = listOf(3 * 24 * 60)),
                e("later", at(1, 20)),
                e("done", at(1, 1, 7), done = true),
            ),
            now,
        )
        assertEquals(listOf("overdue", "milk", "seminar"), list.map { it.id })
    }

    @Test fun `overdue items are flagged so they can be coloured`() {
        val list = TodayPlanner.today(listOf(e("old", at(1, 1, 7)), e("soon", at(1, 1, 12))), now)
        assertEquals(listOf(true, false), list.map { it.overdue })
    }
}
