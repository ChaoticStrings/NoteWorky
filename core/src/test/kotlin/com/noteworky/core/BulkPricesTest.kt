package com.noteworky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkPricesTest {
    private fun row(item: String, store: String, per: Long?, unit: QtyUnit = QtyUnit.G) = BulkPrices.Row(item, store, unit, per)

    private val rows = listOf(
        row("dal", "dmart", 24000),
        row("dal", "reliance", 26000),
        row("oil", "dmart", 18000, QtyUnit.ML),
        row("soap", "dmart", null, QtyUnit.PCS),
    )

    @Test fun `only edited rows are saved`() {
        val edits = mapOf(BulkPrices.key("dal", "dmart") to "250", BulkPrices.key("dal", "reliance") to "260")
        val r = BulkPrices.changes(rows, edits)
        assertEquals(listOf(BulkPrices.Change("dal", "dmart", QtyUnit.G, 25000)), r.changes)
        assertTrue(r.invalid.isEmpty())
    }

    @Test fun `a first price for a row that had none is saved`() {
        val r = BulkPrices.changes(rows, mapOf(BulkPrices.key("soap", "dmart") to "45"))
        assertEquals(listOf(BulkPrices.Change("soap", "dmart", QtyUnit.PCS, 4500)), r.changes)
    }

    @Test fun `blank means leave it alone, never delete a price`() {
        val r = BulkPrices.changes(rows, mapOf(BulkPrices.key("dal", "dmart") to "  "))
        assertTrue(r.changes.isEmpty())
        assertTrue(r.invalid.isEmpty())
    }

    @Test fun `junk is reported and nothing from it is saved`() {
        val r = BulkPrices.changes(rows, mapOf(BulkPrices.key("dal", "dmart") to "2x0", BulkPrices.key("oil", "dmart") to "190"))
        assertEquals(setOf(BulkPrices.key("dal", "dmart")), r.invalid)
        assertEquals(1, r.changes.size)
    }

    @Test fun `edits for rows that are not shown are ignored`() {
        val r = BulkPrices.changes(rows, mapOf(BulkPrices.key("ghee", "dmart") to "600"))
        assertTrue(r.changes.isEmpty())
    }

    @Test fun `percent change rounds to the nearest rupee`() {
        // ₹240 + 7% = ₹256.80 -> ₹257. ₹180 - 5% = ₹171.
        assertEquals(25700L, BulkPrices.adjust(24000, 7))
        assertEquals(17100L, BulkPrices.adjust(18000, -5))
        // Never below ₹1 however big the cut.
        assertEquals(100L, BulkPrices.adjust(500, -99))
    }

    @Test fun `percent change fills every priced row and skips unpriced ones`() {
        val e = BulkPrices.percentEdits(rows, 10)
        assertEquals("264", e[BulkPrices.key("dal", "dmart")])
        assertEquals("286", e[BulkPrices.key("dal", "reliance")])
        assertEquals("198", e[BulkPrices.key("oil", "dmart")])
        assertEquals(null, e[BulkPrices.key("soap", "dmart")])
    }
}
