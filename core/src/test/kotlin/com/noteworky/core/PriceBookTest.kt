package com.noteworky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class PriceBookTest {
    private val jan1 = LocalDateTime.of(2027, 1, 1, 10, 0)
    private fun g(n: Long) = Qty(n, QtyUnit.G)
    private fun pcs(n: Long) = Qty(n, QtyUnit.PCS)

    @Test fun `tur dal 500 g at 120 means 2 kg costs 480`() {
        val h = listOf(PriceBook.Paid(jan1, "DMart", 12000, g(500)))
        assertEquals(48000L, PriceBook.best(h, g(2000))!!.estimatePaise)
    }

    @Test fun `cheapest store wins, and the others are there to compare`() {
        val h = listOf(
            PriceBook.Paid(jan1, "DMart", 12000, g(500)), // 240/kg
            PriceBook.Paid(jan1.minusDays(3), "Reliance Fresh", 26000, g(1000)), // 260/kg
            PriceBook.Paid(jan1.minusDays(9), "Kirana", 5500, g(250)), // 220/kg but older than...
            PriceBook.Paid(jan1.minusDays(1), "Kirana", 6500, g(250)), // ...this newer 260/kg
        )
        val q = PriceBook.quotes(h, g(2000))
        assertEquals(listOf("DMart", "Kirana", "Reliance Fresh"), q.map { it.store })
        assertEquals(listOf(48000L, 52000L, 52000L), q.map { it.estimatePaise })
    }

    @Test fun `a store's latest price counts, not its best ever`() {
        val h = listOf(
            PriceBook.Paid(jan1.minusDays(30), "DMart", 10000, g(1000)),
            PriceBook.Paid(jan1, "DMart", 15000, g(1000)),
        )
        assertEquals(15000L, PriceBook.best(h, g(1000))!!.estimatePaise)
    }

    @Test fun `weights and pieces never mix`() {
        val h = listOf(PriceBook.Paid(jan1, "DMart", 6000, pcs(1)))
        assertNull(PriceBook.best(h, g(500)))
        assertEquals(18000L, PriceBook.best(h, pcs(3))!!.estimatePaise)
    }

    @Test fun `unpriced buys and no store still work`() {
        val h = listOf(
            PriceBook.Paid(jan1, null, 9000, g(1000)),
            PriceBook.Paid(jan1, "DMart", null, g(1000)),
        )
        val q = PriceBook.quotes(h, g(500))
        assertEquals(1, q.size)
        assertNull(q[0].store)
        assertEquals(4500L, q[0].estimatePaise)
        assertNull(PriceBook.best(emptyList(), g(500)))
    }

    @Test fun `rounds to the nearest paisa, halves up`() {
        // 100 paise for 3 pieces, 1 piece -> 33.33 -> 33
        assertEquals(33L, PriceBook.best(listOf(PriceBook.Paid(jan1, null, 100, pcs(3))), pcs(1))!!.estimatePaise)
        // 5 paise for 2, 1 -> 2.5 -> 3
        assertEquals(3L, PriceBook.best(listOf(PriceBook.Paid(jan1, null, 5, pcs(2))), pcs(1))!!.estimatePaise)
    }

    @Test fun `big amounts do not overflow`() {
        val h = listOf(PriceBook.Paid(jan1, null, 9_999_999_999L, g(1)))
        assertEquals(9_999_999_999L * 50_000, PriceBook.best(h, g(50_000))!!.estimatePaise)
    }

    @Test fun `unit price label per kilo, litre or piece`() {
        assertEquals("₹240/kg", PriceBook.unitLabel(12000, g(500)))
        assertEquals("₹60/L", PriceBook.unitLabel(3000, Qty(500, QtyUnit.ML)))
        assertEquals("₹95/pc", PriceBook.unitLabel(38000, pcs(4)))
        assertEquals("₹33.33/pc", PriceBook.unitLabel(10000, pcs(3)))
    }
}
