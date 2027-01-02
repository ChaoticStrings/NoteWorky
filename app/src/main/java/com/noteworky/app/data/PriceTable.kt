package com.noteworky.app.data

import com.noteworky.core.BulkPrices
import com.noteworky.core.QtyUnit
import com.noteworky.core.UnitPrice

/**
 * Rows for the "Update prices" screen: every item at every store it is sold at (linked,
 * or has a price there), with the latest price there per piece/kg/L. Pure, so tested on the JVM.
 */
object PriceTable {
    fun rows(items: List<ItemEntity>, stores: List<StoreEntity>, purchases: List<PurchaseEntity>, links: List<ItemStoreEntity>): List<BulkPrices.Row> {
        val liveItems = items.filter { it.deletedAt == null }.associateBy { it.id }
        val liveStores = stores.filter { it.deletedAt == null }
        val storeOrder = liveStores.withIndex().associate { (i, s) -> s.id to i }
        val ps = purchases.filter { it.deletedAt == null && it.itemId in liveItems }
        // The unit an item is usually bought in: its most recent entry anywhere.
        val usualUnit = ps.groupBy { it.itemId }.mapValues { (_, v) -> v.maxBy { it.boughtAt }.unit }
        val pairs = (ps.mapNotNull { p -> p.storeId?.let { p.itemId to it } } +
            links.filter { it.deletedAt == null && it.itemId in liveItems }.map { it.itemId to it.storeId })
            .filter { (_, s) -> s in storeOrder }
            .distinct()
        return pairs.map { (itemId, storeId) ->
            val latest = ps.filter { it.itemId == itemId && it.storeId == storeId && it.pricePaise != null }.maxByOrNull { it.boughtAt }
            val unit = latest?.unit ?: usualUnit[itemId] ?: QtyUnit.PCS
            BulkPrices.Row(itemId, storeId, unit, latest?.let { UnitPrice.perBase(it.pricePaise!!, it.qty) })
        }.sortedWith(compareBy<BulkPrices.Row>({ storeOrder.getValue(it.storeId) }, { liveItems.getValue(it.itemId).name.lowercase() }))
    }
}
