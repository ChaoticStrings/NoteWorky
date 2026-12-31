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

    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices) return list
        val m = list.toMutableList()
        val x = m.removeAt(from)
        m.add(to.coerceIn(0, m.size), x)
        return m
    }
}
