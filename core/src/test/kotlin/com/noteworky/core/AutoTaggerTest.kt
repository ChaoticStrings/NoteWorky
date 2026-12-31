package com.noteworky.core

import kotlin.test.Test
import kotlin.test.assertEquals

class AutoTaggerTest {
    private fun t(s: String) = AutoTagger.suggest(s)

    @Test fun `a price suggests Shopping`() {
        assertEquals(setOf(Tag.SHOPPING), t("Atta 10 kg ₹480"))
        assertEquals(setOf(Tag.SHOPPING), t("onions rs 40"))
    }

    @Test fun `a clock time suggests Appointment`() {
        assertEquals(setOf(Tag.APPOINTMENT), t("Meetup at 18:30 near the mall"))
        assertEquals(setOf(Tag.APPOINTMENT), t("seminar 10am"))
        assertEquals(setOf(Tag.APPOINTMENT), t("dentist at 5 pm"))
    }

    @Test fun `deadline words suggest Task`() {
        assertEquals(setOf(Tag.TASK), t("Renew bike insurance"))
        assertEquals(setOf(Tag.TASK), t("Submit the form, due Friday"))
    }

    @Test fun `several signals give several tags`() {
        assertEquals(setOf(Tag.SHOPPING, Tag.APPOINTMENT), t("Movie tickets ₹380 each, show at 18:30"))
    }

    @Test fun `plain text gives no tags`() {
        assertEquals(emptySet(), t("Ideas for the garden"))
        assertEquals(emptySet(), t(""))
    }

    @Test fun `numbers that are not prices or times do not trigger`() {
        // Pitfall: "2 L" of milk, "Screen 3" and "40 mg" are not prices or times.
        assertEquals(emptySet(), t("Milk 2 L"))
        assertEquals(emptySet(), t("Telma 40 mg, Screen 3, 25:99"))
    }
}
