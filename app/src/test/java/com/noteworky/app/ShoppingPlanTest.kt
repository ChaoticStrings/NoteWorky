package com.noteworky.app

import com.noteworky.app.data.BlockEntity
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.ItemStoreEntity
import com.noteworky.app.data.PurchaseEntity
import com.noteworky.app.data.ShoppingPlan
import com.noteworky.core.QtyUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** Plain JVM test: the plan is pure, no database or Android needed. */
class ShoppingPlanTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private var n = 0
    private fun line(item: String?, amount: Long = 1, unit: QtyUnit = QtyUnit.PCS, price: Long? = null, store: String? = null, checked: Boolean = false) =
        BlockEntity("b${n++}", "note", BlockKind.CHECK, n, text = item ?: "thing", itemId = item, amount = amount, unit = unit, pricePaise = price, storeId = store, checked = checked, createdAt = 0, updatedAt = 0)
    private fun paid(item: String, store: String?, price: Long?, amount: Long, unit: QtyUnit, at: Long = 1000) =
        PurchaseEntity("p${n++}", item, store, price, amount = amount, unit = unit, boughtAt = at, createdAt = at, updatedAt = at)

    @Test fun `tur dal at 2 kg is priced from 500 g at the cheapest store, and grouped there`() {
        val dal = line("dal", 2000, QtyUnit.G)
        val ps = listOf(paid("dal", "dmart", 12000, 500, QtyUnit.G), paid("dal", "reliance", 26000, 1000, QtyUnit.G))
        val plan = ShoppingPlan.plan(listOf(dal), ps, emptyList(), zone)
        val l = plan.byBlock.getValue(dal.id)
        assertEquals("dmart", l.storeId)
        assertEquals(48000L, l.estimatePaise)
        assertEquals(listOf("dmart", "reliance"), l.quotes.map { it.store })
        assertEquals(listOf("dmart"), plan.groups.map { it.storeId })
    }

    @Test fun `a price typed on another open line prices this one before anything is ticked`() {
        val half = line("dal", 500, QtyUnit.G, price = 12000)
        val two = line("dal", 2000, QtyUnit.G)
        val plan = ShoppingPlan.plan(listOf(half, two), emptyList(), emptyList(), zone)
        assertEquals(48000L, plan.byBlock.getValue(two.id).estimatePaise)
        assertEquals(12000L, plan.byBlock.getValue(half.id).estimatePaise)
        assertEquals(60000L, plan.totalPaise)
    }

    @Test fun `the blank row left by Enter is not counted as an item`() {
        val blank = line(null).copy(text = "")
        val rice = line("rice")
        val plan = ShoppingPlan.plan(listOf(rice, blank), emptyList(), emptyList(), zone)
        assertEquals(1, plan.open)
        assertEquals(1, plan.unpriced)
        assertEquals(2, plan.groups.sumOf { it.lines.size }) // still drawn, so it can be typed in
    }

    @Test fun `unknown items stay on their own, last, and are counted as unpriced`() {
        val known = line("rice")
        val bulb = line(null)
        val plan = ShoppingPlan.plan(listOf(bulb, known), listOf(paid("rice", "dmart", 9000, 1, QtyUnit.PCS)), emptyList(), zone)
        assertEquals(listOf("dmart", null), plan.groups.map { it.storeId })
        assertEquals(1, plan.unpriced)
        assertEquals(9000L, plan.totalPaise)
    }

    @Test fun `a store picked on the line wins and uses that store's price`() {
        val dal = line("dal", 1000, QtyUnit.G, store = "reliance")
        val ps = listOf(paid("dal", "dmart", 24000, 1000, QtyUnit.G), paid("dal", "reliance", 26000, 1000, QtyUnit.G))
        val l = ShoppingPlan.plan(listOf(dal), ps, emptyList(), zone).byBlock.getValue(dal.id)
        assertEquals("reliance", l.storeId)
        assertEquals(26000L, l.estimatePaise)
    }

    @Test fun `a typed price beats history, and a link without prices still picks the store`() {
        val a = line("soap", price = 4500)
        val b = line("shampoo")
        val plan = ShoppingPlan.plan(
            listOf(a, b),
            listOf(paid("soap", "dmart", 4000, 1, QtyUnit.PCS)),
            listOf(ItemStoreEntity("l", "shampoo", "medplus", 0, 0)),
            zone,
        )
        assertEquals(4500L, plan.byBlock.getValue(a.id).estimatePaise)
        assertTrue(plan.byBlock.getValue(a.id).typed)
        assertEquals("medplus", plan.byBlock.getValue(b.id).storeId)
        assertNull(plan.byBlock.getValue(b.id).estimatePaise)
    }

    @Test fun `ticked lines and deleted purchases are left out`() {
        val done = line("milk", checked = true)
        val open = line("eggs", 12)
        val gone = paid("eggs", "dmart", 8400, 12, QtyUnit.PCS).copy(deletedAt = 5)
        val plan = ShoppingPlan.plan(listOf(done, open), listOf(gone), emptyList(), zone)
        assertEquals(1, plan.open)
        assertNull(plan.byBlock.getValue(open.id).estimatePaise)
    }
}
