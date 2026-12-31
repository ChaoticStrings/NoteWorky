package com.noteworky.app.ui.note

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.ui.text.input.KeyboardCapitalization
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.isActive
import com.noteworky.app.reminders.FullScreenBridge
import com.noteworky.app.reminders.Notifications
import com.noteworky.app.ui.Fmt
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.Slot
import com.noteworky.app.ui.components.TagChip
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.AlertLevel
import com.noteworky.core.Checklist
import com.noteworky.core.Tag
import com.noteworky.core.WhenSummary

/**
 * One layout for every note (Chaotic's rule: same icon, same place, different logic):
 * 1 tags, 2 slot row (When / Repeat / Alert), 3 one primary card per tag,
 * 4 blocks in any mix, 5 toolbar (Checklist, Text, Attach, People, Past items).
 */
@Composable
fun NoteScreen(noteId: String, onBack: () -> Unit, onOpenItem: (String) -> Unit, onBuyAgain: (String) -> Unit) {
    val context = LocalContext.current
    val vm: NoteViewModel = viewModel(
        key = noteId,
        factory = viewModelFactory { initializer { NoteViewModel(context.app.repository, context.app.attachments, noteId) } },
    )
    val ui by vm.ui.collectAsStateWithLifecycle()
    val focus by vm.focus.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    var sheetTag by remember { mutableStateOf<Tag?>(null) }
    var sheetOpen by remember { mutableStateOf(false) }
    var askPerson by remember { mutableStateOf(false) }
    var askCode by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        // An action button makes the Material default Indefinite, so the bar never left (field bug).
        // Long is about 10 s. A newer undo replaces the older one instead of queueing behind it.
        vm.undos.collectLatest { u ->
            if (snack.showSnackbar(u.message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) u.undo()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.addFiles(uris)
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    if (ui.loaded && ui.note == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val full = ui.note ?: return
    val note = full.note
    val shopping = Tag.SHOPPING in full.tags

    Scaffold(
        containerColor = NW.Ground,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            Toolbar(
                onChecklist = { vm.add(BlockKind.CHECK) },
                onText = { vm.add(BlockKind.TEXT) },
                onAttach = { picker.launch(arrayOf("*/*")) },
                onPeople = { askPerson = true },
                onPast = { onBuyAgain(noteId) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                TopRow(
                    onBack = onBack,
                    autoOn = note.autoTag,
                    onAuto = { vm.setAuto(!note.autoTag) },
                    onDelete = { confirmDelete = true },
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    full.tags.forEach { t -> TagChip(t, onClick = { vm.removeTag(t) }) }
                    AddTag(full.tags, vm::addTag)
                }
            }
            item(key = "title-" + note.id) {
                TitleField(note.title, onChange = vm::setTitle, autoFocus = note.title.isEmpty() && full.blocks.isEmpty())
            }
            item {
                val active = full.schedules.filter { it.isActive() }
                val ws = WhenSummary.of(active.map { it.tag to Fmt.local(it.whenAt) })
                val primary = ws?.let { full.schedule(it.tag) }
                val open = { sheetTag = ws?.tag ?: full.tags.firstOrNull(); sheetOpen = true }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Slot(
                        Icons.Outlined.Schedule, "When",
                        primary?.let { Fmt.whenSlot(it.tag, it.whenAt) },
                        "+ Add time", open,
                        badge = ws?.more?.takeIf { it > 0 }?.let { "+$it" },
                    )
                    Slot(Icons.Outlined.Repeat, "Repeat", primary?.let { Fmt.repeat(it) ?: "Once" }, "Once", open)
                    Slot(Icons.Outlined.NotificationsNone, "Alert", Fmt.alert(primary), "None", open)
                }
            }
            // Primary cards, one per tag, in tag order.
            full.tags.forEach { t ->
                item(key = "card-$t") {
                    when (t) {
                        Tag.SHOPPING -> ShoppingCard(ui, vm)
                        Tag.TASK -> TaskCard(full.schedule(Tag.TASK), onSet = { sheetTag = Tag.TASK; sheetOpen = true }, onDone = { vm.done(Tag.TASK) }, onReopen = { vm.reopen(Tag.TASK) })
                        Tag.APPOINTMENT -> AppointmentCard(full.schedule(Tag.APPOINTMENT), onSet = { sheetTag = Tag.APPOINTMENT; sheetOpen = true }, onAddCode = { askCode = true })
                    }
                }
            }
            val (open, ticked) = Checklist.split(full.blocks.map { BlockRow(it) })
            val rest = open.map { it.b }
            items(rest.filter { it.kind != BlockKind.FILE && it.kind != BlockKind.PERSON }, key = { it.id }) { b ->
                when (b.kind) {
                    BlockKind.TEXT -> TextBlock(b, focus == b.id, vm)
                    BlockKind.CHECK -> CheckRow(b, shopping, ui.lastPrices, focus == b.id, vm, onOpenItem)
                    BlockKind.CODE -> CodeBlock(b, vm)
                    else -> {}
                }
            }
            val people = rest.filter { it.kind == BlockKind.PERSON }
            if (people.isNotEmpty()) item(key = "people") { PeopleRow(people, vm) }
            val files = rest.filter { it.kind == BlockKind.FILE }
            if (files.isNotEmpty()) item(key = "files") { FilesGrid(files, vm, onAdd = { picker.launch(arrayOf("*/*")) }) }
            if (ticked.isNotEmpty()) {
                item(key = "ticked-h") {
                    HorizontalDivider(color = NW.Line)
                    Caption("Ticked · ${ticked.size}", Modifier.padding(top = 10.dp))
                }
                items(ticked.map { it.b }, key = { it.id }) { b -> CheckRow(b, shopping, ui.lastPrices, false, vm, onOpenItem) }
            }
            if (full.blocks.isEmpty()) item {
                Text(
                    "Write below the title, or use the toolbar to add a checklist, text, files or people.",
                    style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }

    if (sheetOpen) {
        ScheduleSheet(
            note = full,
            initialTag = sheetTag,
            fullScreenInstalled = FullScreenBridge.installed(context),
            fullScreenAllowed = FullScreenBridge.allowed(context),
            onDismiss = { sheetOpen = false },
            onSave = { tag, whenAt, endAt, place, rule, level, offsets ->
                vm.saveSchedule(tag, whenAt, endAt, place, rule, level, offsets)
                sheetOpen = false
                if (level != AlertLevel.QUIET && !Notifications.canPost(context) && Build.VERSION.SDK_INT >= 33) {
                    notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onClear = { tag -> vm.clearSchedule(tag); sheetOpen = false },
        )
    }
    if (askPerson) TextPrompt("Add a person", "Name", onDismiss = { askPerson = false }) { vm.add(BlockKind.PERSON, it); askPerson = false }
    if (askCode) TextPrompt("Add a booking ID", "Booking ID or ticket number", capitalization = KeyboardCapitalization.None, onDismiss = { askCode = false }) { vm.add(BlockKind.CODE, it); askCode = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this note?") },
        text = { Text("Its reminders stop too.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteNote(onBack) }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
    )
}

/** Adapter so blocks can use the shared checklist ordering rule. */
private data class BlockRow(val b: com.noteworky.app.data.BlockEntity) : Checklist.Orderable {
    override val position get() = b.position
    override val checked get() = b.kind == BlockKind.CHECK && b.checked
}

@Composable
private fun TopRow(onBack: () -> Unit, autoOn: Boolean, onAuto: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        Spacer(Modifier.weight(1f))
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(if (autoOn) "Turn Auto tags off" else "Turn Auto tags on") }, onClick = { menu = false; onAuto() })
                DropdownMenuItem(text = { Text("Delete note") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

@Composable
private fun AddTag(have: List<Tag>, onAdd: (Tag) -> Unit) {
    val missing = Tag.entries - have.toSet()
    if (missing.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(onClick = { open = true }, shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), color = NW.Faint) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Add, null, Modifier.padding(end = 2.dp), tint = NW.InkSoft)
                Text("Tag", style = MaterialTheme.typography.labelMedium, color = NW.InkSoft)
            }
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            missing.forEach { t -> DropdownMenuItem(text = { Text("#" + t.label) }, onClick = { open = false; onAdd(t) }) }
        }
    }
}

@Composable
private fun Toolbar(onChecklist: () -> Unit, onText: () -> Unit, onAttach: () -> Unit, onPeople: () -> Unit, onPast: () -> Unit) {
    Surface(color = NW.Card, shadowElevation = 6.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceAround) {
            ToolButton(Icons.Outlined.CheckBox, "Checklist", onChecklist)
            ToolButton(Icons.AutoMirrored.Outlined.ShortText, "Text", onText)
            ToolButton(Icons.Outlined.AttachFile, "Attach", onAttach)
            ToolButton(Icons.Outlined.People, "People", onPeople)
            ToolButton(Icons.Outlined.History, "Past items", onPast)
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = NW.Card, shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = NW.Ink)
            Text(label, style = MaterialTheme.typography.labelSmall, color = NW.InkSoft)
        }
    }
}

