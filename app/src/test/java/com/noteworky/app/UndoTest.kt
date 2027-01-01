package com.noteworky.app

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noteworky.app.ui.home.HomeScreen
import com.noteworky.app.ui.theme.NoteWorkyTheme
import com.noteworky.core.Tag
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Found on a real phone: tapping Undo after a swipe did nothing, so one slip deleted a note for good. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class UndoTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<NoteWorkyApp>()

    private fun show(title: String) {
        runBlocking { app.repository.createNote(listOf(Tag.TASK), false, title) }
        compose.setContent { NoteWorkyTheme { HomeScreen(onOpenNote = {}, onSettings = {}) } }
        waitFor(title)
    }
    private fun waitFor(t: String, present: Boolean = true) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().isNotEmpty() == present
    }

    @Test fun undoDelete() {
        show("Pay rent")
        compose.onNodeWithText("Pay rent").performTouchInput { swipeLeft() }
        waitFor("Deleted"); waitFor("Pay rent", present = false)
        compose.onNodeWithText("Undo").performClick()
        waitFor("Pay rent")
        // Found on a phone: the row came back with its saved "dismissed" swipe state and
        // deleted the note again a moment later.
        compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle()
        val n = runBlocking { app.database.notes().allNotes().single { it.title == "Pay rent" } }
        org.junit.Assert.assertNull(n.deletedAt)
    }

    @Test fun undoFinish() {
        show("Call plumber")
        compose.onNodeWithText("Call plumber").performTouchInput { swipeRight() }
        waitFor("Finished")
        fun finishedAt() = runBlocking { app.database.notes().allNotes().single { it.title == "Call plumber" }.finishedAt }
        compose.waitUntil(5_000) { finishedAt() != null }
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(5_000) { finishedAt() == null }
        compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle()
        org.junit.Assert.assertNull(finishedAt())
    }
}
