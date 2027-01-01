package com.noteworky.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.noteworky.app.app
import com.noteworky.core.ReminderContract
import com.noteworky.core.ReminderPlanner
import com.noteworky.core.Snooze
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/** Runs suspend work from a receiver without being killed halfway. */
private fun BroadcastReceiver.work(context: Context, block: suspend () -> Unit) {
    val pending = goAsync()
    context.app.appScope.launch {
        try { block() } finally { pending.finish() }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = ReminderScheduler.scheduleIdFrom(intent) ?: return
        work(context) {
            val app = context.app
            val s = app.repository.schedule(id) ?: return@work
            if (s.deletedAt != null || s.completedAt != null) return@work
            val note = app.repository.noteFull(s.noteId) ?: return@work
            if (note.finished) return@work
            Notifications.show(context, note, s, app.repository.lineEstimates(note))
            // A fired snooze is used up; then line up the next alert, if any.
            val next = if (s.snoozedUntil != null) s.copy(snoozedUntil = null).also { app.repository.restoreSchedule(it) } else s
            app.scheduler.sync(next)
        }
    }
}

/**
 * Done / Snooze / tick, from a notification or from the full-screen module.
 * The module reaches this class by name (ReminderContract.ACTION_RECEIVER_CLASS).
 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getStringExtra(ReminderContract.EXTRA_SCHEDULE_ID) ?: return
        val op = intent.getStringExtra(ReminderContract.EXTRA_OP) ?: return
        work(context) {
            val repo = context.app.repository
            when (op) {
                ReminderContract.OP_DONE -> {
                    Notifications.cancel(context, scheduleId)
                    repo.markDone(scheduleId)
                }
                ReminderContract.OP_SNOOZE -> {
                    Notifications.cancel(context, scheduleId)
                    val choice = intent.getStringExtra(ReminderContract.EXTRA_SNOOZE)
                        ?.let { runCatching { Snooze.valueOf(it) }.getOrNull() } ?: Snooze.TEN_MINUTES
                    val zone = ZoneId.systemDefault()
                    val now = LocalDateTime.now(zone)
                    val until = ReminderPlanner.snooze(now, choice) ?: now.plusMinutes(10)
                    repo.snooze(scheduleId, ReminderPlanner.toEpochMillis(until, zone))
                }
                Notifications.OP_DISMISSED -> Notifications.onDismissed(context, repo, scheduleId)
                ReminderContract.OP_TOGGLE_ITEM ->
                    intent.getStringExtra(ReminderContract.EXTRA_BLOCK_ID)?.let { repo.toggleCheck(it) }
            }
        }
    }
}

/** Alarms are wiped on reboot and can be wrong after a clock or zone change. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        work(context) {
            val app = context.app
            val all = app.repository.liveSchedules()
            app.scheduler.rescheduleAll(all)
            Notifications.restorePersistent(context, app.repository, all)
        }
    }
}
