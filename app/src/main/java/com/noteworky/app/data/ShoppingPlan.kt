package com.noteworky.app.data

import com.noteworky.core.PriceBook
import com.noteworky.core.StoreGrouping
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * What's left on a shopping list, grouped by the store to buy each thing at, with an
 * estimate per line. Pure: no database, so it is tested with plain data.
 *
 * Store per line: picked on the line > cheapest known (latest price per store) >
 * last store it was bought at > any store it is linked to > unknown.
 * Estimate per line: price typed on the line > that store's price scaled to the amount >
 * the cheapest price anywhere. An estimate is never saved as a price paid.
 */
object ShoppingPlan {
    data class LinePlan(
        val block: BlockEntity,
        val storeId: String?,
        val estimatePaise: Long?,
        /** True when the price was typed on this line, not guessed from history. */
        val typed: Boolean,
        /** Every store's price for this amount, cheapest first. */
        val quotes: List<PriceBook.Quote>,
    )

    data class Group(val storeId: String?, val lines: List<LinePlan>) {
        val subtotalPaise get() = lines.sumOf { it.estimatePaise ?: 0 }
    }

    data class Plan(val groups: List<Group>, val byBlock: Map<String, LinePlan>) {
        val open get() = groups.sumOf { it.lines.size }
        val totalPaise get() = groups.sumOf { it.subtotalPaise }
        val unpriced get() = groups.sumOf { g -> g.lines.count { it.estimatePaise == null } }
        val hasStores get() = groups.any { it.storeId != null }
    }

    fun history(ps: List<PurchaseEntity>, zone: ZoneId): List<PriceBook.Paid> =
        ps.filter { it.deletedAt == null }.map { PriceBook.Paid(LocalDateTime.ofInstant(Instant.ofEpochMilli(it.boughtAt), zone), it.storeId, it.pricePaise, it.qty) }

    fun line(b: BlockEntity, purchases: List<PurchaseEntity>, links: List<ItemStoreEntity>, zone: ZoneId): LinePlan {
        val mine = purchases.filter { it.itemId == b.itemId && b.itemId != null && it.deletedAt == null }
        val quotes = PriceBook.quotes(history(mine, zone), b.qty)
        val cheapest = quotes.firstOrNull { it.store != null }?.store
        val last = mine.filter { it.storeId != null }.maxByOrNull { it.boughtAt }?.storeId
            ?: links.firstOrNull { it.itemId == b.itemId && b.itemId != null && it.deletedAt == null }?.storeId
        val store = StoreGrouping.storeOf(StoreGrouping.Line(b.id, b.storeId, cheapest, last))
        val estimate = b.pricePaise ?: quotes.firstOrNull { it.store == store }?.estimatePaise ?: quotes.firstOrNull()?.estimatePaise
        return LinePlan(b, store, estimate, b.pricePaise != null, quotes)
    }

    fun plan(openLines: List<BlockEntity>, purchases: List<PurchaseEntity>, links: List<ItemStoreEntity>, zone: ZoneId): Plan {
        val lines = openLines.filter { it.kind == BlockKind.CHECK && !it.checked }.map { line(it, purchases, links, zone) }
        val byId = lines.associateBy { it.block.id }
        val groups = StoreGrouping.group(lines.map { StoreGrouping.Line(it.block.id, it.storeId, null, null) })
            .map { g -> Group(g.store, g.lineIds.map(byId::getValue)) }
        return Plan(groups, byId)
    }
}
