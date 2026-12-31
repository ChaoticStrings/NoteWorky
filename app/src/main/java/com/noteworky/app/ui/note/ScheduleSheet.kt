package com.noteworky.app.ui.note

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.TagDefaults
import com.noteworky.app.data.isActive
import com.noteworky.app.data.offsets
import com.noteworky.app.data.rule
import com.noteworky.app.ui.Fmt
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.Pill
import com.noteworky.app.ui.components.TagChip
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.AlertLevel
import com.noteworky.core.RepeatCalculator
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatRule
import com.noteworky.core.RepeatUnit
import com.noteworky.core.Tag
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val OFFSET_PRESETS = listOf(0, 10, 60, 120, 24 * 60, 3 * 24 * 60, 7 * 24 * 60)
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM")

/**
 * One settings sheet for every note: When, Repeat, Alert, in the same order as
 * the note's slots. With several tags, each tag keeps its own time.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleSheet(
    note: NoteFull,
    initialTag: Tag?,
    fullScreenInstalled: Boolean,
    fullScreenAllowed: Boolean,
    onDismiss: () -> Unit,
    onSave: (Tag?, Long, Long?, String?, RepeatRule?, AlertLevel, List<Int>) -> Unit,
    onClear: (Tag?) -> Unit,
) {
    var tag by remember { mutableStateOf(initialTag?.takeIf { it in note.tags } ?: note.tags.firstOrNull()) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = NW.Ground) {
        // Re-key the form on the tag so switching tabs loads that tag's own values.
        androidx.compose.runtime.key(tag) {
            Form(note, tag, onTag = { tag = it }, fullScreenInstalled, fullScreenAllowed, onDismiss, onSave, onClear)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Form(
    note: NoteFull,
    tag: Tag?,
    onTag: (Tag) -> Unit,
    fullScreenInstalled: Boolean,
    fullScreenAllowed: Boolean,
    onDismiss: () -> Unit,
    onSave: (Tag?, Long, Long?, String?, RepeatRule?, AlertLevel, List<Int>) -> Unit,
    onClear: (Tag?) -> Unit,
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val existing = note.schedule(tag)
    val start0 = existing?.let { Fmt.local(it.whenAt) }
        ?: com.noteworky.core.ScheduleDefaults.start(
            tag,
            others = note.schedules.filter { it.isActive() && it.tag != tag }.map { Fmt.local(it.whenAt) },
            now = java.time.LocalDateTime.now(zone),
        )
    var date by remember { mutableStateOf(start0.toLocalDate()) }
    var time by remember { mutableStateOf(start0.toLocalTime()) }
    var endTime by remember { mutableStateOf(existing?.endAt?.let { Fmt.local(it).toLocalTime() }) }
    var place by remember { mutableStateOf(existing?.place ?: "") }
    val r0 = existing?.rule()
    var repeatUnit by remember { mutableStateOf(r0?.unit) } // null = once
    var every by remember { mutableIntStateOf(r0?.every ?: 1) }
    var mode by remember { mutableStateOf(r0?.mode ?: TagDefaults.repeatMode(tag)) }
    var level by remember { mutableStateOf(existing?.alertLevel ?: TagDefaults.alert(tag)) }
    val offsets = remember { mutableStateListOf<Int>().apply { addAll(existing?.offsets() ?: TagDefaults.offsets(tag)) } }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }

    Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(note.note.title.ifBlank { "Untitled note" }, style = MaterialTheme.typography.headlineSmall)
        if (note.tags.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                note.tags.forEach { t -> Pill("#" + t.label, t == tag, { onTag(t) }) }
            }
            Text("Each tag has its own time. The note shows the soonest.", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
        } else tag?.let { TagChip(it) }

        // ---- When
        Caption("When · " + (tag?.whenLabel?.lowercase() ?: "remind me"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickDate = true }, Modifier.weight(1f).height(52.dp)) { Text(dayFmt.format(date)) }
            OutlinedButton(onClick = { pickTime = true }, Modifier.weight(1f).height(52.dp)) { Text(time.toString()) }
        }
        if (tag == Tag.APPOINTMENT) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickEnd = true }, Modifier.weight(1f).height(52.dp)) { Text(endTime?.let { "Ends $it" } ?: "+ End time") }
                if (endTime != null) TextButton(onClick = { endTime = null }) { Text("Clear") }
            }
            OutlinedTextField(place, { place = it }, Modifier.fillMaxWidth(), label = { Text("Place (optional)") }, singleLine = true)
        }
        val startAt = LocalDateTime.of(date, time)
        if (startAt.isBefore(LocalDateTime.now(zone))) {
            Text("This time has already passed. It will show as overdue.", style = MaterialTheme.typography.bodySmall, color = NW.Amber)
        }

        // ---- Repeat
        Caption("Repeat", Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Once", repeatUnit == null, { repeatUnit = null })
            listOf(RepeatUnit.DAY to "Days", RepeatUnit.WEEK to "Weeks", RepeatUnit.MONTH to "Months", RepeatUnit.YEAR to "Years")
                .forEach { (u, l) -> Pill(l, repeatUnit == u, { repeatUnit = u }) }
        }
        repeatUnit?.let { unit ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Every", style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { if (every > 1) every-- }) { Text("−", style = MaterialTheme.typography.titleLarge) }
                Text("$every", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { if (every < RepeatRule.MAX_EVERY) every++ }) { Text("+", style = MaterialTheme.typography.titleLarge) }
                Text(unit.name.lowercase() + if (every > 1) "s" else "", style = MaterialTheme.typography.bodyLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("From when done", mode == RepeatMode.FROM_DONE, { mode = RepeatMode.FROM_DONE }, Modifier.weight(1f))
                Pill("Fixed dates", mode == RepeatMode.FIXED, { mode = RepeatMode.FIXED }, Modifier.weight(1f))
            }
            Text(example(startAt, RepeatRule(every, unit, mode)), style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
        }

        // ---- Alert
        Caption("Alert", Modifier.padding(top = 8.dp))
        val levels = buildList {
            add(Triple(AlertLevel.QUIET, "Quiet", "Only in Today"))
            add(Triple(AlertLevel.NOTIFY, "Notify", "Stays until Done or Snooze"))
            if (fullScreenInstalled) add(Triple(AlertLevel.FULL_SCREEN, "Full screen", "Rings until I act"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            levels.forEach { (l, name, desc) ->
                val on = level == l
                Surface(
                    modifier = Modifier.weight(1f).selectable(on, role = Role.RadioButton) { level = l },
                    shape = RoundedCornerShape(14.dp),
                    color = if (on) NW.TealSoft else NW.Card,
                    border = BorderStroke(if (on) 2.dp else 1.dp, if (on) NW.Teal else NW.Line),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
                    }
                }
            }
        }
        if (level == AlertLevel.FULL_SCREEN && !fullScreenAllowed) {
            Text("Android has full-screen alarms turned off for NoteWorky, so this will ring as a notification.", style = MaterialTheme.typography.bodySmall, color = NW.Amber)
            if (Build.VERSION.SDK_INT >= 34) TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName)))
            }) { Text("Allow full-screen alarms") }
        }
        if (level != AlertLevel.QUIET) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OFFSET_PRESETS.forEach { m ->
                    Pill(Fmt.offset(m), m in offsets, { if (m in offsets) offsets.remove(m) else offsets.add(m) })
                }
            }
            if (offsets.isEmpty()) Text("No times picked, so it rings on time.", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
        }

        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (existing != null) OutlinedButton(onClick = { onClear(tag) }, Modifier.weight(1f).height(52.dp)) { Text("Remove time") }
            else OutlinedButton(onClick = onDismiss, Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
            Button(
                onClick = {
                    val whenAt = startAt.atZone(zone).toInstant().toEpochMilli()
                    val endAt = endTime?.let { LocalDateTime.of(date, it).atZone(zone).toInstant().toEpochMilli() }
                    onSave(tag, whenAt, endAt, place, repeatUnit?.let { RepeatRule(every, it, mode) }, level, offsets.toList())
                },
                modifier = Modifier.weight(2f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NW.Teal),
            ) { Text("Save") }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (pickDate) {
        // Pitfall: the date picker works in UTC midnight. Converting with the
        // phone's zone would show the day before for anyone west of UTC.
        val st = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(st) }
    }
    if (pickTime) TimeDialog(time, onDismiss = { pickTime = false }) { time = it; pickTime = false }
    if (pickEnd) TimeDialog(endTime ?: time.plusHours(1), onDismiss = { pickEnd = false }) { endTime = it; pickEnd = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val st = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(st.hour, st.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { TimePicker(st) },
    )
}

/** A worked example using the real rule, so the words can never disagree with the maths. */
private fun example(due: LocalDateTime, rule: RepeatRule): String {
    val late = due.plusDays(2)
    val next = RepeatCalculator.nextDue(due, due, late, rule)
    return "Due ${dayFmt.format(due)}. Done two days late on ${dayFmt.format(late)}. Next due: ${dayFmt.format(next)}" +
        if (rule.mode == RepeatMode.FIXED) " (stays on its dates)." else "."
}
