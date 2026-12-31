package com.noteworky.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.noteworky.app.data.ScheduleEntity
import com.noteworky.app.data.isActive
import com.noteworky.app.data.offsets
import com.noteworky.core.AlertLevel
import com.noteworky.core.ReminderPlanner
import java.time.ZoneId

/**
 * One pending alarm per schedule: the next moment it should ring. When it
 * rings, AlarmReceiver shows it and asks for the following one.
 *
 * Exact alarms need the "Alarms & reminders" permission, which Android 14+
 * leaves off for new installs. Without it we fall back to an inexact alarm
 * that Android may delay by some minutes, and Home shows a banner to fix it.
 * We do not use USE_EXACT_ALARM: Google Play only allows it for alarm-clock
 * and calendar apps.
 */
class ReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun canRingOnTime(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun nextFireMillis(s: ScheduleEntity, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (s.deletedAt != null || !s.isActive() || s.alertLevel == AlertLevel.QUIET) return null
        val next = ReminderPlanner.nextFire(
            whenAt = ReminderPlanner.fromEpochMillis(s.whenAt, zone),
            offsetsMinutes = s.offsets(),
            snoozedUntil = s.snoozedUntil?.let { ReminderPlanner.fromEpochMillis(it, zone) },
            now = ReminderPlanner.fromEpochMillis(nowMillis, zone),
        ) ?: return null
        return ReminderPlanner.toEpochMillis(next, zone)
    }

    fun sync(s: ScheduleEntity) {
        val pi = pendingIntent(s.id)
        alarms.cancel(pi)
        val at = nextFireMillis(s) ?: return
        if (canRingOnTime()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun rescheduleAll(all: List<ScheduleEntity>) = all.forEach(::sync)

    private fun pendingIntent(scheduleId: String): PendingIntent {
        // The data Uri makes each schedule's intent distinct, so they don't overwrite each other.
        val intent = Intent(context, AlarmReceiver::class.java).setData(Uri.parse("noteworky://schedule/$scheduleId"))
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        fun scheduleIdFrom(intent: Intent): String? = intent.data?.lastPathSegment
    }
}
