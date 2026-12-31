package com.noteworky.core

/**
 * Money is always whole paise in a Long. Never Double: 0.1 + 0.2 != 0.3 in
 * floating point, and totals would drift by a paisa here and there.
 */
object Money {
    /** Ten crore rupees. Anything at or above this is treated as a typo. */
    private const val MAX_PAISE_EXCLUSIVE = 100_000_000L * 100

    private val prefix = Regex("^(₹|rs\\.?|inr)\\s*", RegexOption.IGNORE_CASE)
    private val shape = Regex("^(\\d{1,3}(,\\d{2,3})*|\\d+)?(\\.\\d{1,2})?$")

    /** Returns paise, or null when the box is empty or the text is not a price. */
    fun parse(input: String): Long? {
        val s = input.trim().replace(prefix, "").trim()
        if (s.isEmpty() || !shape.matches(s)) return null
        val (whole, frac) = s.split('.').let { it[0] to it.getOrNull(1) }
        if (whole.isEmpty() && frac == null) return null
        val rupees = whole.replace(",", "").ifEmpty { "0" }.toLongOrNull() ?: return null
        if (rupees >= MAX_PAISE_EXCLUSIVE / 100) return null
        val paise = when (frac?.length) {
            null -> 0L
            1 -> frac.toLong() * 10
            else -> frac.toLong()
        }
        return rupees * 100 + paise
    }

    /** "₹1,30,200" or "₹198.50". Indian digit grouping (lakh, crore). */
    fun format(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = kotlin.math.abs(paise)
        val rupees = (abs / 100).toString()
        val p = abs % 100
        val grouped = if (rupees.length <= 3) rupees else {
            val last3 = rupees.takeLast(3)
            val rest = rupees.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
            "$rest,$last3"
        }
        return sign + "₹" + grouped + if (p == 0L) "" else ".%02d".format(p)
    }
}
