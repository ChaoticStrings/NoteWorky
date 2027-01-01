package com.noteworky.app.ui

import com.noteworky.app.data.ScheduleEntity
import com.noteworky.app.data.offsets
import com.noteworky.app.data.rule
import com.noteworky.core.AlertLevel
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatUnit
import com.noteworky.core.Tag
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Turns stored values into the short phrases the mock-ups use. */
object Fmt {
    private val zone get() = ZoneId.systemDefault()
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM")
    private val dayFull = DateTimeFormatter.ofPattern("EEE, d MMM")
    private val time24 = DateTimeFormatter.ofPattern("HH:mm")
    private val time12 = DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)

    /** Set once by the app from Settings; read everywhere a time is shown, notifications too. */
    @Volatile var use24h: () -> Boolean = { false }

    fun local(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
    fun toMillis(local: LocalDateTime): Long = local.atZone(zone).toInstant().toEpochMilli()

    fun day(millis: Long, today: LocalDate = LocalDate.now(zone)): String {
        val d = local(millis).toLocalDate()
        return when (ChronoUnit.DAYS.between(today, d)) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            else -> if (d.year == today.year) dayMonth.format(d) else DateTimeFormatter.ofPattern("d MMM yyyy").format(d)
        }
    }

    /** For the middle of a sentence: "today", "yesterday" or "on 2 Dec". */
    fun dayInline(millis: Long): String = day(millis).let { if (it in setOf("Today", "Tomorrow", "Yesterday")) it.lowercase() else "on $it" }

    fun dayLong(millis: Long): String = dayFull.format(local(millis))
    fun time(millis: Long): String = clock(local(millis).toLocalTime())

    /** "6:30 pm" by default, "18:30" with the 24-hour setting on. */
    fun clock(t: java.time.LocalTime): String = if (use24h()) time24.format(t) else time12.format(t).lowercase()

    /** "Due 9 Jan", "Buy by Today", "Starts Sat 2 Jan, 18:30". */
    fun whenSlot(tag: Tag?, millis: Long): String = when (tag) {
        // Mid-sentence "Today"/"Tomorrow" read as a shout; dates like "9 Jan" are unaffected.
        Tag.SHOPPING -> "Buy by ${midSentence(day(millis))}"
        Tag.TASK -> "Due ${midSentence(day(millis))}"
        Tag.APPOINTMENT -> "${day(millis)}, ${time(millis)}"
        null -> "${day(millis)}, ${time(millis)}"
    }

    private fun midSentence(d: String) = if (d == "Today" || d == "Tomorrow") d.lowercase() else d

    fun inDays(millis: Long, today: LocalDate = LocalDate.now(zone)): String {
        val n = ChronoUnit.DAYS.between(today, local(millis).toLocalDate())
        return when {
            n == 0L -> "today"
            n == 1L -> "tomorrow"
            n > 1 -> "in $n days"
            n == -1L -> "1 day late"
            else -> "${-n} days late"
        }
    }

    fun repeat(s: ScheduleEntity?): String? = s?.rule()?.let(::repeatRule)

    fun repeatRule(r: com.noteworky.core.RepeatRule): String {
        val unit = when (r.unit) { RepeatUnit.DAY -> "day"; RepeatUnit.WEEK -> "week"; RepeatUnit.MONTH -> "month"; RepeatUnit.YEAR -> "year" }
        val base = if (r.every == 1) when (r.unit) {
            RepeatUnit.DAY -> "Daily"; RepeatUnit.WEEK -> "Weekly"; RepeatUnit.MONTH -> "Monthly"; RepeatUnit.YEAR -> "Yearly"
        } else "Every ${r.every} ${unit}s"
        return base + if (r.mode == RepeatMode.FIXED) ", fixed" else ""
    }

    /** The When row's second line: "in 3 days · 1 day before · monthly". */
    fun whenDetail(s: ScheduleEntity): String = listOfNotNull(
        // "Tomorrow, 10:00 am · tomorrow" said it twice; only far-off days get "in 9 days".
        inDays(s.whenAt).takeIf { it != "today" && it != "tomorrow" },
        alert(s)?.takeIf { s.alertLevel != AlertLevel.QUIET }?.let { a -> if (s.alertLevel == AlertLevel.PERSISTS) "$a, persists" else a },
        repeat(s)?.lowercase(),
    ).joinToString(" · ")

    fun offset(min: Int): String = when {
        min == 0 -> "On time"
        min % (24 * 60) == 0 -> (min / (24 * 60)).let { if (it == 1) "1 day before" else "$it days before" }
        min % 60 == 0 -> (min / 60).let { "$it h before" }
        else -> "$min min before"
    }

    fun alert(s: ScheduleEntity?): String? {
        s ?: return null
        return when (s.alertLevel) {
            AlertLevel.QUIET -> "Quiet"
            AlertLevel.FULL_SCREEN -> "Alarm"
            AlertLevel.NOTIFY, AlertLevel.PERSISTS -> s.offsets().maxOrNull()?.let(::offset) ?: "On time"
        }
    }
}
