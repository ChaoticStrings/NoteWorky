package com.noteworky.core

/**
 * Prices as a shelf tag shows them: per piece, per kilo, per litre. A list line still
 * stores its total (what 2 kg will cost), but people think and type "₹240/kg", so every
 * price box offers both and keeps them in step. Whole paise, integer maths, half-up.
 */
object UnitPrice {
    data class Draft(val perBasePaise: Long, val totalPaise: Long)

    fun base(unit: QtyUnit): Qty = when (unit) {
        QtyUnit.PCS -> Qty(1, QtyUnit.PCS)
        QtyUnit.G -> Qty(1000, QtyUnit.G)
        QtyUnit.ML -> Qty(1000, QtyUnit.ML)
    }

    fun suffix(unit: QtyUnit): String = when (unit) {
        QtyUnit.PCS -> "/pc"
        QtyUnit.G -> "/kg"
        QtyUnit.ML -> "/L"
    }

    /** "per piece", "per kg", "per litre", for field labels. */
    fun perWord(unit: QtyUnit): String = when (unit) {
        QtyUnit.PCS -> "per piece"
        QtyUnit.G -> "per kg"
        QtyUnit.ML -> "per litre"
    }

    fun label(perBasePaise: Long, unit: QtyUnit): String = Money.format(perBasePaise) + suffix(unit)

    /** What [qty] costs at [perBasePaise] per piece/kg/L. Null past the ₹10 crore sanity cap. */
    fun total(perBasePaise: Long, qty: Qty): Long? {
        val t = PriceBook.scale(perBasePaise, base(qty.unit), qty) ?: return null
        return if (t in 1 until Money.MAX_PAISE_EXCLUSIVE) t else null
    }

    fun perBase(totalPaise: Long, qty: Qty): Long = PriceBook.scale(totalPaise, qty, base(qty.unit))!!

    /**
     * The amount on a line changed: keep the price per unit, so 2 kg at ₹480 becomes 3 kg at ₹720.
     * Across units (pieces to kilos) the old price means nothing, so it is dropped.
     */
    fun rescale(totalPaise: Long, from: Qty, to: Qty): Long? {
        if (from.unit != to.unit) return null
        if (from == to) return totalPaise
        return total(perBase(totalPaise, from), to)
    }

    fun fromPerBase(text: String, qty: Qty): Draft? {
        val per = Money.parse(text)?.takeIf { it > 0 } ?: return null
        val t = total(per, qty) ?: return null
        return Draft(per, t)
    }

    fun fromTotal(text: String, qty: Qty): Draft? {
        val t = Money.parse(text)?.takeIf { it > 0 } ?: return null
        return Draft(perBase(t, qty), t)
    }

    /** Text to prefill an editable box: "240", "1250.5", never "₹1,250.50". */
    fun field(paise: Long?): String {
        if (paise == null) return ""
        val r = paise / 100
        val p = paise % 100
        return if (p == 0L) "$r" else "$r." + "%02d".format(p).trimEnd('0')
    }
}
