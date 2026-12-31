package com.noteworky.core

object Checklist {
    interface Orderable {
        val position: Int
        val checked: Boolean
    }

    /** Ticked items move below but stay, so they can be un-ticked (story 13). */
    fun <T : Orderable> split(rows: List<T>): Pair<List<T>, List<T>> =
        rows.sortedBy { it.position }.partition { !it.checked }

    fun progress(done: Int, total: Int): String? = if (total == 0) null else "$done of $total"

    /** "Done of total" over (text, ticked) lines. Empty lines are placeholders, not items, so they don't count. */
    fun progressOf(lines: List<Pair<String, Boolean>>): String? {
        val real = lines.filter { it.first.isNotBlank() }
        return progress(real.count { it.second }, real.size)
    }

    /**
     * A checklist line wraps like text, so Enter arrives as a newline in the text.
     * Returns the line to keep, then one new item per extra line. Enter at the end gives
     * one empty item to type into; Enter on an empty line adds nothing.
     */
    fun splitOnEnter(text: String): List<String> {
        val parts = text.split(Regex("\r?\n"))
        if (parts.size == 1) return parts
        val first = parts[0]
        val rest = parts.drop(1).filter { it.isNotBlank() }
        return when {
            rest.isNotEmpty() -> listOf(first) + rest
            first.isBlank() -> listOf(first)
            else -> listOf(first, "")
        }
    }

    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices) return list
        val m = list.toMutableList()
        val x = m.removeAt(from)
        m.add(to.coerceIn(0, m.size), x)
        return m
    }
}
