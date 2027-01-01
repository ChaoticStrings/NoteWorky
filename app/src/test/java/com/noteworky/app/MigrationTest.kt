package com.noteworky.app

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.noteworky.app.data.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * v1 -> v2 on a database shaped exactly like v1 (from schemas/1.json). Pitfall guarded:
 * a migration that compiles but loses or mangles notes only shows up on a real phone
 * with real data, where it cannot be undone.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun `v1 notes, prices and places survive into v2`() {
        helper.createDatabase("m.db", 1).apply {
            execSQL("INSERT INTO notes (id, title, autoTag, autoDismissed, createdAt, updatedAt) VALUES ('old', 'Old', 0, '', 1, 100)")
            execSQL("INSERT INTO notes (id, title, autoTag, autoDismissed, createdAt, updatedAt) VALUES ('new', 'New', 0, '', 2, 200)")
            execSQL("INSERT INTO blocks (id, noteId, kind, position, text, checked, quantity, pricePaise, createdAt, updatedAt) VALUES ('b', 'old', 'CHECK', 0, 'Tickets', 0, 4, 38000, 1, 1)")
            execSQL("INSERT INTO purchases (id, itemId, pricePaise, quantity, boughtAt, createdAt, updatedAt) VALUES ('p', 'i', 19800, 2, 5, 5, 5)")
            execSQL("INSERT INTO schedules (id, noteId, tag, whenAt, anchorAt, place, alertLevel, alertOffsets, createdAt, updatedAt) VALUES ('s', 'old', 'APPOINTMENT', 10, 10, 'Phoenix Mall', 'NOTIFY', '0', 1, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate("m.db", 2, true, AppDatabase.MIGRATION_1_2)

        db.query("SELECT id FROM notes ORDER BY sortKey").use { c ->
            val ids = buildList { while (c.moveToNext()) add(c.getString(0)) }
            assertEquals(listOf("new", "old"), ids) // same order v1 showed: last edited on top
        }
        db.query("SELECT place FROM notes WHERE id = 'old'").use { c -> c.moveToFirst(); assertEquals("Phoenix Mall", c.getString(0)) }
        db.query("SELECT amount, unit, pricePaise, caption FROM blocks WHERE id = 'b'").use { c ->
            c.moveToFirst()
            assertEquals(4L, c.getLong(0))
            assertEquals("PCS", c.getString(1))
            assertEquals(152000L, c.getLong(2)) // 4 x ₹380, now the line total
            assertEquals("", c.getString(3))
        }
        db.query("SELECT amount, pricePaise FROM purchases WHERE id = 'p'").use { c ->
            c.moveToFirst()
            assertEquals(2L, c.getLong(0))
            assertEquals(39600L, c.getLong(1))
        }
    }
}
