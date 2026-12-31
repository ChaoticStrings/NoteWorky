package com.noteworky.core

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WhenSummaryTest {
    private fun at(d: Int, h: Int = 10) = LocalDateTime.of(2027, 1, d, h, 0)

    @Test fun `with two tags the slot shows the soonest time and plus one`() {
        val s = WhenSummary.of(listOf(Tag.APPOINTMENT to at(2, 18), Tag.SHOPPING to at(1)))!!
        assertEquals(Tag.SHOPPING, s.tag)
        assertEquals(at(1), s.soonest)
        assertEquals(1, s.more)
    }

    @Test fun `tags without a time are ignored, none at all gives null so the slot shows Add time`() {
        assertNull(WhenSummary.of(emptyList()))
        val s = WhenSummary.of(listOf(Tag.TASK to at(9)))!!
        assertEquals(0, s.more)
    }

    @Test fun `ties keep tag order so the result is stable`() {
        val s = WhenSummary.of(listOf(Tag.TASK to at(3), Tag.SHOPPING to at(3)))!!
        assertEquals(Tag.TASK, s.tag)
    }
}
