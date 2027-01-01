package com.noteworky.app.ui.note

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.data.BlockEntity
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.ScheduleEntity
import com.noteworky.app.data.isActive
import com.noteworky.app.reminders.FullScreenBridge
import com.noteworky.app.reminders.Notifications
import com.noteworky.app.share.NoteExport
import com.noteworky.app.share.NoteImage
import com.noteworky.app.ui.Fmt
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.TagChip
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.AlertLevel
import com.noteworky.core.Checklist
import com.noteworky.core.Tag
import com.noteworky.core.WhenSummary
import kotlinx.coroutines.flow.collectLatest

/**
 * One layout for every note (Chaotic's rule: same icon, same place, different logic):
 * tags, title, When and Where rows, the #Shopping total if tagged, blocks, toolbar.
 * v2 removed the per-tag "Starts at" / "Due" cards: they repeated the When row and
 * opened the same editor. The When row carries Done instead.
 */
@Composable
fun NoteScreen(noteId: String, onBack: () -> Unit, onOpenItem: (String) -> Unit, onBuyAgain: (String) -> Unit, onOpenNote: (String) -> Unit = {}) {
    val context = LocalContext.current
    val vm: NoteViewModel = viewModel(
        key = noteId,
        factory = viewModelFactory { initializer { NoteViewModel(context.app.repository, context.app.attachments, noteId) } },
    )
    val ui by vm.ui.collectAsStateWithLifecycle()
    val focus by vm.focus.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val settings by context.app.settings.settings.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    var whenTag by remember { mutableStateOf<Tag?>(null) }
    var whenOpen by remember { mutableStateOf(false) }
    var whereOpen by remember { mutableStateOf(false) }
    var askPerson by remember { mutableStateOf(false) }
    var askCode by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        // An action button makes the Material default Indefinite, so the bar never left (field bug).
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
                tags = full.tags,
                onChecklist = { vm.add(BlockKind.CHECK) },
                onText = { vm.add(BlockKind.TEXT) },
                onAttach = { picker.launch(arrayOf("*/*")) },
                onPeople = { askPerson = true },
                onPast = { onBuyAgain(noteId) },
                onBooking = { askCode = true },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                TopRow(
                    onBack = onBack, autoOn = note.autoTag, onAuto = { vm.setAuto(!note.autoTag) },
                    onCopy = {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Note", NoteExport.plainText(full)))
                        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    },
                    onShare = { NoteImage.share(context, listOf(full)) },
                    onDuplicate = { vm.duplicate(onOpenNote) },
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
            item("slots") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WhenRow(full, onOpen = { t -> whenTag = t; whenOpen = true }, onDone = vm::done, onReopen = vm::reopen)
                    WhereRow(note.place, pinned = note.placeLat != null, onOpen = { whereOpen = true })
                }
            }
            if (shopping) item("shop-sum") { ShoppingSummary(ui.plan) }

            val (open, ticked) = Checklist.split(full.blocks.map { BlockRow(it) })
            val rest = open.map { it.b }
            // Text, codes and plain checklists in note order; shopping lines grouped by store below.
            items(rest.filter { it.kind == BlockKind.TEXT || it.kind == BlockKind.CODE || (it.kind == BlockKind.CHECK && !shopping) }, key = { it.id }) { b ->
                when (b.kind) {
                    BlockKind.TEXT -> TextBlock(b, focus == b.id, vm)
                    BlockKind.CODE -> CodeBlock(b, vm)
                    BlockKind.CHECK -> CheckRow(b, focus == b.id, vm)
                    else -> {}
                }
            }
            if (shopping) {
                val names = ui.storeNames
                val showHeaders = ui.plan.hasStores
                ui.plan.groups.forEach { g ->
                    if (showHeaders) item("g-" + g.storeId) { StoreHeader(g.storeId?.let(names::get), g.lines.size, g.subtotalPaise) }
                    items(g.lines, key = { it.block.id }) { l ->
                        ShoppingLine(l, l.block, active == l.block.id, focus == l.block.id, names, vm, onOpenItem, groupStore = g.storeId)
                    }
                }
            }
            val people = rest.filter { it.kind == BlockKind.PERSON }
            if (people.isNotEmpty()) item(key = "people") { PeopleRow(people, vm) }
            val files = rest.filter { it.kind == BlockKind.FILE }
            if (files.isNotEmpty()) item(key = "files") { FilesGrid(files, vm) }
            if (ticked.isNotEmpty()) {
                item(key = "ticked-h") {
                    HorizontalDivider(color = NW.Line)
                    Caption("Ticked · ${ticked.size}", Modifier.padding(top = 10.dp))
                }
                items(ticked.map { it.b }, key = { it.id }) { b ->
                    if (shopping) ShoppingLine(null, b, false, false, ui.storeNames, vm, onOpenItem, groupStore = null) else CheckRow(b, false, vm)
                }
            }
        }
    }

    if (whenOpen) {
        WhenSheet(
            note = full,
            initialTag = whenTag,
            fullScreenInstalled = FullScreenBridge.installed(context),
            fullScreenAllowed = FullScreenBridge.allowed(context),
            use24h = settings.use24h,
            onDismiss = { whenOpen = false },
            onSave = { tag, whenAt, rule, level, offsets ->
                vm.saveSchedule(tag, whenAt, rule, level, offsets)
                whenOpen = false
                if (level != AlertLevel.QUIET && !Notifications.canPost(context) && Build.VERSION.SDK_INT >= 33) {
                    notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onClear = { tag -> vm.clearSchedule(tag); whenOpen = false },
        )
    }
    if (whereOpen) WhereScreen(
        note.place, note.placeLat, note.placeLng,
        onDismiss = { whereOpen = false },
        onSave = { label, lat, lng -> vm.setPlace(label, lat, lng); whereOpen = false },
    )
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
private data class BlockRow(val b: BlockEntity) : Checklist.Orderable {
    override val position get() = b.position
    override val checked get() = b.kind == BlockKind.CHECK && b.checked
}

/**
 * The When row: the soonest time, how far off it is, alert and repeat on one line,
 * and Done right there. Tapping anywhere else opens the When sheet.
 */
@Composable
private fun WhenRow(full: NoteFull, onOpen: (Tag?) -> Unit, onDone: (Tag?) -> Unit, onReopen: (Tag?) -> Unit) {
    val active = full.schedules.filter { it.isActive() }
    val ws = WhenSummary.of(active.map { it.tag to Fmt.local(it.whenAt) })
    val s: ScheduleEntity? = ws?.let { full.schedule(it.tag) }
    val completed = if (s == null) full.schedules.filter { it.completedAt != null }.maxByOrNull { it.completedAt!! } else null
    val tag = ws?.tag ?: completed?.tag ?: full.tags.firstOrNull()
    SlotRow(
        icon = Icons.Outlined.Schedule,
        title = when {
            s != null -> Fmt.whenSlot(s.tag, s.whenAt) + if (s.tag != Tag.SHOPPING && s.tag != Tag.TASK) "" else ", " + Fmt.time(s.whenAt)
            completed != null -> "Done " + Fmt.dayInline(completed.completedAt!!)
            else -> null
        },
        empty = "Add a time",
        detail = s?.let { Fmt.whenDetail(it) + (ws.more.takeIf { m -> m > 0 }?.let { m -> " · +$m more" } ?: "") },
        overdue = s != null && s.whenAt < System.currentTimeMillis(),
        onClick = { onOpen(tag) },
        trailing = {
            when {
                s != null -> Button(
                    onClick = { onDone(s.tag) }, modifier = Modifier.heightIn(min = 40.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NW.Teal, contentColor = NW.OnTeal),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) { Text("Done") }
                completed != null -> OutlinedButton(onClick = { onReopen(completed.tag) }, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Reopen") }
            }
        },
    )
}

@Composable
private fun WhereRow(place: String?, pinned: Boolean, onOpen: () -> Unit) {
    SlotRow(
        icon = Icons.Outlined.Place, title = place, empty = "Add a place",
        detail = if (place != null && pinned) "On the map" else null, overdue = false, onClick = onOpen, trailing = {},
    )
}

@Composable
private fun SlotRow(
    icon: ImageVector, title: String?, empty: String, detail: String?, overdue: Boolean,
    onClick: () -> Unit, trailing: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        color = if (title == null) NW.Faint else NW.Card, border = BorderStroke(1.dp, NW.Line),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (title == null) NW.InkSoft else if (overdue) NW.Amber else NW.Teal)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title ?: empty, style = MaterialTheme.typography.titleSmall, color = if (title == null) NW.InkSoft else NW.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (overdue) NW.Amber else NW.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            trailing()
        }
    }
}

