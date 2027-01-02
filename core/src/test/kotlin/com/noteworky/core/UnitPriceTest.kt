package com.noteworky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitPriceTest {
    private fun g(n: Long) = Qty(n, QtyUnit.G)
    private fun ml(n: Long) = Qty(n, QtyUnit.ML)
    private fun pcs(n: Long) = Qty(n, QtyUnit.PCS)

    @Test fun `base amounts are one piece, one kilo, one litre`() {
        assertEquals(pcs(1), UnitPrice.base(QtyUnit.PCS))
        assertEquals(g(1000), UnitPrice.base(QtyUnit.G))
        assertEquals(ml(1000), UnitPrice.base(QtyUnit.ML))
        assertEquals("/kg", UnitPrice.suffix(QtyUnit.G))
        assertEquals("/L", UnitPrice.suffix(QtyUnit.ML))
        assertEquals("/pc", UnitPrice.suffix(QtyUnit.PCS))
    }

    @Test fun `per kilo price gives the total for any weight`() {
        assertEquals(48000L, UnitPrice.total(24000, g(2000)))
        assertEquals(12000L, UnitPrice.total(24000, g(500)))
        assertEquals(36000L, UnitPrice.total(24000, g(1500)))
        // 50 g at ₹1.99/kg = 9.95 paise, rounds half-up to 10.
        assertEquals(10L, UnitPrice.total(199, g(50)))
    }

    @Test fun `per litre and per piece`() {
        assertEquals(4500L, UnitPrice.total(6000, ml(750)))
        assertEquals(3 * 9500L, UnitPrice.total(9500, pcs(3)))
    }

    @Test fun `total back to per unit`() {
        assertEquals(24000L, UnitPrice.perBase(12000, g(500)))
        assertEquals(6000L, UnitPrice.perBase(4500, ml(750)))
        assertEquals(9500L, UnitPrice.perBase(28500, pcs(3)))
    }

    @Test fun `a total too big to be a real price is refused`() {
        // ₹9 crore per kg of 1000 kg is far past the ₹10 crore cap.
        assertNull(UnitPrice.total(9_00_00_000L * 100, g(1_000_000)))
    }

    @Test fun `changing the amount keeps the price per kilo`() {
        // ₹480 for 2 kg, then 3 kg: ₹720, not ₹480.
        assertEquals(72000L, UnitPrice.rescale(48000, g(2000), g(3000)))
        assertEquals(9500L * 4, UnitPrice.rescale(9500 * 2, pcs(2), pcs(4)))
    }

    @Test fun `changing pieces to kilos drops the price, it means nothing any more`() {
        assertNull(UnitPrice.rescale(9500, pcs(1), g(500)))
        assertNull(UnitPrice.rescale(6000, ml(1000), g(1000)))
    }

    @Test fun `typing per kilo fills the total`() {
        val d = UnitPrice.fromPerBase("240", g(2000))!!
        assertEquals(24000L, d.perBasePaise)
        assertEquals(48000L, d.totalPaise)
    }

    @Test fun `typing the total fills per kilo`() {
        val d = UnitPrice.fromTotal("₹120", g(500))!!
        assertEquals(24000L, d.perBasePaise)
        assertEquals(12000L, d.totalPaise)
    }

    @Test fun `blank, zero and junk are not prices`() {
        assertNull(UnitPrice.fromPerBase("", g(500)))
        assertNull(UnitPrice.fromPerBase("abc", g(500)))
        assertNull(UnitPrice.fromTotal("0", g(500)))
        assertNull(UnitPrice.fromPerBase("-5", g(500)))
        assertNull(UnitPrice.fromPerBase("1.234", g(500)))
    }

    @Test fun `plain text for a field shows no rupee sign or commas`() {
        assertEquals("240", UnitPrice.field(24000))
        assertEquals("1250.5", UnitPrice.field(125050))
        assertEquals("0.05", UnitPrice.field(5))
        assertEquals("", UnitPrice.field(null))
    }

    @Test fun `label reads like a shelf tag`() {
        assertEquals("₹240/kg", UnitPrice.label(24000, QtyUnit.G))
        assertEquals("₹95/pc", UnitPrice.label(9500, QtyUnit.PCS))
    }
}
