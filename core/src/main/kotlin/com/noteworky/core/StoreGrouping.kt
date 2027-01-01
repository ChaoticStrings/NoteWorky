package com.noteworky.core

/**
 * Splits what is left on a shopping list by the store you would buy it at.
 * A store picked on the line wins; then the cheapest known store; then the last store
 * it was bought at. Items with no store at all stay in their own group (store = null), last.
 */
object StoreGrouping {
    data class Line(val id: String, val pinnedStore: String?, val cheapestStore: String?, val lastStore: String?)
    data class Group(val store: String?, val lineIds: List<String>)

    fun storeOf(l: Line): String? = l.pinnedStore ?: l.cheapestStore ?: l.lastStore

    fun group(lines: List<Line>): List<Group> {
        val byStore = lines.groupBy(::storeOf)
        val known = byStore.filterKeys { it != null }.map { (s, ls) -> Group(s, ls.map { it.id }) }
            .sortedWith(compareByDescending<Group> { it.lineIds.size }.thenBy { it.store!!.lowercase() })
        val unknown = byStore[null]?.let { Group(null, it.map { l -> l.id }) }
        return known + listOfNotNull(unknown)
    }
}
