package com.noteworky.app.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.share.NoteExport
import com.noteworky.app.share.NoteImage
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.components.TagChip
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Tag
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Tabs: All, then one per tag. Plural labels read better as a tab than "#Task". */
private val TABS: List<Tag?> = listOf(null) + Tag.entries
private fun tabLabel(t: Tag?) = when (t) { null -> "All"; Tag.SHOPPING -> "Shopping"; Tag.TASK -> "Tasks"; Tag.APPOINTMENT -> "Appointments" }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenNote: (String) -> Unit, onSettings: () -> Unit = {}) {
    val context = LocalContext.current
    val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(context.app.repository) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    var picking by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var showFinished by rememberSaveable { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var exactOk by remember { mutableStateOf(true) }
    val selecting = selected.isNotEmpty()
    val list = rememberLazyListState()

    LifecycleResumeEffect(Unit) {
        exactOk = context.app.scheduler.canRingOnTime()
        onPauseOrDispose { }
    }
    LaunchedEffect(vm) {
        vm.undos.collectLatest { u ->
            if (snack.showSnackbar(u.message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) u.undo()
        }
    }
    BackHandler(enabled = selecting) { vm.clearSelection() }
    BackHandler(enabled = searching && !selecting) { searching = false; vm.query.value = "" }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            when {
                selecting -> SelectionBar(
                    count = selected.size,
                    tab = state.tab,
                    anyFinished = state.finished.any { it.noteId in selected },
                    onClose = vm::clearSelection,
                    onCopy = {
                        val text = NoteExport.plainText(vm.notesFor(selected))
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Note", text))
                        // Android 13+ shows its own "Copied" bubble; older phones need ours.
                        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        vm.clearSelection()
                    },
                    onShare = { NoteImage.share(context, vm.notesFor(selected)); vm.clearSelection() },
                    onFinish = { vm.finish(selected) },
                    onReopen = { vm.reopen(selected) },
                    onDelete = { vm.discard(selected) },
                    onDuplicate = { vm.duplicate(selected) },
                    onMoveTo = { vm.moveToTab(selected, it) },
                    onSelectAll = vm::selectAll,
                )
                searching -> SearchBar(state.query, onChange = { vm.query.value = it }, onClose = { searching = false; vm.query.value = "" })
                else -> TitleBar(onSearch = { searching = true }, onSettings = onSettings)
            }
            PrimaryScrollableTabRow(
                selectedTabIndex = TABS.indexOf(state.tab).coerceAtLeast(0),
                containerColor = NW.Ground, contentColor = NW.TealInk, edgePadding = 12.dp, divider = { HorizontalDivider(color = NW.Line) },
            ) {
                TABS.forEach { t ->
                    Tab(
                        selected = state.tab == t,
                        onClick = { vm.tab.value = t; vm.clearSelection() },
                        text = { Text(tabLabel(t), style = MaterialTheme.typography.labelLarge) },
                        selectedContentColor = NW.TealInk, unselectedContentColor = NW.InkSoft,
                    )
                }
            }
            AnimatedVisibility(selecting) {
                Text(
                    "Swipe right to finish, left to delete. Drag ⠿ to move.",
                    Modifier.fillMaxWidth().background(NW.TealSoft).padding(horizontal = 20.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = NW.TealInk,
                )
            }
            NotesList(
                state = state, list = list, selected = selected, expanded = expanded, showFinished = showFinished, exactOk = exactOk,
                onToggleExpand = { id -> expanded = if (id in expanded) expanded - id else expanded + id },
                onToggleFinished = { showFinished = !showFinished },
                onOpen = { id -> if (selecting) vm.toggleSelect(id) else onOpenNote(id) },
                onLongPress = vm::toggleSelect,
                onFinish = { vm.finish(listOf(it)) },
                onReopen = { vm.reopen(listOf(it)) },
                onDelete = { vm.discard(listOf(it)) },
                onDrop = vm::moveAfter,
            )
        }
        Column(Modifier.align(Alignment.BottomEnd), horizontalAlignment = Alignment.End) {
            SnackbarHost(snack)
            if (!selecting) ExtendedFloatingActionButton(
                onClick = { picking = true },
                modifier = Modifier.padding(20.dp),
                containerColor = NW.Teal, contentColor = NW.OnTeal,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("New note") },
            )
        }
    }
    if (picking) NewNoteSheet(initial = state.tab, onDismiss = { picking = false }, onCreate = { tags, auto ->
        picking = false
        vm.create(tags, auto, onOpenNote)
    })
}

