package com.noteworky.core

/**
 * How much of something is on a list line or was bought. Whole numbers only, in the
 * smallest unit a shop would use (pieces, grams, millilitres), so 1.5 kg is 1500 g and
 * no floating point ever touches a quantity or a price.
 */
enum class QtyUnit { PCS, G, ML }

data class Qty(val amount: Long, val unit: QtyUnit) {
    init {
        require(amount in 1..MAX_AMOUNT) { "amount must be 1..$MAX_AMOUNT, was $amount" }
    }

    /** "× 3", "500 g", "1.5 kg", "750 ml", "2 L". */
    fun label(): String = when (unit) {
        QtyUnit.PCS -> "× $amount"
        QtyUnit.G -> if (amount >= 1000) thousandths(amount) + " kg" else "$amount g"
        QtyUnit.ML -> if (amount >= 1000) thousandths(amount) + " L" else "$amount ml"
    }

    fun up(): Qty = when (unit) {
        QtyUnit.PCS -> copy(amount = (amount + 1).coerceAtMost(MAX_AMOUNT))
        else -> copy(amount = LADDER.firstOrNull { it > amount } ?: ((amount / BIG_STEP + 1) * BIG_STEP).coerceAtMost(MAX_AMOUNT))
    }

    fun down(): Qty = when (unit) {
        QtyUnit.PCS -> copy(amount = (amount - 1).coerceAtLeast(1))
        else -> copy(amount = LADDER.lastOrNull { it < amount } ?: amount)
    }

    /** A new unit starts from the usual pack size, not the old number (2 pieces must not become 2 g). */
    fun withUnit(u: QtyUnit): Qty = if (u == unit) this else when (u) {
        QtyUnit.PCS -> Qty(1, u)
        QtyUnit.G -> Qty(500, u)
        QtyUnit.ML -> Qty(1000, u)
    }

    companion object {
        const val MAX_AMOUNT = 1_000_000L
        private const val BIG_STEP = 5_000L
        private val LADDER = listOf(50L, 100, 200, 250, 500, 1000, 1500, 2000, 2500, 3000, 4000, 5000, 10_000, 15_000, 20_000, 25_000)
        val ONE = Qty(1, QtyUnit.PCS)

        private fun thousandths(n: Long): String {
            val whole = n / 1000
            val frac = (n % 1000).toString().padStart(3, '0').trimEnd('0')
            return if (frac.isEmpty()) "$whole" else "$whole.$frac"
        }

        private val UNITS = mapOf(
            "g" to (QtyUnit.G to 1L), "gm" to (QtyUnit.G to 1L), "gms" to (QtyUnit.G to 1L), "gram" to (QtyUnit.G to 1L), "grams" to (QtyUnit.G to 1L),
            "kg" to (QtyUnit.G to 1000L), "kgs" to (QtyUnit.G to 1000L), "kilo" to (QtyUnit.G to 1000L), "kilos" to (QtyUnit.G to 1000L),
            "ml" to (QtyUnit.ML to 1L),
            "l" to (QtyUnit.ML to 1000L), "ltr" to (QtyUnit.ML to 1000L), "ltrs" to (QtyUnit.ML to 1000L), "litre" to (QtyUnit.ML to 1000L),
            "litres" to (QtyUnit.ML to 1000L), "liter" to (QtyUnit.ML to 1000L), "liters" to (QtyUnit.ML to 1000L),
            "pc" to (QtyUnit.PCS to 1L), "pcs" to (QtyUnit.PCS to 1L), "piece" to (QtyUnit.PCS to 1L), "pieces" to (QtyUnit.PCS to 1L),
        )
        val UNIT_PATTERN = UNITS.keys.sortedByDescending { it.length }.joinToString("|")
        private val shape = Regex("^(?:[x×]\\s*)?(\\d{1,7})(?:\\.(\\d{1,3}))?\\s*($UNIT_PATTERN)?$", RegexOption.IGNORE_CASE)

        /** "2kg", "500 gm", "1.5 L", "x6", "12". Null when it isn't a whole shop amount. */
        fun parse(input: String): Qty? {
            val m = shape.matchEntire(input.trim()) ?: return null
            val (whole, frac, unitText) = m.destructured
            val (unit, factor) = if (unitText.isEmpty()) QtyUnit.PCS to 1L else UNITS.getValue(unitText.lowercase())
            val fracPart = frac.padEnd(3, '0')
            // Sub-unit fractions only make sense when the factor can absorb them (kg -> g).
            val amount = when {
                frac.isEmpty() -> whole.toLong() * factor
                factor == 1000L -> whole.toLong() * 1000 + fracPart.toLong()
                else -> return null
            }
            return if (amount in 1..MAX_AMOUNT) Qty(amount, unit) else null
        }
    }
}

/** Splits "Tur dal 2kg" into the item and its amount. A bare number stays in the name ("Telma 40"). */
object LineParser {
    data class Parsed(val name: String, val qty: Qty?)

    private val tail = Regex(
        "^(.*?\\S)\\s+((?:[x×]\\s*\\d{1,7})|(?:\\d{1,7}(?:\\.\\d{1,3})?\\s*(?:${Qty.UNIT_PATTERN})))$",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String): Parsed {
        val t = text.trim()
        val m = tail.matchEntire(t) ?: return Parsed(t, null)
        val qty = Qty.parse(m.groupValues[2]) ?: return Parsed(t, null)
        return Parsed(m.groupValues[1].trim(), qty)
    }
}
