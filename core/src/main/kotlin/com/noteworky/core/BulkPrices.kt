package com.noteworky.core

/**
 * The "update prices" screen: one row per item per store, each showing the price per
 * piece/kg/L. Only rows whose box was changed are saved. A blank box never deletes a price.
 */
object BulkPrices {
    data class Row(val itemId: String, val storeId: String, val unit: QtyUnit, val perBasePaise: Long?)
    data class Change(val itemId: String, val storeId: String, val unit: QtyUnit, val perBasePaise: Long)
    data class Result(val changes: List<Change>, val invalid: Set<String>)

    fun key(itemId: String, storeId: String) = "$itemId@$storeId"

    fun changes(rows: List<Row>, edits: Map<String, String>): Result {
        val changes = mutableListOf<Change>()
        val invalid = mutableSetOf<String>()
        for (r in rows) {
            val k = key(r.itemId, r.storeId)
            val text = edits[k]?.trim() ?: continue
            if (text.isEmpty()) continue
            val p = Money.parse(text)?.takeIf { it > 0 }
            when {
                p == null -> invalid += k
                p != r.perBasePaise -> changes += Change(r.itemId, r.storeId, r.unit, p)
            }
        }
        return Result(changes, invalid)
    }

    /** Price moved by [percent], rounded to the nearest whole rupee, never under ₹1. */
    fun adjust(paise: Long, percent: Int): Long {
        val raw = paise * (100 + percent)
        val rupees = (raw + 5_000) / 10_000
        return (rupees * 100).coerceAtLeast(100)
    }

    fun percentEdits(rows: List<Row>, percent: Int): Map<String, String> =
        rows.filter { it.perBasePaise != null }
            .associate { key(it.itemId, it.storeId) to UnitPrice.field(adjust(it.perBasePaise!!, percent)) }
}
