package com.noteworky.core

/**
 * Manual order as fractional keys: moving a note writes one row (its new key), not the
 * whole list. That matters for a future sync, where renumbering every row on every drag
 * would make two phones fight. Keys sort ascending; new notes go on top with a smaller key.
 */
object Ordering {
    /** Doubles can be halved about 50 times before two keys collide; renumber well before that. */
    private const val MIN_GAP = 1e-9

    fun between(before: Double?, after: Double?): Double = when {
        before == null && after == null -> 0.0
        before == null -> after!! - 1.0
        after == null -> before + 1.0
        else -> (minOf(before, after) + maxOf(before, after)) / 2.0
    }

    fun tooClose(a: Double?, b: Double?) = a != null && b != null && kotlin.math.abs(a - b) < MIN_GAP

    /** Key for the item at [from] once it sits at index [to] of the same list. */
    fun keyForMove(keys: List<Double>, from: Int, to: Int): Double {
        if (from == to) return keys[from]
        val rest = keys.toMutableList().also { it.removeAt(from) }
        return between(rest.getOrNull(to - 1), rest.getOrNull(to))
    }
}
