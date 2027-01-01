package com.noteworky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuantityTest {
    @Test fun `formats pieces, grams, kilos and litres the way a shop label reads`() {
        assertEquals("× 1", Qty(1, QtyUnit.PCS).label())
        assertEquals("× 12", Qty(12, QtyUnit.PCS).label())
        assertEquals("500 g", Qty(500, QtyUnit.G).label())
        assertEquals("1 kg", Qty(1000, QtyUnit.G).label())
        assertEquals("1.5 kg", Qty(1500, QtyUnit.G).label())
        assertEquals("2.25 kg", Qty(2250, QtyUnit.G).label())
        assertEquals("750 ml", Qty(750, QtyUnit.ML).label())
        assertEquals("2 L", Qty(2000, QtyUnit.ML).label())
    }

    @Test fun `amount must be positive and bounded`() {
        assertThrows { Qty(0, QtyUnit.PCS) }
        assertThrows { Qty(-5, QtyUnit.G) }
        assertThrows { Qty(Qty.MAX_AMOUNT + 1, QtyUnit.G) }
    }

    @Test fun `plus and minus walk the pieces one at a time and never below one`() {
        assertEquals(Qty(3, QtyUnit.PCS), Qty(2, QtyUnit.PCS).up())
        assertEquals(Qty(1, QtyUnit.PCS), Qty(2, QtyUnit.PCS).down())
        assertEquals(Qty(1, QtyUnit.PCS), Qty(1, QtyUnit.PCS).down())
    }

    @Test fun `weights step along the sizes shops actually sell`() {
        assertEquals(Qty(500, QtyUnit.G), Qty(250, QtyUnit.G).up())
        assertEquals(Qty(1000, QtyUnit.G), Qty(500, QtyUnit.G).up())
        assertEquals(Qty(2000, QtyUnit.G), Qty(1500, QtyUnit.G).up())
        assertEquals(Qty(250, QtyUnit.G), Qty(500, QtyUnit.G).down())
        // A typed odd amount snaps to the next ladder step in that direction.
        assertEquals(Qty(500, QtyUnit.G), Qty(430, QtyUnit.G).up())
        assertEquals(Qty(250, QtyUnit.G), Qty(430, QtyUnit.G).down())
        // Bottom of the ladder stays put; above the top it goes up in steps of five kilos.
        assertEquals(Qty(50, QtyUnit.G), Qty(50, QtyUnit.G).down())
        assertEquals(Qty(30_000, QtyUnit.G), Qty(25_000, QtyUnit.G).up())
    }

    @Test fun `switching unit keeps a sensible default instead of 2 grams`() {
        assertEquals(Qty(500, QtyUnit.G), Qty(2, QtyUnit.PCS).withUnit(QtyUnit.G))
        assertEquals(Qty(1000, QtyUnit.ML), Qty(500, QtyUnit.G).withUnit(QtyUnit.ML))
        assertEquals(Qty(1, QtyUnit.PCS), Qty(500, QtyUnit.G).withUnit(QtyUnit.PCS))
        assertEquals(Qty(500, QtyUnit.G), Qty(500, QtyUnit.G).withUnit(QtyUnit.G))
    }

    @Test fun `parses typed amounts`() {
        assertEquals(Qty(2000, QtyUnit.G), Qty.parse("2kg"))
        assertEquals(Qty(2500, QtyUnit.G), Qty.parse("2.5 kg"))
        assertEquals(Qty(500, QtyUnit.G), Qty.parse("500 gm"))
        assertEquals(Qty(1000, QtyUnit.ML), Qty.parse("1 L"))
        assertEquals(Qty(1500, QtyUnit.ML), Qty.parse("1.5ltr"))
        assertEquals(Qty(200, QtyUnit.ML), Qty.parse("200ml"))
        assertEquals(Qty(12, QtyUnit.PCS), Qty.parse("12"))
        assertEquals(Qty(6, QtyUnit.PCS), Qty.parse("x6"))
        assertNull(Qty.parse(""))
        assertNull(Qty.parse("0 kg"))
        assertNull(Qty.parse("abc"))
        assertNull(Qty.parse("1.2345 kg")) // a fraction of a gram is not a shop amount
    }

    @Test fun `splits a trailing amount off a list line, but never a bare number`() {
        assertEquals(LineParser.Parsed("Tur dal", Qty(2000, QtyUnit.G)), LineParser.parse("Tur dal 2kg"))
        assertEquals(LineParser.Parsed("Tur dal", Qty(500, QtyUnit.G)), LineParser.parse("tur dal 500 g").let { it.copy(name = "Tur dal") })
        assertEquals(LineParser.Parsed("Milk", Qty(1000, QtyUnit.ML)), LineParser.parse("Milk 1L"))
        assertEquals(LineParser.Parsed("Eggs", Qty(12, QtyUnit.PCS)), LineParser.parse("Eggs x12"))
        assertEquals(LineParser.Parsed("Eggs", Qty(12, QtyUnit.PCS)), LineParser.parse("Eggs × 12"))
        // Medicine strengths look like amounts without a unit. They stay in the name.
        assertEquals(LineParser.Parsed("Telma 40", null), LineParser.parse("Telma 40"))
        assertEquals(LineParser.Parsed("Dolo 650", null), LineParser.parse("Dolo 650"))
        // A unit glued into a word is not an amount.
        assertEquals(LineParser.Parsed("Glucometer strips", null), LineParser.parse("Glucometer strips"))
        // The whole line being an amount leaves nothing to name, so keep it as typed.
        assertEquals(LineParser.Parsed("2kg", null), LineParser.parse("2kg"))
        assertEquals(LineParser.Parsed("", null), LineParser.parse("   "))
    }

    private fun assertThrows(block: () -> Unit) {
        try { block() } catch (_: IllegalArgumentException) { return }
        throw AssertionError("expected IllegalArgumentException")
    }
}
