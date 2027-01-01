package com.noteworky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderingTest {
    @Test fun `a key between two neighbours sorts between them`() {
        assertEquals(1.5, Ordering.between(1.0, 2.0), 0.0)
        assertTrue(Ordering.between(null, 5.0) < 5.0)
        assertTrue(Ordering.between(5.0, null) > 5.0)
        assertEquals(0.0, Ordering.between(null, null), 0.0)
    }

    @Test fun `neighbours passed the wrong way round still give a key between them`() {
        assertEquals(1.5, Ordering.between(2.0, 1.0), 0.0)
    }

    @Test fun `flags when keys get too close to split again`() {
        assertTrue(Ordering.tooClose(1.0, 1.0 + 1e-10))
        assertTrue(!Ordering.tooClose(1.0, 2.0))
        assertTrue(!Ordering.tooClose(null, 2.0))
    }

    @Test fun `moving an item gives the key for its new slot`() {
        val keys = listOf(1.0, 2.0, 3.0, 4.0)
        assertEquals(3.5, Ordering.keyForMove(keys, from = 0, to = 2), 0.0) // a moves after c
        assertEquals(0.0, Ordering.keyForMove(keys, from = 3, to = 0), 0.0) // d to the top
        assertEquals(5.0, Ordering.keyForMove(keys, from = 0, to = 3), 0.0) // a to the bottom
        assertEquals(2.0, Ordering.keyForMove(keys, from = 1, to = 1), 0.0) // no move, same key
    }
}
