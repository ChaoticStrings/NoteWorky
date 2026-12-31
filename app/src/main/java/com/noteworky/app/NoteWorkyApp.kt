package com.noteworky.app

import android.app.Application
import com.noteworky.app.data.AppDatabase
import com.noteworky.app.data.Repository
import com.noteworky.app.reminders.Notifications
import com.noteworky.app.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hand-made dependency container. Small enough that a DI library would add more than it saves. */
class NoteWorkyApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database by lazy { AppDatabase.create(this) }
    val scheduler by lazy { ReminderScheduler(this) }
    val repository by lazy { Repository(database, onScheduleChanged = { scheduler.sync(it) }) }
    val attachments by lazy { com.noteworky.app.data.AttachmentStore(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        // Cheap, and covers time zone changes and app updates in one place.
        appScope.launch { scheduler.rescheduleAll(repository.allSchedules()) }
    }
}

val android.content.Context.app: NoteWorkyApp get() = applicationContext as NoteWorkyApp
