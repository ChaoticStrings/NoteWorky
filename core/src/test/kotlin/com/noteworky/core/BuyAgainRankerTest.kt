package com.noteworky.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuyAgainRankerTest {
    private val today = LocalDate.of(2027, 1, 5)
    private fun daysAgo(vararg n: Long) = n.map { today.minusDays(it) }

    private val telma = BuyAgainRanker.History("telma", "Telma 40", daysAgo(29, 59, 90, 120))
    private val eco = BuyAgainRanker.History("eco", "Ecosprin 75", daysAgo(31, 61, 92))
    private val dolo = BuyAgainRanker.History("dolo", "Dolo 650", daysAgo(3, 40, 100, 200))
    private val ors = BuyAgainRanker.History("ors", "ORS sachets", daysAgo(5, 20, 300))
    private val once = BuyAgainRanker.History("once", "Glucometer", daysAgo(15))

    @Test fun `items past about ninety percent of their usual gap are due now`() {
        val r = BuyAgainRanker.rank(listOf(dolo, telma, eco, once), today)
        assertEquals(setOf("telma", "eco"), r.due.map { it.id }.toSet())
    }

    @Test fun `due items come most overdue first`() {
        val r = BuyAgainRanker.rank(listOf(telma, eco), today)
        assertEquals(listOf("eco", "telma"), r.due.map { it.id })
    }

    @Test fun `the rest are ordered by how often they are bought, then by recency`() {
        val r = BuyAgainRanker.rank(listOf(once, ors, dolo), today)
        assertEquals(listOf("dolo", "ors", "once"), r.often.map { it.id })
    }

    @Test fun `items already on the list are left out`() {
        val r = BuyAgainRanker.rank(listOf(telma, eco, dolo), today, exclude = setOf("telma"))
        assertTrue(r.due.none { it.id == "telma" } && r.often.none { it.id == "telma" })
    }

    @Test fun `search matches any part of the name, ignoring case and extra spaces`() {
        val r = BuyAgainRanker.rank(listOf(telma, eco, dolo), today, query = "  ECO ")
        assertEquals(listOf("eco"), (r.due + r.often).map { it.id })
    }

    @Test fun `an item with one purchase is never due because there is no habit yet`() {
        val r = BuyAgainRanker.rank(listOf(BuyAgainRanker.History("x", "X", daysAgo(400))), today)
        assertTrue(r.due.isEmpty())
        assertEquals(1, r.often.size)
    }

    @Test fun `two purchases on the same day do not make a zero-day habit`() {
        val r = BuyAgainRanker.rank(listOf(BuyAgainRanker.History("x", "X", daysAgo(1, 1))), today)
        assertTrue(r.due.isEmpty())
    }

    @Test fun `days since last bought is reported for the subtitle`() {
        val r = BuyAgainRanker.rank(listOf(telma), today)
        assertEquals(29, r.due.single().daysSinceLast)
        assertEquals(30, r.due.single().usualGapDays)
    }
}
