package com.noteworky.app

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noteworky.app.reminders.Notifications
import com.noteworky.core.AlertLevel
import com.noteworky.core.Tag
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Found on a phone (Android 16): Persists could be swiped away, and deleted notes left notifications behind. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NotificationsTest {
    private val app get() = ApplicationProvider.getApplicationContext<NoteWorkyApp>()
    private val nm get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private fun count() = shadowOf(nm).allNotifications.size

    private fun post(level: AlertLevel): Pair<String, String> = runBlocking {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val r = app.repository
        val id = r.createNote(listOf(Tag.TASK), false, "Pay rent")
        r.saveSchedule(id, Tag.TASK, System.currentTimeMillis() - 60_000, null, level, listOf(0))
        val note = r.noteFull(id)!!
        val s = note.schedules.single()
        Notifications.show(app, note, s, emptyMap())
        id to s.id
    }

    @Test fun `a swiped-away Persists comes straight back, a Notify does not`() = runBlocking {
        val (_, sid) = post(AlertLevel.PERSISTS)
        assertEquals(1, count())
        nm.cancelAll() // what a swipe does
        Notifications.onDismissed(app, app.repository, sid)
        assertEquals(1, count())

        nm.cancelAll()
        val (_, nid) = post(AlertLevel.NOTIFY)
        nm.cancelAll()
        Notifications.onDismissed(app, app.repository, nid)
        assertEquals(0, count())
    }

    @Test fun `a Persists for a deleted or finished note stays gone, and sweep clears leftovers`() = runBlocking {
        val (id, sid) = post(AlertLevel.PERSISTS)
        app.repository.deleteNote(id)
        assertEquals(0, count())
        Notifications.onDismissed(app, app.repository, sid)
        assertEquals(0, count())

        val (id2, _) = post(AlertLevel.PERSISTS)
        // Simulate a leftover: the note goes away without its notification being cancelled.
        app.database.notes().upsert(app.database.notes().note(id2)!!.copy(deletedAt = 1))
        assertEquals(1, count())
        Notifications.sweep(app, app.repository)
        assertEquals(0, count())
    }
}
