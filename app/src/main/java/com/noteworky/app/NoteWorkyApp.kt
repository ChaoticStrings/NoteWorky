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
    val repository by lazy {
        Repository(database, onScheduleChanged = { s ->
            scheduler.sync(s)
            // Deleted, completed, or just done (a repeat moved on): take its notification down.
            if (s.deletedAt != null || s.completedAt != null || s.lastDoneAt == s.updatedAt) Notifications.cancel(this, s.id)
        })
    }
    val attachments by lazy { com.noteworky.app.data.AttachmentStore(this) }
    val settings by lazy { com.noteworky.app.settings.SettingsStore(this) }

    override fun onCreate() {
        super.onCreate()
        com.noteworky.app.ui.Fmt.use24h = { settings.settings.value.use24h }
        org.osmdroid.config.Configuration.getInstance().apply {
            // load() first: without it osmdroid keeps defaults that can leave the map an empty grey grid.
            load(this@NoteWorkyApp, getSharedPreferences("osmdroid", MODE_PRIVATE))
            // OpenStreetMap's tile policy: identify the app, and keep the cache in app storage
            // so no storage permission is needed.
            userAgentValue = packageName
            osmdroidBasePath = java.io.File(cacheDir, "osm")
            osmdroidTileCache = java.io.File(cacheDir, "osm/tiles")
        }
        Notifications.createChannels(this)
        // Cheap, and covers time zone changes and app updates in one place.
        appScope.launch {
            repository.pruneOrphanItems()
            val all = repository.liveSchedules()
            scheduler.rescheduleAll(all)
            Notifications.sweep(this@NoteWorkyApp, repository)
            Notifications.restorePersistent(this@NoteWorkyApp, repository, all)
        }
    }
}

val android.content.Context.app: NoteWorkyApp get() = applicationContext as NoteWorkyApp
