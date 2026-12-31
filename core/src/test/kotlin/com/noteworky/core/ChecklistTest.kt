package com.noteworky.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ChecklistTest {
    data class Row(override val position: Int, override val checked: Boolean, val name: String) : Checklist.Orderable

    @Test fun `unticked first in their own order, ticked after, nothing lost`() {
        val rows = listOf(Row(0, true, "a"), Row(1, false, "b"), Row(2, true, "c"), Row(3, false, "d"))
        val (open, done) = Checklist.split(rows)
        assertEquals(listOf("b", "d"), open.map { it.name })
        assertEquals(listOf("a", "c"), done.map { it.name })
    }

    @Test fun `progress text counts ticked of all`() {
        assertEquals("3 of 6", Checklist.progress(3, 6))
        assertEquals(null, Checklist.progress(0, 0))
    }

    @Test fun `positions are re-numbered without gaps after a move`() {
        assertEquals(listOf("c", "a", "b"), Checklist.move(listOf("a", "b", "c"), from = 2, to = 0))
        assertEquals(listOf("b", "c", "a"), Checklist.move(listOf("a", "b", "c"), from = 0, to = 2))
        assertEquals(listOf("a", "b", "c"), Checklist.move(listOf("a", "b", "c"), from = 5, to = 0))
    }
}