@Composable
private fun TitleBar(onSearch: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("NoteWorky", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge, color = NW.Ink)
        IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, "Search notes", tint = NW.Ink) }
        IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Settings", tint = NW.Ink) }
    }
}

@Composable
private fun SearchBar(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Close search", tint = NW.Ink) }
        BasicTextField(
            value = query, onValueChange = onChange, singleLine = true,
            modifier = Modifier.weight(1f).focusRequester(fr).padding(vertical = 10.dp),
            textStyle = MaterialTheme.typography.titleLarge.copy(color = NW.Ink),
            cursorBrush = SolidColor(NW.Teal),
            decorationBox = { inner -> Box { if (query.isEmpty()) Text("Search notes", style = MaterialTheme.typography.titleLarge, color = NW.InkSoft); inner() } },
        )
        if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, "Clear", tint = NW.InkSoft) }
    }
}

@Composable
private fun SelectionBar(
    count: Int, tab: Tag?, anyFinished: Boolean,
    onClose: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit, onFinish: () -> Unit, onReopen: () -> Unit,
    onDelete: () -> Unit, onDuplicate: () -> Unit, onMoveTo: (Tag) -> Unit, onSelectAll: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Clear selection", tint = NW.Ink) }
        Text("$count", Modifier.weight(1f).semantics { contentDescription = "$count selected" }, style = MaterialTheme.typography.titleLarge, color = NW.Ink, maxLines = 1)
        BarIcon(Icons.Outlined.ContentCopy, "Copy text", onCopy)
        BarIcon(Icons.Outlined.Share, "Share as image", onShare)
        if (anyFinished) BarIcon(Icons.Outlined.Replay, "Reopen", onReopen) else BarIcon(Icons.Outlined.CheckCircle, "Finish", onFinish)
        BarIcon(Icons.Outlined.Delete, "Delete", onDelete)
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More", tint = NW.Ink) }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                Tag.entries.filter { it != tab }.forEach { t ->
                    DropdownMenuItem(text = { Text((if (tab == null) "Add to " else "Move to ") + tabLabel(t)) }, onClick = { menu = false; onMoveTo(t) })
                }
                DropdownMenuItem(text = { Text("Select all") }, onClick = { menu = false; onSelectAll() })
            }
        }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, onClick: () -> Unit) =
    IconButton(onClick = onClick) { Icon(icon, label, tint = NW.Ink) }

