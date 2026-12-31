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

    fun show(context: Context, note: NoteFull, s: ScheduleEntity, lastPrices: Map<String, Long>) {
        if (!canPost(context)) return
        val nid = idFor(s.id)
        val title = note.note.title.ifBlank { "Reminder" }
        val open = note.checks.filter { !it.checked }
        val lines = open.map { b ->
            val p = (b.pricePaise ?: b.itemId?.let(lastPrices::get))?.let { "  " + Money.format(it) } ?: ""
            b.text + p
        }
        val body = note.blocks.firstOrNull { it.kind == BlockKind.TEXT && it.text.isNotBlank() }?.text
        val whenText = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
            .format(Instant.ofEpochMilli(s.whenAt).atZone(ZoneId.systemDefault()))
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
            // Story 11: stays until Done or Snooze. (Android 14+ still lets people swipe it.)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openNote(context, note.note.id))
            .addAction(0, "Done", op(context, s, ReminderContract.OP_DONE))
            .addAction(0, "Snooze 10 min", op(context, s, ReminderContract.OP_SNOOZE))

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
                    open.map { o -> (o.pricePaise ?: o.itemId?.let(lastPrices::get))?.let(Money::format) ?: "" }.toTypedArray(),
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

        val n = b.build()
        if (full) n.flags = n.flags or Notification.FLAG_INSISTENT
        try {
            NotificationManagerCompat.from(context).notify(nid, n)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post. Nothing else to do.
        }
    }

    fun cancel(context: Context, scheduleId: String) = NotificationManagerCompat.from(context).cancel(idFor(scheduleId))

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
