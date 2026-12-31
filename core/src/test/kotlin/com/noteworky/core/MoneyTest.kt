package com.noteworky.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyTest {
    // ---- Parsing what people type in a price box ----

    @Test fun `plain rupees`() = assertEquals(19800L, Money.parse("198"))
    @Test fun `rupee sign and spaces`() = assertEquals(19800L, Money.parse("  ₹ 198 "))
    @Test fun `Rs prefix in any case`() {
        assertEquals(4000L, Money.parse("Rs 40"))
        assertEquals(4000L, Money.parse("rs.40"))
        assertEquals(4000L, Money.parse("INR 40"))
    }
    @Test fun `paise with one or two decimals`() {
        assertEquals(19850L, Money.parse("198.5"))
        assertEquals(19805L, Money.parse("198.05"))
        assertEquals(50L, Money.parse(".50"))
    }
    @Test fun `western and Indian digit grouping`() {
        assertEquals(130200L, Money.parse("1,302"))
        assertEquals(13020000L, Money.parse("1,30,200"))
        assertEquals(13020000L, Money.parse("130,200"))
    }
    @Test fun `zero is a valid price (free sample)`() = assertEquals(0L, Money.parse("0"))
    @Test fun `empty means no price, not zero`() {
        assertNull(Money.parse(""))
        assertNull(Money.parse("   "))
        assertNull(Money.parse("₹"))
    }
    @Test fun `rejects negatives, three decimals and junk`() {
        assertNull(Money.parse("-40"))
        assertNull(Money.parse("19.999"))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse("12abc"))
        assertNull(Money.parse("1.2.3"))
        assertNull(Money.parse("1,,000"))
        assertNull(Money.parse(","))
    }
    @Test fun `rejects absurd amounts so a typo cannot wreck totals`() {
        assertNull(Money.parse("100000000")) // ten crore and up
        assertEquals(9999999999L, Money.parse("99999999.99"))
    }

    // ---- Formatting ----

    @Test fun `formats whole rupees without paise`() = assertEquals("₹198", Money.format(19800))
    @Test fun `formats paise when present`() = assertEquals("₹198.50", Money.format(19850))
    @Test fun `formats with Indian grouping`() {
        assertEquals("₹1,302", Money.format(130200))
        assertEquals("₹1,30,200", Money.format(13020000))
        assertEquals("₹12,34,56,789", Money.format(123456789_00))
        assertEquals("₹0", Money.format(0))
    }
}
