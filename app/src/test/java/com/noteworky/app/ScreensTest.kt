package com.noteworky.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noteworky.app.data.BlockKind
import com.noteworky.app.ui.buyagain.BuyAgainScreen
import com.noteworky.app.ui.home.HomeScreen
import com.noteworky.app.ui.item.ItemScreen
import com.noteworky.app.ui.note.NoteScreen
import com.noteworky.app.ui.stores.StoresScreen
import com.noteworky.app.ui.theme.NoteWorkyTheme
import com.noteworky.core.AlertLevel
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatRule
import com.noteworky.core.RepeatUnit
import com.noteworky.core.Tag
import kotlinx.coroutines.runBlocking
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Renders each screen with sample data. Two jobs: a smoke test that every
 * screen draws without crashing, and PNGs in app/build/screens for review.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<NoteWorkyApp>()
    private val zone = ZoneId.systemDefault()
    private fun at(days: Long, h: Int, m: Int = 0) = LocalDate.now(zone).plusDays(days).atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    private data class Seed(val medicines: String, val insurance: String, val movie: String, val telma: String)

    private fun seed(): Seed = runBlocking {
        val r = app.repository
        val medplus = r.storeFor("MedPlus")
        val apollo = r.storeFor("Apollo Pharmacy")

        // Last month's run, so Buy again and prices have history.
        val old = r.createNote(listOf(Tag.SHOPPING), false, "Medicines, last month")
        r.setShopStore(old, medplus.id)
        listOf("Telma 40" to 19800L, "Ecosprin 75" to 4800L, "Shelcal 500" to 11800L, "Dolo 650" to 3400L).forEach { (n, p) ->
            val b = r.addBlock(old, BlockKind.CHECK, n); r.setLinePrice(b, p); r.toggleCheck(b)
        }
        val telma = r.itemFor("Telma 40")
        r.addPrice(telma.id, apollo.id, 21200)

        val med = r.createNote(listOf(Tag.SHOPPING), false, "Monthly medicines")
        r.addBlock(med, BlockKind.TEXT, "Mum's BP tablets and my vitamins. Ask Apollo for the 15-strip pack.")
        listOf("Telma 40", "Ecosprin 75", "Shelcal 500", "Vitamin D3 sachets").forEach { r.addBlock(med, BlockKind.CHECK, it) }
        val done = r.addBlock(med, BlockKind.CHECK, "Glucometer strips"); r.setLinePrice(done, 78000); r.toggleCheck(done)
        r.saveSchedule(med, Tag.SHOPPING, at(0, 18), null, null, RepeatRule(1, RepeatUnit.MONTH, RepeatMode.FROM_DONE), AlertLevel.FULL_SCREEN, listOf(0))

        val ins = r.createNote(listOf(Tag.TASK), false, "Renew bike insurance")
        r.addBlock(ins, BlockKind.TEXT, "Compare at least two quotes before paying. Last year I paid ₹2,140.")
        r.addBlock(ins, BlockKind.CHECK, "Get two quotes")
        r.addBlock(ins, BlockKind.CHECK, "Pay online")
        r.saveSchedule(ins, Tag.TASK, at(9, 9), null, null, RepeatRule(1, RepeatUnit.YEAR, RepeatMode.FIXED), AlertLevel.NOTIFY, listOf(7 * 24 * 60, 0))

        val movie = r.createNote(listOf(Tag.SHOPPING, Tag.APPOINTMENT), false, "Movie night, IMAX")
        r.saveSchedule(movie, Tag.APPOINTMENT, at(2, 18, 30), at(2, 21, 20), "Phoenix Mall, Screen 3", null, AlertLevel.NOTIFY, listOf(24 * 60, 120))
        r.saveSchedule(movie, Tag.SHOPPING, at(1, 10), null, null, null, AlertLevel.NOTIFY, listOf(0))
        val t = r.addBlock(movie, BlockKind.CHECK, "Tickets"); r.setQuantity(t, 4); r.setLinePrice(t, 38000)
        r.addBlock(movie, BlockKind.CODE, "KX7Q2M")
        listOf("Ravi", "Sana", "Dev Shah").forEach { r.addBlock(movie, BlockKind.PERSON, it) }
        r.addBlock(movie, BlockKind.TEXT, "Dinner after at the food court. Parking is on level B2.")

        val seminar = r.createNote(listOf(Tag.APPOINTMENT), false, "AI seminar")
        r.saveSchedule(seminar, Tag.APPOINTMENT, at(3, 10), null, "College auditorium", null, AlertLevel.NOTIFY, listOf(3 * 24 * 60))

        r.createNote(emptyList(), false, "Ideas for the balcony garden").also { r.addBlock(it, BlockKind.TEXT, "Tulsi, mint, a small chilli plant.") }
        Seed(med, ins, movie, telma.id)
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun screens() {
        val s = seed()
        var screen by androidx.compose.runtime.mutableStateOf("home")
        compose.setContent {
            NoteWorkyTheme {
                when (screen) {
                    "home" -> HomeScreen(onOpenNote = {})
                    "medicines" -> NoteScreen(s.medicines, {}, {}, {})
                    "task" -> NoteScreen(s.insurance, {}, {}, {})
                    "movie" -> NoteScreen(s.movie, {}, {}, {})
                    "buyagain" -> BuyAgainScreen(s.medicines, onDone = {}, onBack = {})
                    "item" -> ItemScreen(s.telma, onBack = {})
                    "stores" -> StoresScreen({}, {})
                }
            }
        }
        compose.onNodeWithText("NoteWorky").assertIsDisplayed()
        shoot("1-home")
        screen = "medicines"; compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Estimated for what's left", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() }; shoot("2-shopping-note")
        screen = "task"; compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Renew bike insurance")).fetchSemanticsNodes().isNotEmpty() }; shoot("3-task-note")
        screen = "movie"; compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("KX7Q2M")).fetchSemanticsNodes().isNotEmpty() }; shoot("4-two-tag-note")
        screen = "buyagain"; compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Due now", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() || compose.onAllNodes(androidx.compose.ui.test.hasText("often", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() }; shoot("5-buy-again")
        screen = "item"; compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Ask for", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() }; shoot("6-item")
        screen = "stores"; compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("MedPlus")).fetchSemanticsNodes().isNotEmpty() }; shoot("7-stores")
    }
}