@Composable
private fun TopRow(
    onBack: () -> Unit, autoOn: Boolean, onAuto: () -> Unit,
    onCopy: () -> Unit, onShare: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = NW.Ink) }
        Spacer(Modifier.weight(1f))
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More", tint = NW.Ink) }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Copy text") }, onClick = { menu = false; onCopy() })
                DropdownMenuItem(text = { Text("Share as image") }, onClick = { menu = false; onShare() })
                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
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
        Surface(onClick = { open = true }, shape = RoundedCornerShape(8.dp), color = NW.Faint) {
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

/**
 * Same four tools on every note, plus one per tag where it means something: Past items only
 * on #Shopping (v1 offered past shopping on an appointment), Booking ID on #Appointment.
 */
@Composable
private fun Toolbar(
    tags: List<Tag>,
    onChecklist: () -> Unit, onText: () -> Unit, onAttach: () -> Unit, onPeople: () -> Unit,
    onPast: () -> Unit, onBooking: () -> Unit,
) {
    Surface(color = NW.Card, shadowElevation = 6.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceAround) {
            ToolButton(Icons.Outlined.CheckBox, "Checklist", onChecklist)
            ToolButton(Icons.AutoMirrored.Outlined.ShortText, "Text", onText)
            ToolButton(Icons.Outlined.AttachFile, "Attach", onAttach)
            ToolButton(Icons.Outlined.People, "People", onPeople)
            if (Tag.SHOPPING in tags) ToolButton(Icons.Outlined.History, "Past items", onPast)
            if (Tag.APPOINTMENT in tags) ToolButton(Icons.Outlined.ConfirmationNumber, "Booking ID", onBooking)
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = NW.Card, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = NW.Ink)
            Text(label, style = MaterialTheme.typography.labelSmall, color = NW.InkSoft, maxLines = 1)
        }
    }
}
