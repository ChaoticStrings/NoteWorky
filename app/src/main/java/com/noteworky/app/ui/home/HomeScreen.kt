package com.noteworky.app.ui.home

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.components.Pill
import com.noteworky.app.ui.components.TagChip
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Tag

@Composable
fun HomeScreen(onOpenNote: (String) -> Unit) {
    val context = LocalContext.current
    val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(context.app.repository) } })
    val state by vm.state.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    var exactOk by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        exactOk = context.app.scheduler.canRingOnTime()
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("NoteWorky", style = MaterialTheme.typography.headlineLarge, color = NW.Ink)
            }
            if (!exactOk && state.today.isNotEmpty()) item { ExactAlarmBanner() }
            if (state.today.isNotEmpty()) {
                item { Caption("Today", Modifier.padding(top = 8.dp)) }
                items(state.today, key = { "t" + it.noteId + it.caption }) { t -> TodayCard(t) { onOpenNote(t.noteId) } }
            }
            item {
                OutlinedTextField(
                    value = state.query, onValueChange = { vm.query.value = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text("Search notes") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true, shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = NW.Card, focusedContainerColor = NW.Card, unfocusedBorderColor = NW.Line),
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("All", state.filter == null, { vm.filter.value = null })
                    Tag.entries.forEach { t -> Pill("#" + t.label, state.filter == t, { vm.filter.value = if (state.filter == t) null else t }) }
                }
            }
            if (state.empty) item { EmptyHome() }
            else if (state.notes.isEmpty()) item { Text("Nothing matches.", Modifier.padding(16.dp), color = NW.InkSoft) }
            items(state.notes, key = { it.noteId }) { n -> NoteCard(n) { onOpenNote(n.noteId) } }
        }
        ExtendedFloatingActionButton(
            onClick = { picking = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = NW.Teal, contentColor = androidx.compose.ui.graphics.Color.White,
            icon = { Icon(Icons.Outlined.Add, null) },
            text = { Text("New note") },
        )
    }
    if (picking) NewNoteSheet(onDismiss = { picking = false }, onCreate = { tags, auto ->
        picking = false
        vm.create(tags, auto, onOpenNote)
    })
}

@Composable
private fun TodayCard(t: TodayRow, onClick: () -> Unit) {
    NWCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 40.dp).clip(RoundedCornerShape(2.dp)).background(if (t.overdue) NW.Amber else NW.Teal))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Caption(t.caption, color = if (t.overdue) NW.Amber else NW.TealInk)
                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.subtitle.isNotBlank()) Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
            }
            t.tag?.let { TagChip(it) }
        }
    }
}

@Composable
private fun NoteCard(n: NoteRow, onClick: () -> Unit) {
    NWCard(onClick = onClick) {
        if (n.tags.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { n.tags.forEach { TagChip(it) } }
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(n.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            n.progress?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = NW.InkSoft) }
        }
        if (n.subtitle.isNotBlank()) {
            Text(n.subtitle, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EmptyHome() {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No notes yet", style = MaterialTheme.typography.titleLarge)
        Text("Tap New note. Pick a tag if you like, or none for a plain note.", color = NW.InkSoft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun ExactAlarmBanner() {
    val context = LocalContext.current
    NWCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.NotificationsActive, null, tint = NW.Amber)
            Spacer(Modifier.width(10.dp))
            Text("Reminders may arrive a few minutes late. Allow alarms to ring on time.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
                }
            }) { Text("Allow") }
        }
    }
}

