package com.noteworky.app.ui.note

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.TagDefaults
import com.noteworky.app.data.isActive
import com.noteworky.app.data.offsets
import com.noteworky.app.data.rule
import com.noteworky.app.ui.Fmt
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.Pill
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.AlertLevel
import com.noteworky.core.RepeatCalculator
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatRule
import com.noteworky.core.RepeatUnit
import com.noteworky.core.ScheduleDefaults
import com.noteworky.core.Tag
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val OFFSET_PRESETS = listOf(0, 10, 60, 120, 24 * 60, 3 * 24 * 60, 7 * 24 * 60)
private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM")

/**
 * v2 When: one sheet, in the order you think it through. Date (calendar), time (clock),
 * then Alert, then Repeat folded away until wanted. v1's three separate slots, end time and
 * place are gone: place has its own Where screen, and an appointment has no "end" to set.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhenSheet(
    note: NoteFull,
    initialTag: Tag?,
    fullScreenInstalled: Boolean,
    fullScreenAllowed: Boolean,
    use24h: Boolean,
    onDismiss: () -> Unit,
    onSave: (Tag?, Long, RepeatRule?, AlertLevel, List<Int>) -> Unit,
    onClear: (Tag?) -> Unit,
) {
    var tag by remember { mutableStateOf(initialTag?.takeIf { it in note.tags } ?: note.tags.firstOrNull()) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = NW.Ground) {
        androidx.compose.runtime.key(tag) {
            WhenForm(note, tag, { tag = it }, fullScreenInstalled, fullScreenAllowed, use24h, onDismiss, onSave, onClear)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WhenForm(
    note: NoteFull,
    tag: Tag?,
    onTag: (Tag) -> Unit,
    fullScreenInstalled: Boolean,
    fullScreenAllowed: Boolean,
    use24h: Boolean,
    onDismiss: () -> Unit,
    onSave: (Tag?, Long, RepeatRule?, AlertLevel, List<Int>) -> Unit,
    onClear: (Tag?) -> Unit,
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val existing = note.schedule(tag)
    val start0 = existing?.let { Fmt.local(it.whenAt) } ?: ScheduleDefaults.start(
        tag, others = note.schedules.filter { it.isActive() && it.tag != tag }.map { Fmt.local(it.whenAt) }, now = LocalDateTime.now(zone),
    )
    var date by remember { mutableStateOf(start0.toLocalDate()) }
    var showClock by remember { mutableStateOf(false) }
    // The alert type belongs to the note: a new time starts from whatever the note already uses.
    val noteLevel = note.schedules.firstOrNull { it.deletedAt == null }?.alertLevel
    var level by remember { mutableStateOf(existing?.alertLevel ?: noteLevel ?: TagDefaults.alert(tag)) }
    val offsets = remember { mutableStateListOf<Int>().apply { addAll(existing?.offsets() ?: TagDefaults.offsets(tag)) } }
    val r0 = existing?.rule()
    var repeatUnit by remember { mutableStateOf(r0?.unit) } // null = never
    var every by remember { mutableIntStateOf(r0?.every ?: 1) }
    var mode by remember { mutableStateOf(r0?.mode ?: TagDefaults.repeatMode(tag)) }
    var repeatOpen by remember { mutableStateOf(r0 != null) }

    val dateState = rememberDatePickerState(
        // Pitfall: the date picker works in UTC midnight. Converting with the phone's zone
        // would show the day before for anyone west of UTC.
        initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    val timeState = rememberTimePickerState(start0.hour, start0.minute, is24Hour = use24h)
    var typing by remember { mutableStateOf(false) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(dateState) {
        var first = true
        snapshotFlow { dateState.selectedDateMillis }.collect { ms ->
            if (ms != null) date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
            // Picking a day moves straight on to the clock, like a calendar app does.
            if (!first) showClock = true
            first = false
        }
    }
    val time = LocalTime.of(timeState.hour, timeState.minute)
    val startAt = LocalDateTime.of(date, time)

    Column(
        Modifier.padding(horizontal = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tag?.whenLabel ?: "Remind me", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, color = NW.Ink)
        }
        if (note.tags.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                note.tags.forEach { t -> Pill("#" + t.label, t == tag, { onTag(t) }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickChip(Icons.Outlined.CalendarMonth, dayFmt.format(date), !showClock, Modifier.weight(1f)) { showClock = false }
            PickChip(Icons.Outlined.Schedule, Fmt.clock(time), showClock, Modifier.weight(1f)) { showClock = true }
        }
        if (!showClock) {
            DatePicker(
                dateState, title = null, headline = null, showModeToggle = false,
                colors = DatePickerDefaults.colors(containerColor = NW.Ground),
            )
        } else {
            // The dial snaps minutes to 5 (Material's design). The keyboard button gives exact minutes.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (typing) androidx.compose.material3.TimeInput(timeState)
                else TimePicker(timeState, colors = TimePickerDefaults.colors(clockDialColor = NW.Faint))
                androidx.compose.material3.TextButton(onClick = { typing = !typing }) {
                    Icon(if (typing) Icons.Outlined.Schedule else Icons.Outlined.Keyboard, null)
                    Text(if (typing) "  Use the dial" else "  Type exact minutes")
                }
            }
        }
        // Always takes its line, shown or not. Found on a phone: it popped in and out as the
        // hour changed, and the whole sheet jumped up and down.
        Text(
            "This time has passed. It will show as overdue.",
            Modifier.alpha(if (startAt.isBefore(LocalDateTime.now(zone))) 1f else 0f),
            style = MaterialTheme.typography.bodySmall, color = NW.Amber,
        )

        // ---- Alert first
        Caption("Alert", Modifier.padding(top = 4.dp))
        val levels = buildList {
            add(AlertLevel.QUIET to "None"); add(AlertLevel.NOTIFY to "Notify"); add(AlertLevel.PERSISTS to "Persists")
            if (fullScreenInstalled) add(AlertLevel.FULL_SCREEN to "Alarm")
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            levels.forEachIndexed { i, (l, name) ->
                SegmentedButton(
                    selected = level == l, onClick = { level = l },
                    shape = SegmentedButtonDefaults.itemShape(i, levels.size),
                    colors = SegmentedButtonDefaults.colors(activeContainerColor = NW.TealSoft, activeContentColor = NW.TealInk, inactiveContainerColor = NW.Card),
                    label = { Text(name, maxLines = 1) },
                )
            }
        }
        // One line, only where the name alone doesn't say it.
        when (level) {
            AlertLevel.PERSISTS -> Text(
                if (tag == Tag.APPOINTMENT) "Stays in your notifications until it's an hour past." else "Stays in your notifications until you tap Done.",
                style = MaterialTheme.typography.bodySmall, color = NW.InkSoft,
            )
            AlertLevel.FULL_SCREEN -> if (!fullScreenAllowed) {
                Text("Android has full-screen alarms off for NoteWorky, so this rings as a notification.", style = MaterialTheme.typography.bodySmall, color = NW.Amber)
                if (Build.VERSION.SDK_INT >= 34) TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName)))
                }) { Text("Allow full-screen alarms") }
            }
            else -> {}
        }
        if (level != AlertLevel.QUIET) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OFFSET_PRESETS.forEach { m -> Pill(Fmt.offset(m), m in offsets, { if (m in offsets) offsets.remove(m) else offsets.add(m) }) }
            }
        }

        // ---- Repeat after, folded until wanted
        Surface(onClick = { repeatOpen = !repeatOpen }, color = NW.Card, shape = MaterialTheme.shapes.medium) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Repeat, null, tint = if (repeatUnit != null) NW.Teal else NW.InkSoft)
                Spacer(Modifier.width(10.dp))
                Text("Repeat", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = NW.Ink)
                Text(repeatUnit?.let { Fmt.repeatRule(RepeatRule(every, it, mode)) } ?: "Never", style = MaterialTheme.typography.bodyMedium, color = NW.InkSoft)
                Icon(if (repeatOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = NW.InkSoft)
            }
        }
        AnimatedVisibility(repeatOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Never", repeatUnit == null, { repeatUnit = null })
                    listOf(RepeatUnit.DAY to "Days", RepeatUnit.WEEK to "Weeks", RepeatUnit.MONTH to "Months", RepeatUnit.YEAR to "Years")
                        .forEach { (u, l) -> Pill(l, repeatUnit == u, { repeatUnit = u }) }
                }
                repeatUnit?.let { unit ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Every", style = MaterialTheme.typography.bodyLarge, color = NW.Ink)
                        IconButton(onClick = { if (every > 1) every-- }) { Text("−", style = MaterialTheme.typography.titleLarge, color = NW.Ink) }
                        Text("$every", style = MaterialTheme.typography.titleLarge, color = NW.Ink)
                        IconButton(onClick = { if (every < RepeatRule.MAX_EVERY) every++ }) { Text("+", style = MaterialTheme.typography.titleLarge, color = NW.Ink) }
                        Text(unit.name.lowercase() + if (every > 1) "s" else "", style = MaterialTheme.typography.bodyLarge, color = NW.Ink)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("From when done", mode == RepeatMode.FROM_DONE, { mode = RepeatMode.FROM_DONE }, Modifier.weight(1f))
                        Pill("Fixed dates", mode == RepeatMode.FIXED, { mode = RepeatMode.FIXED }, Modifier.weight(1f))
                    }
                    Text(example(startAt, RepeatRule(every, unit, mode)), style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
                }
            }
        }

        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (existing != null) OutlinedButton(onClick = { onClear(tag) }, Modifier.weight(1f).height(52.dp)) { Text("Remove") }
            else OutlinedButton(onClick = onDismiss, Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
            Button(
                onClick = {
                    keyboard?.hide()
                    onSave(tag, startAt.atZone(zone).toInstant().toEpochMilli(), repeatUnit?.let { RepeatRule(every, it, mode) }, level, offsets.toList())
                },
                modifier = Modifier.weight(2f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NW.Teal, contentColor = NW.OnTeal),
            ) { Text("Save") }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PickChip(icon: ImageVector, text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.height(52.dp), shape = MaterialTheme.shapes.medium,
        color = if (on) NW.TealSoft else NW.Card,
        border = androidx.compose.foundation.BorderStroke(if (on) 2.dp else 1.dp, if (on) NW.Teal else NW.Line),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (on) NW.TealInk else NW.InkSoft)
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.titleSmall, color = if (on) NW.TealInk else NW.Ink)
        }
    }
}

/** The next date from the real rule, so the words can never disagree with the maths. */
private fun example(due: LocalDateTime, rule: RepeatRule): String {
    val next = RepeatCalculator.nextDue(due, due, due, rule)
    return "Next after this one: ${dayFmt.format(next)}" + if (rule.mode == RepeatMode.FROM_DONE) ", or counted from the day you tick it." else "."
}
