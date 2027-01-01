package com.noteworky.core

import java.time.LocalDateTime

/**
 * Prices are remembered as "paid this much for this amount", then scaled to whatever
 * amount is on the list now: tur dal 500 g for ₹120 means 2 kg is about ₹480.
 * Comparisons are done in whole paise with integer maths, never per-gram doubles.
 */
object PriceBook {
    data class Paid(val at: LocalDateTime, val store: String?, val totalPaise: Long?, val qty: Qty)

    /** What [target] would cost at [store], from that store's latest price. */
    data class Quote(val store: String?, val estimatePaise: Long, val basedOn: Paid)

    fun scale(totalPaise: Long, from: Qty, to: Qty): Long? {
        if (from.unit != to.unit) return null
        // Half-up rounding: (2 * total * to + from) / (2 * from).
        return (2 * totalPaise * to.amount + from.amount) / (2 * from.amount)
    }

    /** One quote per store (unknown store counts as one), cheapest first; ties go to the newer price. */
    fun quotes(history: List<Paid>, target: Qty): List<Quote> =
        history.asSequence()
            .filter { it.totalPaise != null && it.qty.unit == target.unit }
            .groupBy { it.store }
            .map { (store, buys) ->
                val latest = buys.maxBy { it.at }
                Quote(store, scale(latest.totalPaise!!, latest.qty, target)!!, latest)
            }
            .sortedWith(compareBy<Quote> { it.estimatePaise }.thenByDescending { it.basedOn.at })

    fun best(history: List<Paid>, target: Qty): Quote? = quotes(history, target).firstOrNull()

    /** "₹240/kg", "₹60/L", "₹95/pc". */
    fun unitLabel(totalPaise: Long, qty: Qty): String {
        val (per, suffix) = when (qty.unit) {
            QtyUnit.PCS -> Qty(1, QtyUnit.PCS) to "/pc"
            QtyUnit.G -> Qty(1000, QtyUnit.G) to "/kg"
            QtyUnit.ML -> Qty(1000, QtyUnit.ML) to "/L"
        }
        return Money.format(scale(totalPaise, qty, per)!!) + suffix
    }
}
