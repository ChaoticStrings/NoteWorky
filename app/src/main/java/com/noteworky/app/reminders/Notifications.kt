package com.noteworky.app.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.noteworky.app.R
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.ScheduleEntity
import com.noteworky.app.ui.MainActivity
import com.noteworky.core.AlertLevel
import com.noteworky.core.Money
import com.noteworky.core.ReminderContract
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Notifications {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_ALARMS = "alarms"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Notes that are due. They stay until you tap Done or Snooze."
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARMS, "Full-screen alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Notes set to Full screen. Rings like an alarm."
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                enableVibration(true)
            },
        )
    }

    fun idFor(scheduleId: String) = scheduleId.hashCode()

    fun canPost(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Appointments stop persisting an hour after they start; everything else waits for Done. */
    const val PERSIST_AFTER_START_MS = 60 * 60 * 1000L

    fun persistUntil(s: ScheduleEntity): Long? = if (s.tag == com.noteworky.core.Tag.APPOINTMENT) s.whenAt + PERSIST_AFTER_START_MS else null

    /**
     * After a reboot or app update Android has dropped every notification. Persistent ones
     * whose first alert has already passed are put back, silently.
     */
    suspend fun restorePersistent(context: Context, repo: com.noteworky.app.data.Repository, all: List<ScheduleEntity>) {
        val now = System.currentTimeMillis()
        all.filter { it.deletedAt == null && it.completedAt == null && it.alertLevel == AlertLevel.PERSISTS }.forEach { s ->
            val firstAlert = s.whenAt - (s.alertOffsets.split(',').mapNotNull { it.trim().toIntOrNull() }.maxOrNull() ?: 0) * 60_000L
            val until = persistUntil(s)
            if (firstAlert <= now && (until == null || until > now)) {
                val note = repo.noteFull(s.noteId) ?: return@forEach
                if (!note.finished) show(context, note, s, repo.lineEstimates(note), silent = true)
            }
        }
    }

    fun show(context: Context, note: NoteFull, s: ScheduleEntity, lastPrices: Map<String, Long>, silent: Boolean = false) {
        if (!canPost(context)) return
        val nid = idFor(s.id)
        val title = note.note.title.ifBlank { "Reminder" }
        val open = note.checks.filter { !it.checked }
        val lines = open.map { b ->
            val p = lastPrices[b.id]?.let { "  " + Money.format(it) } ?: ""
            b.text + p
        }
        val body = note.blocks.firstOrNull { it.kind == BlockKind.TEXT && it.text.isNotBlank() }?.text
        val whenText = DateTimeFormatter.ofPattern("EEE d MMM")
            .format(Instant.ofEpochMilli(s.whenAt).atZone(ZoneId.systemDefault())) + ", " + com.noteworky.app.ui.Fmt.time(s.whenAt)
        val summary = when {
            lines.isNotEmpty() -> "${lines.size} to go: " + open.take(3).joinToString(", ") { it.text }
            body != null -> body
            else -> whenText
        }

        val full = s.alertLevel == AlertLevel.FULL_SCREEN && FullScreenBridge.allowed(context)
        val b = NotificationCompat.Builder(context, if (full) CHANNEL_ALARMS else CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(
                if (lines.isNotEmpty()) NotificationCompat.InboxStyle().also { st -> lines.take(6).forEach(st::addLine) }
                else NotificationCompat.BigTextStyle().bigText(listOfNotNull(body, whenText).joinToString("\n")),
            )
            .setCategory(if (full) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // v2: Notify can be swiped away; Persists stays until Done (or the appointment is over).
            // Android 14+ lets people swipe even ongoing notifications on an unlocked phone.
            .setOngoing(s.alertLevel == AlertLevel.PERSISTS || full)
            .setAutoCancel(s.alertLevel == AlertLevel.NOTIFY)
            .setOnlyAlertOnce(silent)
            .setSilent(silent)
            .setContentIntent(openNote(context, note.note.id))
            .addAction(0, "Done", op(context, s, ReminderContract.OP_DONE))
            .addAction(0, "Snooze 10 min", op(context, s, ReminderContract.OP_SNOOZE))
            .addExtras(android.os.Bundle().apply { putString(EXTRA_SCHEDULE, s.id) })
        if (s.alertLevel == AlertLevel.PERSISTS) b.setDeleteIntent(op(context, s, OP_DISMISSED))

        if (full) {
            val fsIntent = FullScreenBridge.baseIntent(context).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
                putExtra(ReminderContract.EXTRA_NOTE_ID, note.note.id)
                putExtra(ReminderContract.EXTRA_SCHEDULE_ID, s.id)
                putExtra(ReminderContract.EXTRA_NOTIFICATION_ID, nid)
                putExtra(ReminderContract.EXTRA_TITLE, title)
                putExtra(ReminderContract.EXTRA_BODY, body)
                putExtra(ReminderContract.EXTRA_WHEN_TEXT, whenText)
                putExtra(ReminderContract.EXTRA_ITEM_IDS, open.map { it.id }.toTypedArray())
                putExtra(ReminderContract.EXTRA_ITEM_NAMES, open.map { it.text }.toTypedArray())
                putExtra(
                    ReminderContract.EXTRA_ITEM_PRICES,
                    open.map { o -> lastPrices[o.id]?.let(Money::format) ?: "" }.toTypedArray(),
                )
            }
            val pi = PendingIntent.getActivity(
                context, nid, fsIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.setFullScreenIntent(pi, true)
            // Keeps sounding until acted on, but gives up after 10 minutes so a
            // phone left in a drawer doesn't ring all day.
            b.setTimeoutAfter(10 * 60 * 1000L)
        }

        persistUntil(s)?.takeIf { s.alertLevel == AlertLevel.PERSISTS }?.let { until ->
            val left = until - System.currentTimeMillis()
            if (left <= 0) return
            b.setTimeoutAfter(left)
        }
        val n = b.build()
        if (full) n.flags = n.flags or Notification.FLAG_INSISTENT
        try {
            NotificationManagerCompat.from(context).notify(TAG, nid, n)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post. Nothing else to do.
        }
    }

    fun cancel(context: Context, scheduleId: String) = NotificationManagerCompat.from(context).run {
        cancel(TAG, idFor(scheduleId))
        cancel(idFor(scheduleId)) // v1 posted without a tag
    }

    /**
     * Takes down every NoteWorky notification whose reminder is no longer live: the note was
     * deleted or finished, or the time was done. Found on a phone: deleting a note could leave
     * its notification behind. Each one carries its schedule id as the tag, so this can check.
     */
    suspend fun sweep(context: Context, repo: com.noteworky.app.data.Repository) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.activeNotifications.filter { it.tag == TAG }.forEach { sbn ->
            val id = sbn.notification.extras.getString(EXTRA_SCHEDULE) ?: return@forEach nm.cancel(sbn.tag, sbn.id)
            val s = repo.schedule(id)
            val alive = s != null && s.deletedAt == null && s.completedAt == null &&
                repo.noteFull(s.noteId)?.finished == false
            if (!alive) nm.cancel(sbn.tag, sbn.id)
        }
    }

    /**
     * Android 14+ lets people swipe away even "ongoing" notifications on an unlocked phone, so
     * the ongoing flag alone no longer keeps Persists in place. When one is swiped away, this puts
     * it straight back (quietly), as long as the reminder is still live. Done and Snooze remove it.
     */
    suspend fun onDismissed(context: Context, repo: com.noteworky.app.data.Repository, scheduleId: String) {
        val s = repo.schedule(scheduleId) ?: return
        if (s.deletedAt != null || s.completedAt != null || s.alertLevel != AlertLevel.PERSISTS) return
        if (s.snoozedUntil != null && s.snoozedUntil > System.currentTimeMillis()) return
        val until = persistUntil(s)
        if (until != null && until <= System.currentTimeMillis()) return
        val note = repo.noteFull(s.noteId) ?: return
        if (note.finished) return
        show(context, note, s, repo.lineEstimates(note), silent = true)
    }

    private const val TAG = "nw"
    private const val EXTRA_SCHEDULE = "com.noteworky.schedule"
    const val OP_DISMISSED = "dismissed"

    private fun openNote(context: Context, noteId: String) = PendingIntent.getActivity(
        context, noteId.hashCode(),
        Intent(context, MainActivity::class.java).setData(Uri.parse("noteworky://note/$noteId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun op(context: Context, s: ScheduleEntity, op: String) = PendingIntent.getBroadcast(
        context, (s.id + op).hashCode(),
        Intent(context, ReminderActionReceiver::class.java)
            .setData(Uri.parse("noteworky://op/$op/${s.id}"))
            .putExtra(ReminderContract.EXTRA_OP, op)
            .putExtra(ReminderContract.EXTRA_SCHEDULE_ID, s.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
