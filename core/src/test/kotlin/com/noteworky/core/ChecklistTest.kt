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

    // Field bug: Home said "0 of 4" when the note had 3 real items and one empty "Item" line.
    @Test fun `progress ignores empty lines, ticked or not`() {
        val lines = listOf("Umm" to false, "Oh" to false, "Oops" to true, "" to false, "   " to true)
        assertEquals("1 of 3", Checklist.progressOf(lines))
        assertEquals(null, Checklist.progressOf(listOf("" to false)))
        assertEquals(null, Checklist.progressOf(emptyList()))
    }

    // Checklist lines now wrap, so Enter has to be caught by hand to keep "Enter adds the next item".
    @Test fun `typing without Enter keeps one line`() {
        assertEquals(listOf("milk and bread"), Checklist.splitOnEnter("milk and bread"))
    }

    @Test fun `Enter at the end opens one empty item`() {
        assertEquals(listOf("milk", ""), Checklist.splitOnEnter("milk\n"))
    }

    @Test fun `Enter in the middle moves the rest to the next item`() {
        assertEquals(listOf("milk", "bread"), Checklist.splitOnEnter("milk\nbread"))
    }

    @Test fun `pasting several lines makes one item per line, skipping blank ones`() {
        assertEquals(listOf("eggs", "milk", "bread"), Checklist.splitOnEnter("eggs\n\nmilk\r\nbread"))
    }

    @Test fun `Enter on an empty line adds nothing`() {
        assertEquals(listOf(""), Checklist.splitOnEnter("\n"))
        assertEquals(listOf("  "), Checklist.splitOnEnter("  \n"))
    }
}
