package com.noteworky.core

import java.time.LocalDateTime

object PriceMath {
    data class Line(val quantity: Int, val unitPricePaise: Long?, val ticked: Boolean)

    /** Total for what is still to buy. Unpriced lines are counted, never added as zero. */
    data class Estimate(val totalPaise: Long, val pricedLines: Int, val unpricedLines: Int)

    fun estimate(lines: List<Line>): Estimate {
        val open = lines.filterNot { it.ticked }
        val priced = open.filter { it.unitPricePaise != null }
        return Estimate(
            totalPaise = priced.sumOf { it.unitPricePaise!! * it.quantity.coerceAtLeast(1) },
            pricedLines = priced.size,
            unpricedLines = open.size - priced.size,
        )
    }

    data class Paid(val at: LocalDateTime, val store: String?, val pricePaise: Long?)

    data class Summary(
        val lastPaise: Long,
        val lastStore: String?,
        val lastAt: LocalDateTime,
        /** Lowest price among the recent buys: the number to bargain towards. */
        val askForPaise: Long,
        val askForStore: String?,
        val askForAt: LocalDateTime,
    )

    const val DEFAULT_RECENT_BUYS = 6

    fun summary(history: List<Paid>, recentBuys: Int = DEFAULT_RECENT_BUYS): Summary? {
        val recent = recentPriced(history, recentBuys)
        val last = recent.firstOrNull() ?: return null
        // On a tie, the newer one wins (stable sort keeps newest-first order).
        val best = recent.minBy { it.pricePaise!! }
        return Summary(last.pricePaise!!, last.store, last.at, best.pricePaise!!, best.store, best.at)
    }

    fun lowestByStore(history: List<Paid>, recentBuys: Int = DEFAULT_RECENT_BUYS): Map<String, Long> =
        recentPriced(history, recentBuys)
            .filter { it.store != null }
            .groupBy { it.store!! }
            .mapValues { (_, v) -> v.minOf { it.pricePaise!! } }

    private fun recentPriced(history: List<Paid>, n: Int) =
        history.filter { it.pricePaise != null }.sortedByDescending { it.at }.take(n.coerceAtLeast(1))
}
