package com.noteworky.core

import org.junit.Assert.assertEquals
import org.junit.Test

class StoreGroupingTest {
    private fun line(id: String, pinned: String? = null, cheapest: String? = null, last: String? = null) =
        StoreGrouping.Line(id, pinned, cheapest, last)

    @Test fun `known items group under a store, unknown ones stay on their own`() {
        val groups = StoreGrouping.group(
            listOf(
                line("dal", cheapest = "DMart"),
                line("bulb"),
                line("rice", cheapest = "DMart"),
                line("telma", last = "MedPlus"),
            ),
        )
        assertEquals(listOf("DMart", "MedPlus", null), groups.map { it.store })
        assertEquals(listOf("dal", "rice"), groups[0].lineIds)
        assertEquals(listOf("bulb"), groups.last().lineIds)
    }

    @Test fun `a store picked on the line beats the cheapest, and cheapest beats last`() {
        val groups = StoreGrouping.group(listOf(line("a", pinned = "Kirana", cheapest = "DMart", last = "Reliance"), line("b", cheapest = "DMart", last = "Reliance")))
        assertEquals(listOf("DMart", "Kirana"), groups.map { it.store })
    }

    @Test fun `stores with more to buy come first, ties by name`() {
        val groups = StoreGrouping.group(listOf(line("1", cheapest = "Zed"), line("2", cheapest = "Amul"), line("3", cheapest = "Zed")))
        assertEquals(listOf("Zed", "Amul"), groups.map { it.store })
        val tie = StoreGrouping.group(listOf(line("1", cheapest = "Zed"), line("2", cheapest = "Amul")))
        assertEquals(listOf("Amul", "Zed"), tie.map { it.store })
    }

    @Test fun `when nothing is known there is a single untitled group, and no groups for an empty list`() {
        assertEquals(listOf<String?>(null), StoreGrouping.group(listOf(line("x"), line("y"))).map { it.store })
        assertEquals(0, StoreGrouping.group(emptyList<StoreGrouping.Line>()).size)
    }
}