@Composable
private fun NotesList(
    state: HomeState,
    list: LazyListState,
    selected: Set<String>,
    expanded: Set<String>,
    showFinished: Boolean,
    exactOk: Boolean,
    onToggleExpand: (String) -> Unit,
    onToggleFinished: () -> Unit,
    onOpen: (String) -> Unit,
    onLongPress: (String) -> Unit,
    onFinish: (String) -> Unit,
    onReopen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDrop: (String, String?) -> Unit,
) {
    val selecting = selected.isNotEmpty()
    // Local order while dragging, so the list moves under the finger before the database catches up.
    val order = remember(state.notes) { state.notes.toMutableStateList() }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val haptics = LocalHapticFeedback.current

    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!exactOk && state.today.isNotEmpty()) item("banner") { ExactAlarmBanner() }
        if (state.today.isNotEmpty()) {
            item("today-h") { Caption("Today") }
            items(state.today, key = { "t" + it.noteId + it.caption }) { t -> TodayCard(t) { onOpen(t.noteId) } }
            if (order.isNotEmpty()) item("notes-h") { Caption("Notes", Modifier.padding(top = 6.dp)) }
        }
        if (state.loaded && state.empty && state.finished.isEmpty()) item("empty") { EmptyHome() }
        else if (state.loaded && order.isEmpty() && state.query.isNotBlank()) item("none") { Text("Nothing matches.", Modifier.padding(16.dp), color = NW.InkSoft) }
        else if (state.loaded && order.isEmpty() && state.tab != null && state.finished.isEmpty()) item("tab-empty") {
            Text("Nothing here yet. New note starts with this tag.", Modifier.padding(16.dp), color = NW.InkSoft)
        }
        items(order, key = { it.noteId }) { n ->
            val dragging = dragId == n.noteId
            Box(
                Modifier
                    .then(if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = dragOffset; shadowElevation = 16f } else Modifier.animateItem()),
            ) {
                SwipeCard(
                    n, selected = n.noteId in selected, selecting = selecting, expanded = n.noteId in expanded,
                    firstSelected = selected.firstOrNull() == n.noteId,
                    onToggleExpand = { onToggleExpand(n.noteId) },
                    onClick = { onOpen(n.noteId) },
                    onLongPress = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress(n.noteId) },
                    onStart = { onFinish(n.noteId) },
                    onEnd = { onDelete(n.noteId) },
                    dragHandle = if (selecting) Modifier.pointerInput(n.noteId) {
                        detectDragGestures(
                            onDragStart = { dragId = n.noteId; dragOffset = 0f; haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                                val items = list.layoutInfo.visibleItemsInfo
                                val me = items.firstOrNull { it.key == n.noteId } ?: return@detectDragGestures
                                val centre = me.offset + dragOffset + me.size / 2f
                                val target = items.firstOrNull { info ->
                                    info.key != n.noteId && order.any { it.noteId == info.key } && centre > info.offset && centre < info.offset + info.size
                                } ?: return@detectDragGestures
                                val from = order.indexOfFirst { it.noteId == n.noteId }
                                val to = order.indexOfFirst { it.noteId == target.key }
                                order.add(to, order.removeAt(from))
                                dragOffset += me.offset - target.offset
                            },
                            onDragEnd = {
                                val i = order.indexOfFirst { it.noteId == n.noteId }
                                onDrop(n.noteId, order.getOrNull(i - 1)?.noteId)
                                dragId = null; dragOffset = 0f
                            },
                            onDragCancel = { dragId = null; dragOffset = 0f },
                        )
                    } else null,
                )
            }
        }
        if (state.finished.isNotEmpty()) {
            item("fin-h") {
                TextButton(onClick = onToggleFinished) {
                    Icon(if (showFinished) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = NW.InkSoft)
                    Text(" Finished · ${state.finished.size}", color = NW.InkSoft, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (showFinished) items(state.finished, key = { "f" + it.noteId }) { n ->
                SwipeCard(
                    n, selected = n.noteId in selected, selecting = selecting, expanded = n.noteId in expanded, firstSelected = false,
                    onToggleExpand = { onToggleExpand(n.noteId) },
                    onClick = { onOpen(n.noteId) },
                    onLongPress = { onLongPress(n.noteId) },
                    onStart = { onReopen(n.noteId) },
                    onEnd = { onDelete(n.noteId) },
                    dragHandle = null,
                )
            }
        }
    }
}

/** Right: finish (or "done" for a repeat, or reopen a finished note). Left: delete. Both undoable. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeCard(
    n: NoteRow, selected: Boolean, selecting: Boolean, expanded: Boolean, firstSelected: Boolean,
    onToggleExpand: () -> Unit, onClick: () -> Unit, onLongPress: () -> Unit,
    onStart: () -> Unit, onEnd: () -> Unit, dragHandle: Modifier?,
) {
    val scope = rememberCoroutineScope()
    // Plain remember, not rememberSwipeToDismissBoxState (which is saveable). Found on a phone:
    // the list kept the row's saved "dismissed" state by note id, so when Undo brought the note
    // back the row restored as dismissed, fired onDismiss again and deleted it a second time.
    // Pitfall: reset() after the callback can't fix that, as its scope dies with the row.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val swipe = remember(n.noteId) { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    // The hint: when a note is first selected it slides a little each way, showing what a swipe does.
    val nudge = remember { Animatable(0f) }
    val px = with(LocalDensity.current) { 36.dp.toPx() }
    LaunchedEffect(firstSelected) {
        if (firstSelected) {
            nudge.animateTo(px, tween(220)); nudge.animateTo(-px, tween(320)); nudge.animateTo(0f, tween(220))
        }
    }
    SwipeToDismissBox(
        state = swipe,
        onDismiss = { v ->
            if (v == SwipeToDismissBoxValue.StartToEnd) onStart() else if (v == SwipeToDismissBoxValue.EndToStart) onEnd()
            // A repeating note stays on the list, so the card must slide back.
            scope.launch { swipe.reset() }
        },
        backgroundContent = {
            val dir = swipe.dismissDirection.takeIf { it != SwipeToDismissBoxValue.Settled }
                ?: if (nudge.value > 0) SwipeToDismissBoxValue.StartToEnd else if (nudge.value < 0) SwipeToDismissBoxValue.EndToStart else null
            val start = dir == SwipeToDismissBoxValue.StartToEnd
            if (dir != null) Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(if (start) NW.TealSoft else NW.RoseSoft).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (start) Arrangement.Start else Arrangement.End,
            ) {
                val label = when { !start -> "Delete"; n.finished -> "Reopen"; n.repeats -> "Done"; else -> "Finish" }
                if (start) Icon(if (n.finished) Icons.Outlined.Replay else Icons.Outlined.CheckCircle, null, tint = NW.TealInk)
                Text(" $label ", style = MaterialTheme.typography.labelLarge, color = if (start) NW.TealInk else NW.Rose)
                if (!start) Icon(Icons.Outlined.Delete, null, tint = NW.Rose)
            }
        },
    ) {
        NoteCard(n, selected, selecting, expanded, onToggleExpand, onClick, onLongPress, dragHandle, Modifier.graphicsLayer { translationX = nudge.value })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    n: NoteRow, selected: Boolean, selecting: Boolean, expanded: Boolean,
    onToggleExpand: () -> Unit, onClick: () -> Unit, onLongPress: () -> Unit, dragHandle: Modifier?, modifier: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongPress, onLongClickLabel = "Select")
            .semantics { stateDescription = if (selected) "Selected" else "" },
        shape = RoundedCornerShape(18.dp),
        color = if (selected) NW.TealSoft else NW.Card,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) NW.Teal else NW.Line),
    ) {
        Row(Modifier.padding(start = if (dragHandle != null) 4.dp else 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
            if (dragHandle != null) {
                Box(dragHandle.size(40.dp, 48.dp).semantics { contentDescription = "Drag to move" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.DragIndicator, null, tint = NW.InkSoft)
                }
            }
            Column(Modifier.weight(1f).alpha(if (n.finished) 0.6f else 1f)) {
                if (n.tags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { n.tags.forEach { TagChip(it) } }
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        n.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = NW.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (n.finished) TextDecoration.LineThrough else null,
                    )
                    n.progress?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = NW.InkSoft) }
                }
                if (n.subtitle.isNotBlank() && !expanded) {
                    Text(n.subtitle, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                AnimatedVisibility(expanded) { Preview(n) }
            }
            if (n.preview.isNotEmpty()) {
                IconButton(onClick = onToggleExpand, modifier = Modifier.size(40.dp)) {
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (expanded) "Collapse preview" else "Expand preview", tint = NW.InkSoft)
                }
            }
        }
    }
}

/** View only: no taps inside change anything, so a glance can never tick the wrong item. */
@Composable
private fun Preview(n: NoteRow) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (n.subtitle.isNotBlank()) Text(n.subtitle, style = MaterialTheme.typography.bodySmall, color = NW.TealInk)
        n.preview.take(HomeViewModel.MAX_PREVIEW).forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (p.ticked != null) {
                    Box(
                        Modifier.size(14.dp).clip(RoundedCornerShape(7.dp))
                            .background(if (p.ticked) NW.Teal else NW.Card)
                            .then(if (!p.ticked) Modifier.background(NW.Line, RoundedCornerShape(7.dp)).padding(2.dp).background(NW.Card, RoundedCornerShape(5.dp)) else Modifier),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    p.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (p.ticked == true) NW.InkSoft else NW.Ink,
                    textDecoration = if (p.ticked == true) TextDecoration.LineThrough else null,
                )
                p.trailing?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = NW.InkSoft) }
            }
        }
        if (n.preview.size > HomeViewModel.MAX_PREVIEW) Text("…", color = NW.InkSoft)
    }
}

@Composable
private fun TodayCard(t: TodayRow, onClick: () -> Unit) {
    NWCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 40.dp).clip(RoundedCornerShape(2.dp)).background(if (t.overdue) NW.Amber else NW.Teal))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Caption(t.caption, color = if (t.overdue) NW.Amber else NW.TealInk)
                Text(t.title, style = MaterialTheme.typography.titleMedium, color = NW.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.subtitle.isNotBlank()) Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
            }
            t.tag?.let { TagChip(it) }
        }
    }
}

@Composable
private fun EmptyHome() {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No notes yet", style = MaterialTheme.typography.titleLarge, color = NW.Ink)
        Text("Tap New note to start.", color = NW.InkSoft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun ExactAlarmBanner() {
    val context = LocalContext.current
    NWCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.NotificationsActive, null, tint = NW.Amber)
            Spacer(Modifier.width(10.dp))
            Text("Reminders may arrive a few minutes late.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = NW.Ink)
            TextButton(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
                }
            }) { Text("Allow") }
        }
    }
}
