package com.noteworky.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noteworky.app.data.AppDatabase
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.Repository
import com.noteworky.app.data.ScheduleEntity
import com.noteworky.core.AlertLevel
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatRule
import com.noteworky.core.RepeatUnit
import com.noteworky.core.Tag
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class RepositoryTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private var clock = millis(LocalDateTime.of(2027, 1, 5, 9, 0))
    private val changed = mutableListOf<ScheduleEntity>()
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    private fun millis(t: LocalDateTime) = t.atZone(zone).toInstant().toEpochMilli()

    @Before fun setUp() {
        db = AppDatabase.inMemory(ApplicationProvider.getApplicationContext())
        repo = Repository(db, now = { clock }, zone = { zone }, onScheduleChanged = { changed += it })
    }

    @After fun tearDown() = db.close()

    @Test fun `every row gets a uuid, timestamps and no owner yet`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), autoTag = false, title = "Milk")
        val n = repo.noteFull(id)!!
        assertEquals(36, n.note.id.length)
        assertEquals(clock, n.note.updatedAt)
        assertNull(n.note.ownerId)
        assertNull(n.note.deletedAt)
    }

    @Test fun `ticking a shopping line records a purchase and un-ticking removes it`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Medicines")
        val line = repo.addBlock(id, BlockKind.CHECK, "Telma 40")
        repo.setLinePrice(line, 19800)
        repo.toggleCheck(line)
        val bought = db.shop().observePurchases().first()
        assertEquals(1, bought.size)
        assertEquals(19800L, bought.single().pricePaise)

        repo.toggleCheck(line)
        assertTrue(db.shop().observePurchases().first().isEmpty())
        assertEquals(false, db.blocks().block(line)!!.checked)
    }

    @Test fun `the same item on two lists is one catalogue item, not two`() = runTest {
        val a = repo.createNote(listOf(Tag.SHOPPING), false, "DMart")
        val b = repo.createNote(listOf(Tag.SHOPPING), false, "Corner shop")
        val l1 = repo.addBlock(a, BlockKind.CHECK, "Toor dal")
        val l2 = repo.addBlock(b, BlockKind.CHECK, "toor dal ")
        assertEquals(db.blocks().block(l1)!!.itemId, db.blocks().block(l2)!!.itemId)
    }

    @Test fun `checklist lines in a task note do not create shopping items`() = runTest {
        val id = repo.createNote(listOf(Tag.TASK), false, "Insurance")
        val line = repo.addBlock(id, BlockKind.CHECK, "Compare quotes")
        assertNull(db.blocks().block(line)!!.itemId)
    }

    @Test fun `done on a monthly from-done note moves the date and clears ticks`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Monthly medicines")
        val due = millis(LocalDateTime.of(2027, 1, 5, 8, 0))
        repo.saveSchedule(id, Tag.SHOPPING, due, null, null, RepeatRule(1, RepeatUnit.MONTH, RepeatMode.FROM_DONE), AlertLevel.NOTIFY, listOf(0))
        val line = repo.addBlock(id, BlockKind.CHECK, "Telma 40")
        repo.toggleCheck(line)
        clock = millis(LocalDateTime.of(2027, 1, 7, 18, 0))

        val s = repo.noteFull(id)!!.schedule(Tag.SHOPPING)!!
        val previous = repo.markDone(s.id)
        val after = repo.schedule(s.id)!!
        assertEquals(millis(LocalDateTime.of(2027, 2, 7, 8, 0)), after.whenAt)
        assertEquals(false, db.blocks().block(line)!!.checked)
        assertEquals(1, db.shop().observePurchases().first().size) // the purchase itself is kept
        assertNotNull(previous)

        repo.restoreSchedule(previous!!) // Undo
        assertEquals(due, repo.schedule(s.id)!!.whenAt)
    }

    @Test fun `done on a one-off completes it and the alarm is told`() = runTest {
        val id = repo.createNote(listOf(Tag.TASK), false, "Renew licence")
        repo.saveSchedule(id, Tag.TASK, clock + 3_600_000, null, null, null, AlertLevel.NOTIFY, listOf(0))
        val s = repo.noteFull(id)!!.schedule(Tag.TASK)!!
        changed.clear()
        repo.markDone(s.id)
        assertNotNull(repo.schedule(s.id)!!.completedAt)
        assertEquals(1, changed.size)
    }

    @Test fun `removing a tag keeps the note's content and drops only that tag's time`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING, Tag.APPOINTMENT), false, "Movie night")
        repo.addBlock(id, BlockKind.TEXT, "Parking on B2")
        repo.saveSchedule(id, Tag.APPOINTMENT, clock + 86_400_000, null, "Phoenix Mall", null, AlertLevel.NOTIFY, listOf(60))
        repo.saveSchedule(id, Tag.SHOPPING, clock + 3_600_000, null, null, null, AlertLevel.NOTIFY, listOf(0))
        repo.removeTag(id, Tag.APPOINTMENT)
        val n = repo.noteFull(id)!!
        assertEquals(listOf(Tag.SHOPPING), n.tags)
        assertEquals(1, n.blocks.size)
        assertEquals(listOf(Tag.SHOPPING), n.schedules.filter { it.deletedAt == null }.map { it.tag })
        // Re-adding the tag works even though the old row is a tombstone.
        repo.addTag(id, Tag.APPOINTMENT)
        assertEquals(listOf(Tag.SHOPPING, Tag.APPOINTMENT), repo.noteFull(id)!!.tags)
    }

    @Test fun `auto adds tags from text but never re-adds one the user removed`() = runTest {
        val id = repo.createNote(emptyList(), autoTag = true)
        repo.setTitle(id, "Movie tickets ₹380, show at 18:30")
        assertEquals(setOf(Tag.SHOPPING, Tag.APPOINTMENT), repo.noteFull(id)!!.tags.toSet())
        repo.removeTag(id, Tag.SHOPPING)
        repo.setTitle(id, "Movie tickets ₹400, show at 18:30")
        assertEquals(listOf(Tag.APPOINTMENT), repo.noteFull(id)!!.tags)
    }

    @Test fun `auto is off unless asked`() = runTest {
        val id = repo.createNote(emptyList(), autoTag = false)
        repo.setTitle(id, "Atta ₹480")
        assertTrue(repo.noteFull(id)!!.tags.isEmpty())
    }

    @Test fun `buy again adds picked items once, even if tapped twice`() = runTest {
        val old = repo.createNote(listOf(Tag.SHOPPING), false, "Last month")
        val line = repo.addBlock(old, BlockKind.CHECK, "Ecosprin 75")
        repo.toggleCheck(line)
        val itemId = db.blocks().block(line)!!.itemId!!
        val target = repo.createNote(listOf(Tag.SHOPPING), false, "This month")
        repo.addItemsToNote(target, listOf(itemId, itemId))
        repo.addItemsToNote(target, listOf(itemId))
        assertEquals(1, repo.noteFull(target)!!.checks.size)
    }

    @Test fun `deleting a note is a soft delete that can be undone`() = runTest {
        val id = repo.createNote(emptyList(), false, "Ideas")
        repo.deleteNote(id)
        assertNull(repo.noteFull(id))
        assertNotNull(db.notes().note(id)!!.deletedAt) // tombstone stays for future sync
        repo.restoreNote(id)
        assertNotNull(repo.noteFull(id))
    }

    @Test fun `a ticked line records the store you are shopping at and links it`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Medicines")
        val store = repo.storeFor("MedPlus")
        repo.setShopStore(id, store.id)
        val line = repo.addBlock(id, BlockKind.CHECK, "Telma 40")
        repo.toggleCheck(line)
        val p = db.shop().observePurchases().first().single()
        assertEquals(store.id, p.storeId)
        assertEquals(1, db.shop().observeItemStores().first().size)
    }
}
