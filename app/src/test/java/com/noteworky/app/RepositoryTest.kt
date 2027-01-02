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
        repo.saveSchedule(id, Tag.SHOPPING, due, RepeatRule(1, RepeatUnit.MONTH, RepeatMode.FROM_DONE), AlertLevel.NOTIFY, listOf(0))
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
        repo.saveSchedule(id, Tag.TASK, clock + 3_600_000, null, AlertLevel.NOTIFY, listOf(0))
        val s = repo.noteFull(id)!!.schedule(Tag.TASK)!!
        changed.clear()
        repo.markDone(s.id)
        assertNotNull(repo.schedule(s.id)!!.completedAt)
        assertEquals(1, changed.size)
    }

    @Test fun `removing a tag keeps the note's content and drops only that tag's time`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING, Tag.APPOINTMENT), false, "Movie night")
        repo.addBlock(id, BlockKind.TEXT, "Parking on B2")
        repo.saveSchedule(id, Tag.APPOINTMENT, clock + 86_400_000, null, AlertLevel.NOTIFY, listOf(60))
        repo.saveSchedule(id, Tag.SHOPPING, clock + 3_600_000, null, AlertLevel.NOTIFY, listOf(0))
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

    // ------------------------------------------------------------------ v2

    private suspend fun timed(tags: List<Tag>, title: String, rule: RepeatRule? = null): Pair<String, Tag?> {
        val id = repo.createNote(tags, false, title)
        val tag = tags.firstOrNull()
        repo.saveSchedule(id, tag, millis(LocalDateTime.of(2027, 1, 6, 9, 0)), rule, AlertLevel.NOTIFY, listOf(0))
        return id to tag
    }

    @Test fun `new notes go on top, and moving writes only the moved note`() = runTest {
        val a = repo.createNote(emptyList(), false, "A"); clock += 1000
        val b = repo.createNote(emptyList(), false, "B"); clock += 1000
        val c = repo.createNote(emptyList(), false, "C")
        assertEquals(listOf("C", "B", "A"), repo.observeAllNotes().first().map { it.note.title })
        repo.move(c, toIndex = 2) // C to the bottom
        assertEquals(listOf("B", "A", "C"), repo.observeAllNotes().first().map { it.note.title })
        repo.move(a, toIndex = 0)
        assertEquals(listOf("A", "B", "C"), repo.observeAllNotes().first().map { it.note.title })
        assertEquals(setOf(a, b, c), repo.observeAllNotes().first().map { it.note.id }.toSet())
    }

    @Test fun `editing a note no longer makes it jump to the top`() = runTest {
        val a = repo.createNote(emptyList(), false, "A"); clock += 1000
        repo.createNote(emptyList(), false, "B"); clock += 1000
        repo.setTitle(a, "A edited")
        assertEquals(listOf("B", "A edited"), repo.observeAllNotes().first().map { it.note.title })
    }

    @Test fun `finishing a one-off note completes its time and takes it off the list`() = runTest {
        val (id, _) = timed(listOf(Tag.TASK), "Pay rent")
        val out = repo.finish(id)!!
        val n = repo.noteFull(id)!!
        assertNotNull(n.note.finishedAt)
        assertTrue(out.finishedNote)
        assertNotNull(n.schedules.single().completedAt)
        repo.undoFinish(out)
        val back = repo.noteFull(id)!!
        assertNull(back.note.finishedAt)
        assertNull(back.schedules.single().completedAt)
    }

    @Test fun `finishing a repeating note moves it to the next date and keeps it on the list`() = runTest {
        val (id, _) = timed(listOf(Tag.SHOPPING), "Medicines", RepeatRule(1, RepeatUnit.MONTH, RepeatMode.FIXED))
        val out = repo.finish(id)!!
        val n = repo.noteFull(id)!!
        assertNull(n.note.finishedAt)
        assertTrue(!out.finishedNote)
        assertEquals(millis(LocalDateTime.of(2027, 2, 6, 9, 0)), n.schedules.single().whenAt)
    }

    @Test fun `a plain note without a time can be finished and reopened`() = runTest {
        val id = repo.createNote(emptyList(), false, "Idea")
        repo.finish(id)
        assertNotNull(repo.noteFull(id)!!.note.finishedAt)
        repo.reopen(id)
        assertNull(repo.noteFull(id)!!.note.finishedAt)
    }

    @Test fun `duplicate copies tags, lines and times, lands right above, and shares no purchase`() = runTest {
        val (id, _) = timed(listOf(Tag.SHOPPING), "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "Rice")
        repo.toggleCheck(line)
        clock += 1000
        repo.createNote(emptyList(), false, "Newer")
        val copy = repo.duplicate(id)!!
        val c = repo.noteFull(copy)!!
        assertEquals("Groceries (copy)", c.note.title)
        assertEquals(listOf(Tag.SHOPPING), c.tags)
        assertEquals("Rice", c.checks.single().text)
        assertNull(c.checks.single().purchaseId)
        assertEquals(1, c.schedules.size)
        assertTrue(c.schedules.single().id != repo.noteFull(id)!!.schedules.single().id)
        assertEquals(AlertLevel.QUIET, c.schedules.single().alertLevel)
        assertEquals(listOf("Newer", "Groceries (copy)", "Groceries"), repo.observeAllNotes().first().map { it.note.title })
        assertEquals(copy, repo.observeAllNotes().first()[1].note.id)
    }

    @Test fun `an amount typed at the end of a line becomes the line's quantity`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "Tur dal 2kg")
        repo.commitLine(line)
        val b = db.blocks().block(line)!!
        assertEquals("Tur dal", b.text)
        assertEquals(com.noteworky.core.Qty(2000, com.noteworky.core.QtyUnit.G), b.qty)
        assertEquals("Tur dal", db.shop().item(b.itemId!!)!!.name)
        // Not in a task note: "Walk 2km" is not 2 kilos of walking.
        val task = repo.createNote(listOf(Tag.TASK), false, "Steps")
        val t = repo.addBlock(task, BlockKind.CHECK, "Buy 2kg rice")
        repo.commitLine(t)
        assertEquals("Buy 2kg rice", db.blocks().block(t)!!.text)
    }

    @Test fun `typing a new line letter by letter makes one item, not one per keystroke`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "")
        var typed = ""
        "Tur dal 2kg".forEach { ch -> typed += ch; repo.setBlockText(line, typed) }
        repo.commitLine(line)
        val names = db.shop().observeItems().first().map { it.name }
        assertEquals(listOf("Tur dal"), names)
        val b = db.blocks().block(line)!!
        assertEquals("Tur dal", b.text)
        assertEquals(com.noteworky.core.Qty(2000, com.noteworky.core.QtyUnit.G), b.qty)
    }

    @Test fun `start-up removes items nothing points to, and keeps bought ones`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        repo.itemFor("Tur dal 5"); repo.itemFor("Tur dal 50")
        val line = repo.addBlock(id, BlockKind.CHECK, "Tur dal")
        repo.toggleCheck(line)
        repo.itemFor("Rice") // linked by an open line below
        repo.addBlock(id, BlockKind.CHECK, "Rice")
        assertEquals(2, repo.pruneOrphanItems())
        assertEquals(listOf("Rice", "Tur dal"), db.shop().observeItems().first().map { it.name })
    }

    @Test fun `ticking a line that was never left still links its item`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "")
        repo.setBlockText(line, "Ghee 1L")
        repo.toggleCheck(line)
        val p = db.shop().observePurchases().first().single()
        assertEquals("Ghee", db.shop().item(p.itemId)!!.name)
    }

    @Test fun `ticking records the amount, the line total and the store it was ticked under`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val dmart = repo.storeFor("DMart")
        val line = repo.addBlock(id, BlockKind.CHECK, "Tur dal")
        repo.setQty(line, com.noteworky.core.Qty(500, com.noteworky.core.QtyUnit.G))
        repo.setLinePrice(line, 12000)
        repo.toggleCheck(line, atStoreId = dmart.id)
        val p = db.shop().observePurchases().first().single()
        assertEquals(12000L, p.pricePaise)
        assertEquals(500L, p.amount)
        assertEquals(com.noteworky.core.QtyUnit.G, p.unit)
        assertEquals(dmart.id, p.storeId)
    }

    @Test fun `the alert type is one per note, whichever tag's time you edit`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING, Tag.APPOINTMENT), false, "Movie")
        repo.saveSchedule(id, Tag.SHOPPING, millis(LocalDateTime.of(2027, 1, 6, 9, 0)), null, AlertLevel.NOTIFY, listOf(0))
        repo.saveSchedule(id, Tag.APPOINTMENT, millis(LocalDateTime.of(2027, 1, 7, 18, 0)), null, AlertLevel.PERSISTS, listOf(60))
        assertEquals(setOf(AlertLevel.PERSISTS), repo.noteFull(id)!!.schedules.map { it.alertLevel }.toSet())
    }

    @Test fun `place lives on the note with an optional pin`() = runTest {
        val id = repo.createNote(listOf(Tag.APPOINTMENT), false, "Dentist")
        repo.setPlace(id, "Smile Clinic", 18.5, 73.8)
        val n = repo.noteFull(id)!!.note
        assertEquals("Smile Clinic", n.place)
        assertEquals(18.5, n.placeLat!!, 0.0)
        repo.setPlace(id, "  ", null, null)
        assertNull(repo.noteFull(id)!!.note.place)
    }

    @Test fun `moving a note to another tab swaps the tag`() = runTest {
        val id = repo.createNote(listOf(Tag.TASK), false, "Call plumber")
        repo.moveToTag(id, from = Tag.TASK, to = Tag.APPOINTMENT)
        assertEquals(listOf(Tag.APPOINTMENT), repo.noteFull(id)!!.tags)
        repo.moveToTag(id, from = null, to = Tag.SHOPPING) // from All: just adds
        assertEquals(listOf(Tag.APPOINTMENT, Tag.SHOPPING), repo.noteFull(id)!!.tags)
    }

    @Test fun `file captions are separate from the file name`() = runTest {
        val id = repo.createNote(emptyList(), false, "Docs")
        val f = repo.addBlock(id, BlockKind.FILE, "IMG_2031.jpg", "attachments/x.jpg", "image/jpeg")
        repo.setCaption(f, "Aadhaar front")
        val b = db.blocks().block(f)!!
        assertEquals("IMG_2031.jpg", b.text)
        assertEquals("Aadhaar front", b.caption)
    }

    // ------------------------------------------------ price entry (2.0.2)

    @Test fun `changing the amount keeps the price per kilo`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "Tur dal 2kg"); repo.commitLine(line)
        repo.setLinePrice(line, 48000)
        repo.setQty(line, com.noteworky.core.Qty(3000, com.noteworky.core.QtyUnit.G))
        assertEquals(72000L, db.blocks().block(line)!!.pricePaise)
    }

    @Test fun `switching pieces to kilos drops a price that no longer means anything`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "Onions")
        repo.setLinePrice(line, 4000)
        repo.setQty(line, com.noteworky.core.Qty(1000, com.noteworky.core.QtyUnit.G))
        assertNull(db.blocks().block(line)!!.pricePaise)
    }

    @Test fun `a price on an open line is not a purchase until it is ticked`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "Tur dal 2kg"); repo.commitLine(line)
        repo.setLinePrice(line, 48000)
        assertTrue(db.shop().observePurchases().first().isEmpty())
        repo.toggleCheck(line)
        val p = db.shop().observePurchases().first().single()
        assertEquals(48000L, p.pricePaise)
        assertEquals(2000L, p.amount)
    }

    @Test fun `bulk prices save one price check per change, per kilo, linked to the store`() = runTest {
        val dal = repo.itemFor("Tur dal").id
        val oil = repo.itemFor("Sunflower oil").id
        val dmart = repo.storeFor("DMart").id
        val saved = repo.savePrices(listOf(
            com.noteworky.core.BulkPrices.Change(dal, dmart, com.noteworky.core.QtyUnit.G, 25000),
            com.noteworky.core.BulkPrices.Change(oil, dmart, com.noteworky.core.QtyUnit.ML, 19000),
        ))
        assertEquals(2, saved)
        val ps = db.shop().observePurchases().first()
        val d = ps.single { it.itemId == dal }
        assertEquals(25000L, d.pricePaise); assertEquals(1000L, d.amount); assertEquals(dmart, d.storeId)
        assertNull("a price check is not a trip to the shop", d.noteId)
        assertNotNull(db.shop().itemStore(oil, dmart))
    }

    @Test fun `a price check does not change the amount Buy again brings back`() = runTest {
        val id = repo.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        val line = repo.addBlock(id, BlockKind.CHECK, "Tur dal 500g"); repo.commitLine(line); repo.toggleCheck(line)
        val dal = db.blocks().block(line)!!.itemId!!
        clock += 60_000
        repo.addPrice(dal, repo.storeFor("DMart").id, 24000, com.noteworky.core.Qty(1000, com.noteworky.core.QtyUnit.G))
        val next = repo.createNote(listOf(Tag.SHOPPING), false, "Next week")
        repo.addItemsToNote(next, listOf(dal))
        assertEquals(500L, repo.noteFull(next)!!.checks.single().amount)
    }
}
