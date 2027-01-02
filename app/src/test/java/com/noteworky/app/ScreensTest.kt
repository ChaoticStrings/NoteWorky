package com.noteworky.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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

    private data class Seed(val medicines: String, val insurance: String, val movie: String, val telma: String, val groceries: String)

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
        val dmart = r.storeFor("DMart")
        val reliance = r.storeFor("Reliance Fresh")
        val g = com.noteworky.core.QtyUnit.G
        r.addPrice(r.itemFor("Tur dal").id, dmart.id, 12000, com.noteworky.core.Qty(500, g))
        r.addPrice(r.itemFor("Tur dal").id, reliance.id, 26000, com.noteworky.core.Qty(1000, g))
        r.addPrice(r.itemFor("Basmati rice").id, dmart.id, 52000, com.noteworky.core.Qty(5000, g))
        r.addPrice(r.itemFor("Amul butter").id, reliance.id, 5800, com.noteworky.core.Qty(1, com.noteworky.core.QtyUnit.PCS))
        r.addPrice(telma.id, apollo.id, 21200)

        val med = r.createNote(listOf(Tag.SHOPPING), false, "Monthly medicines")
        r.addBlock(med, BlockKind.TEXT, "Mum's BP tablets and my vitamins. Ask Apollo for the 15-strip pack.")
        listOf("Telma 40", "Ecosprin 75", "Shelcal 500", "Vitamin D3 sachets").forEach { r.addBlock(med, BlockKind.CHECK, it) }
        val done = r.addBlock(med, BlockKind.CHECK, "Glucometer strips"); r.setLinePrice(done, 78000); r.toggleCheck(done)
        r.saveSchedule(med, Tag.SHOPPING, at(0, 18), RepeatRule(1, RepeatUnit.MONTH, RepeatMode.FROM_DONE), AlertLevel.FULL_SCREEN, listOf(0))

        val groc = r.createNote(listOf(Tag.SHOPPING), false, "Groceries")
        listOf("Tur dal 2kg", "Basmati rice 5kg", "Amul butter", "Light bulb").forEach { r.commitLine(r.addBlock(groc, BlockKind.CHECK, it)) }

        val ins = r.createNote(listOf(Tag.TASK), false, "Renew bike insurance")
        r.addBlock(ins, BlockKind.TEXT, "Compare at least two quotes before paying. Last year I paid ₹2,140.")
        r.addBlock(ins, BlockKind.CHECK, "Get two quotes")
        r.addBlock(ins, BlockKind.CHECK, "Pay online")
        r.saveSchedule(ins, Tag.TASK, at(9, 9), RepeatRule(1, RepeatUnit.YEAR, RepeatMode.FIXED), AlertLevel.NOTIFY, listOf(7 * 24 * 60, 0))

        val movie = r.createNote(listOf(Tag.SHOPPING, Tag.APPOINTMENT), false, "Movie night, IMAX")
        r.setPlace(movie, "Phoenix Marketcity, Screen 3", 18.5621, 73.9166)
        r.saveSchedule(movie, Tag.APPOINTMENT, at(2, 18, 30), null, AlertLevel.PERSISTS, listOf(24 * 60, 120))
        r.saveSchedule(movie, Tag.SHOPPING, at(1, 10), null, AlertLevel.PERSISTS, listOf(0))
        val t = r.addBlock(movie, BlockKind.CHECK, "Tickets"); r.setQty(t, com.noteworky.core.Qty(4, com.noteworky.core.QtyUnit.PCS)); r.setLinePrice(t, 152000)
        r.addBlock(movie, BlockKind.CODE, "KX7Q2M")
        listOf("Ravi", "Sana", "Dev Shah").forEach { r.addBlock(movie, BlockKind.PERSON, it) }
        r.addBlock(movie, BlockKind.TEXT, "Dinner after at the food court. Parking is on level B2.")

        val seminar = r.createNote(listOf(Tag.APPOINTMENT), false, "AI seminar")
        r.setPlace(seminar, "College auditorium", null, null)
        r.saveSchedule(seminar, Tag.APPOINTMENT, at(3, 10), null, AlertLevel.NOTIFY, listOf(3 * 24 * 60))

        r.createNote(emptyList(), false, "Ideas for the balcony garden").also { r.addBlock(it, BlockKind.TEXT, "Tulsi, mint, a small chilli plant.") }
        Seed(med, ins, movie, telma.id, groc)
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
        var dark by androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            NoteWorkyTheme(if (dark) com.noteworky.app.settings.ThemeMode.DARK else com.noteworky.app.settings.ThemeMode.LIGHT) {
                androidx.compose.material3.Surface(color = com.noteworky.app.ui.theme.NW.Ground) {
                    when (screen) {
                        "home" -> HomeScreen(onOpenNote = {})
                        "medicines" -> NoteScreen(s.medicines, {}, {}, {})
                        "groceries" -> NoteScreen(s.groceries, {}, {}, {})
                        "task" -> NoteScreen(s.insurance, {}, {}, {})
                        "movie" -> NoteScreen(s.movie, {}, {}, {})
                        "buyagain" -> BuyAgainScreen(s.medicines, onDone = {}, onBack = {})
                        "item" -> ItemScreen(s.telma, onBack = {})
                        "stores" -> StoresScreen({}, {})
                        "prices" -> com.noteworky.app.ui.prices.PricesScreen(null, onBack = {})
                        "settings" -> com.noteworky.app.ui.settings.SettingsScreen(onBack = {})
                    }
                }
            }
        }
        fun waitText(t: String) = compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText(t, substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("NoteWorky").assertIsDisplayed()
        waitText("balcony")
        shoot("01-home")
        // Expand a card's preview, then long-press to select (shows the swipe hint bar).
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Expand preview"))[1].performClick()
        compose.waitForIdle(); shoot("02-home-expanded")
        compose.onNodeWithText("Renew bike insurance").performTouchInput { longClick() }
        waitText("Swipe right"); compose.mainClock.advanceTimeBy(1_000); shoot("03-home-selected")
        compose.onNodeWithContentDescription("Clear selection").performClick()
        compose.onNodeWithText("Shopping").performClick(); compose.waitForIdle(); shoot("04-home-shopping-tab")
        screen = "groceries"; waitText("Tur dal"); shoot("05-groceries-by-store")
        compose.onNodeWithText("Tur dal").performClick(); compose.waitForIdle(); waitText("per kg"); shoot("06-line-panel")
        screen = "medicines"; waitText("Estimated for what's left"); shoot("07-shopping-note")
        screen = "task"; waitText("Renew bike insurance"); shoot("08-task-note")
        screen = "movie"; waitText("KX7Q2M"); shoot("09-two-tag-note")
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onAllNodes(androidx.compose.ui.test.hasText("Sat", substring = true).or(androidx.compose.ui.test.hasText("Sun", substring = true)).or(androidx.compose.ui.test.hasText("Mon", substring = true)).or(androidx.compose.ui.test.hasText("Tue", substring = true)).or(androidx.compose.ui.test.hasText("Wed", substring = true)).or(androidx.compose.ui.test.hasText("Thu", substring = true)).or(androidx.compose.ui.test.hasText("Fri", substring = true)).or(androidx.compose.ui.test.hasText("Today", substring = true, ignoreCase = true)).or(androidx.compose.ui.test.hasText("Tomorrow", substring = true, ignoreCase = true)))[0].performClick()
        waitText("Alert"); shoot("10-when-sheet")
        screen = "buyagain"; compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Due now", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() || compose.onAllNodes(androidx.compose.ui.test.hasText("often", substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty() }; shoot("11-buy-again")
        screen = "item"; waitText("costs"); shoot("12-item")
        screen = "stores"; waitText("MedPlus"); shoot("13-stores")
        screen = "prices"; waitText("Change every price"); shoot("13b-update-prices")
        screen = "settings"; waitText("24-hour"); shoot("14-settings")
        dark = true
        screen = "home"; waitText("NoteWorky"); shoot("15-home-dark")
        screen = "groceries"; waitText("Tur dal"); shoot("16-groceries-dark")
        screen = "movie"; waitText("KX7Q2M"); shoot("17-two-tag-note-dark")
    }
}
