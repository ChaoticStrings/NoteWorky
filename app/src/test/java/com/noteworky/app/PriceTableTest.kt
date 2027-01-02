package com.noteworky.app

import com.noteworky.app.data.ItemEntity
import com.noteworky.app.data.ItemStoreEntity
import com.noteworky.app.data.PriceTable
import com.noteworky.app.data.PurchaseEntity
import com.noteworky.app.data.StoreEntity
import com.noteworky.core.QtyUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM test for the rows of the "Update prices" screen. */
class PriceTableTest {
    private var n = 0
    private fun item(id: String) = ItemEntity(id, id.replaceFirstChar { it.uppercase() }, createdAt = 0, updatedAt = 0)
    private fun store(id: String) = StoreEntity(id, id.uppercase(), createdAt = 0, updatedAt = 0)
    private fun link(i: String, s: String) = ItemStoreEntity("l${n++}", i, s, 0, 0)
    private fun p(i: String, s: String?, price: Long?, amount: Long, unit: QtyUnit, at: Long, note: String? = "n", deleted: Boolean = false) =
        PurchaseEntity("p${n++}", i, s, price, amount = amount, unit = unit, boughtAt = at, noteId = note, createdAt = at, updatedAt = at, deletedAt = if (deleted) at else null)

    private val items = listOf(item("dal"), item("oil"), item("soap"))
    private val stores = listOf(store("dmart"), store("reliance"))

    @Test fun `one row per item per store it is sold at, priced per kilo from the latest price there`() {
        val ps = listOf(
            p("dal", "dmart", 12000, 500, QtyUnit.G, 1),
            p("dal", "dmart", 13000, 500, QtyUnit.G, 2),
            p("dal", "reliance", 26000, 1000, QtyUnit.G, 1),
        )
        val rows = PriceTable.rows(items, stores, ps, emptyList())
        val dmart = rows.single { it.itemId == "dal" && it.storeId == "dmart" }
        assertEquals(26000L, dmart.perBasePaise)
        assertEquals(QtyUnit.G, dmart.unit)
        assertEquals(26000L, rows.single { it.itemId == "dal" && it.storeId == "reliance" }.perBasePaise)
    }

    @Test fun `a linked store with no price yet still gets a row, in the item's usual unit`() {
        val ps = listOf(p("oil", "dmart", 18000, 1000, QtyUnit.ML, 1))
        val rows = PriceTable.rows(items, stores, ps, listOf(link("oil", "reliance")))
        val r = rows.single { it.itemId == "oil" && it.storeId == "reliance" }
        assertNull(r.perBasePaise)
        assertEquals(QtyUnit.ML, r.unit)
    }

    @Test fun `items with no store are left out, and deleted prices do not count`() {
        val ps = listOf(p("soap", null, 4500, 1, QtyUnit.PCS, 1), p("dal", "dmart", 12000, 500, QtyUnit.G, 1, deleted = true))
        val rows = PriceTable.rows(items, stores, ps, listOf(link("dal", "dmart")))
        assertTrue(rows.none { it.itemId == "soap" })
        assertNull(rows.single { it.itemId == "dal" }.perBasePaise)
    }

    @Test fun `a buy without a price does not hide the last known price`() {
        val ps = listOf(p("dal", "dmart", 24000, 1000, QtyUnit.G, 1), p("dal", "dmart", null, 1000, QtyUnit.G, 5))
        assertEquals(24000L, PriceTable.rows(items, stores, ps, emptyList()).single().perBasePaise)
    }

    @Test fun `rows sort by store, then item name`() {
        val ps = listOf(p("oil", "dmart", 1, 1000, QtyUnit.ML, 1), p("dal", "reliance", 1, 1000, QtyUnit.G, 1), p("dal", "dmart", 1, 1000, QtyUnit.G, 1))
        assertEquals(listOf("dal@dmart", "oil@dmart", "dal@reliance"), PriceTable.rows(items, stores, ps, emptyList()).map { "${it.itemId}@${it.storeId}" })
    }
}
