package com.noteworky.core

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PriceMathTest {
    private fun d(m: Int, day: Int) = LocalDateTime.of(2026, m, day, 10, 0)

    @Test fun `estimate counts only unticked lines and multiplies by quantity`() {
        val est = PriceMath.estimate(
            listOf(
                PriceMath.Line(quantity = 2, unitPricePaise = 19800, ticked = false),
                PriceMath.Line(quantity = 1, unitPricePaise = 4800, ticked = false),
                PriceMath.Line(quantity = 1, unitPricePaise = 11800, ticked = true),
            ),
        )
        assertEquals(44400L, est.totalPaise)
        assertEquals(2, est.pricedLines)
        assertEquals(0, est.unpricedLines)
    }

    @Test fun `lines without a price are counted separately, never as zero`() {
        val est = PriceMath.estimate(
            listOf(
                PriceMath.Line(1, 19800, false),
                PriceMath.Line(1, null, false),
                PriceMath.Line(3, null, false),
            ),
        )
        assertEquals(19800L, est.totalPaise)
        assertEquals(1, est.pricedLines)
        assertEquals(2, est.unpricedLines)
    }

    @Test fun `empty list estimates zero`() {
        val est = PriceMath.estimate(emptyList())
        assertEquals(0L, est.totalPaise)
        assertEquals(0, est.pricedLines + est.unpricedLines)
    }

    @Test fun `quantity below one is treated as one`() {
        assertEquals(19800L, PriceMath.estimate(listOf(PriceMath.Line(0, 19800, false))).totalPaise)
    }

    private val history = listOf(
        PriceMath.Paid(d(12, 2), "MedPlus", 19800),
        PriceMath.Paid(d(11, 5), "Apollo", 21200),
        PriceMath.Paid(d(10, 3), "MedPlus", 20400),
        PriceMath.Paid(d(9, 1), "MedPlus", null), // bought, price not entered
    )

    @Test fun `last price is the newest entry that has a price`() {
        val s = PriceMath.summary(history)!!
        assertEquals(19800L, s.lastPaise)
        assertEquals("MedPlus", s.lastStore)
    }

    @Test fun `ask-for price is the lowest of the recent buys and says where`() {
        val s = PriceMath.summary(history)!!
        assertEquals(19800L, s.askForPaise)
        assertEquals("MedPlus", s.askForStore)
    }

    @Test fun `an old bargain outside the recent window does not set the target`() {
        // Pitfall: a price from three years ago is not something you can ask for today.
        val old = PriceMath.Paid(LocalDateTime.of(2023, 1, 1, 10, 0), "Corner shop", 9000)
        val s = PriceMath.summary(history + old, recentBuys = 3)!!
        assertEquals(19800L, s.askForPaise)
    }

    @Test fun `history order does not matter`() {
        assertEquals(PriceMath.summary(history), PriceMath.summary(history.reversed()))
    }

    @Test fun `no priced entries gives no summary`() {
        assertNull(PriceMath.summary(listOf(PriceMath.Paid(d(1, 1), "X", null))))
        assertNull(PriceMath.summary(emptyList()))
    }

    @Test fun `lowest per store keeps each store's best recent price`() {
        val byStore = PriceMath.lowestByStore(history)
        assertEquals(19800L, byStore["MedPlus"])
        assertEquals(21200L, byStore["Apollo"])
    }
}
