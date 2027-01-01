package com.noteworky.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.Repository
import com.noteworky.app.data.isActive
import com.noteworky.app.data.offsets
import com.noteworky.app.ui.Fmt
import com.noteworky.app.ui.note.Undo
import com.noteworky.core.Checklist
import com.noteworky.core.QtyUnit
import com.noteworky.core.Tag
import com.noteworky.core.TodayPlanner
import com.noteworky.core.WhenSummary
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class TodayRow(val noteId: String, val title: String, val caption: String, val subtitle: String, val overdue: Boolean, val tag: Tag?)

/** One line of the view-only preview a card shows when its arrow is tapped. */
data class PreviewLine(val text: String, val ticked: Boolean?, val trailing: String? = null)

data class NoteRow(
    val noteId: String,
    val title: String,
    val tags: List<Tag>,
    val progress: String?,
    val subtitle: String,
    val preview: List<PreviewLine>,
    val finished: Boolean,
    /** Whether a swipe right finishes the note or just moves a repeat to its next date. */
    val repeats: Boolean,
)

data class HomeState(
    val tab: Tag? = null,
    val today: List<TodayRow> = emptyList(),
    val notes: List<NoteRow> = emptyList(),
    val finished: List<NoteRow> = emptyList(),
    val query: String = "",
    val empty: Boolean = true,
    val loaded: Boolean = false,
)

class HomeViewModel(private val repo: Repository) : ViewModel() {
    val tab = MutableStateFlow<Tag?>(null)
    val query = MutableStateFlow("")
    val selected = MutableStateFlow<Set<String>>(emptySet())
    private val undo = Channel<Undo>(Channel.BUFFERED)
    val undos = undo.receiveAsFlow()
    private var all: List<NoteFull> = emptyList()
    private val minuteTick = flow { while (true) { emit(LocalDateTime.now()); delay(60_000) } }

    val state: StateFlow<HomeState> = combine(repo.observeAllNotes(), tab, query, minuteTick) { notes, t, q, now ->
        all = notes
        build(notes, t, q, now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun create(tags: List<Tag>, auto: Boolean, onCreated: (String) -> Unit) = viewModelScope.launch {
        onCreated(repo.createNote(tags, auto))
    }

    fun notesFor(ids: Collection<String>): List<NoteFull> = all.filter { it.note.id in ids }

    // ------------------------------------------------------------ selection

    fun toggleSelect(id: String) = selected.update { if (id in it) it - id else it + id }
    fun clearSelection() { selected.value = emptySet() }
    fun selectAll() { selected.value = (state.value.notes + state.value.finished).map { it.noteId }.toSet() }

    // ------------------------------------------------------------ actions (each can be undone)

    fun finish(ids: Collection<String>) = viewModelScope.launch {
        val outs = ids.mapNotNull { repo.finish(it) }
        clearSelection()
        if (outs.isEmpty()) return@launch
        val msg = when {
            outs.size > 1 -> "Finished ${outs.size} notes"
            outs[0].finishedNote -> "Finished"
            else -> "Done. Next one " + (outs[0].nextAt?.let { Fmt.dayInline(it) } ?: "is set")
        }
        undo.send(Undo(msg) { outs.forEach { repo.undoFinish(it) } })
    }

    fun reopen(ids: Collection<String>) = viewModelScope.launch {
        ids.forEach { repo.reopen(it) }
        clearSelection()
    }

    fun discard(ids: Collection<String>) = viewModelScope.launch {
        val list = ids.toList()
        list.forEach { repo.deleteNote(it) }
        clearSelection()
        undo.send(Undo(if (list.size == 1) "Deleted" else "Deleted ${list.size} notes") { list.forEach { repo.restoreNote(it) } })
    }

    fun duplicate(ids: Collection<String>) = viewModelScope.launch {
        val copies = ids.mapNotNull { repo.duplicate(it) }
        clearSelection()
        undo.send(Undo(if (copies.size == 1) "Copy made" else "${copies.size} copies made") { copies.forEach { repo.deleteNote(it) } })
    }

    fun moveToTab(ids: Collection<String>, to: Tag) = viewModelScope.launch {
        val from = tab.value
        ids.forEach { repo.moveToTag(it, from, to) }
        clearSelection()
    }

    /** Drop [id] after [afterId] within what this tab shows (null = top). */
    fun moveAfter(id: String, afterId: String?) = viewModelScope.launch { repo.moveAfter(id, afterId) }

    // ------------------------------------------------------------ building rows

    private fun build(all: List<NoteFull>, t: Tag?, q: String, now: LocalDateTime): HomeState {
        val needle = q.trim().lowercase()
        fun matches(n: NoteFull) = needle.isEmpty() || n.note.title.lowercase().contains(needle) ||
            n.blocks.any { it.text.lowercase().contains(needle) || it.caption.lowercase().contains(needle) } ||
            (n.note.place?.lowercase()?.contains(needle) == true)
        val inTab = all.filter { t == null || t in it.tags }
        val live = inTab.filterNot { it.finished }
        val byScheduleId = live.flatMap { n -> n.schedules.map { it.id to (n to it) } }.toMap()
        // A tab's Today shows its own tag's times (plus a note's untagged reminder).
        // Search narrows Today too (found on a phone: a search for "ZZ" still showed Medicine there).
        val entries = live.filter(::matches).flatMap { n ->
            n.schedules.filter { it.isActive() && (t == null || it.tag == t || it.tag == null) }
                .map { s -> TodayPlanner.Entry(s.id, Fmt.local(s.whenAt), s.offsets(), done = false) }
        }
        val today = TodayPlanner.today(entries, now).mapNotNull { shown ->
            val (n, s) = byScheduleId[shown.id] ?: return@mapNotNull null
            val isToday = shown.whenAt.toLocalDate() == now.toLocalDate()
            TodayRow(
                noteId = n.note.id,
                title = n.note.title.ifBlank { "Untitled note" },
                caption = when {
                    shown.overdue && !isToday -> "Overdue · " + Fmt.inDays(s.whenAt)
                    isToday -> (if (s.tag == null || s.tag == Tag.APPOINTMENT) "Today · " else "Due today · ") + Fmt.time(s.whenAt)
                    else -> Fmt.dayLong(s.whenAt)
                },
                subtitle = listOfNotNull(
                    Fmt.repeat(s),
                    n.note.place,
                    Fmt.inDays(s.whenAt).takeIf { !isToday && !shown.overdue },
                ).joinToString(" · "),
                overdue = shown.overdue,
                tag = s.tag,
            )
        }
        val rows = live.filter(::matches).map(::row)
        val done = inTab.filter { it.finished && matches(it) }.map(::row)
        return HomeState(t, today, rows, done, q, empty = all.none { !it.finished }, loaded = true)
    }

    private fun row(n: NoteFull): NoteRow {
        val checks = n.checks
        val open = checks.filter { !it.checked }
        val active = n.schedules.filter { it.isActive() }
        val ws = WhenSummary.of(active.map { it.tag to Fmt.local(it.whenAt) })
        val whenText = ws?.let { s -> n.schedule(s.tag)?.let { Fmt.whenSlot(s.tag, it.whenAt) } }
        val repeat = ws?.let { Fmt.repeat(n.schedule(it.tag)) }
        val itemsText = open.filter { it.text.isNotBlank() }.take(4).joinToString(", ") { it.text }.let { if (open.size > 4) "$it, +${open.size - 4}" else it }
        val firstText = n.blocks.firstOrNull { it.kind == BlockKind.TEXT && it.text.isNotBlank() }?.text?.lineSequence()?.first()
        val subtitle = listOfNotNull(
            whenText,
            repeat?.let { "repeats ${it.lowercase()}" },
            itemsText.takeIf { it.isNotBlank() && whenText == null },
            firstText.takeIf { whenText == null && itemsText.isBlank() },
        ).joinToString(" · ")
        return NoteRow(
            n.note.id, n.note.title.ifBlank { "Untitled note" }, n.tags,
            Checklist.progressOf(checks.map { it.text to it.checked }), subtitle,
            preview(n), n.finished, repeats = active.any { it.repeatEvery != null },
        )
    }

    /** Simplified, view-only: what you'd glance at, in note order, capped so a card never gets huge. */
    private fun preview(n: NoteFull): List<PreviewLine> {
        val out = mutableListOf<PreviewLine>()
        n.note.place?.let { out += PreviewLine("📍 $it", null) }
        val (open, ticked) = n.blocks.partition { !(it.kind == BlockKind.CHECK && it.checked) }
        for (b in open.sortedBy { it.position } + ticked.sortedBy { it.position }) {
            if (out.size >= MAX_PREVIEW) break
            when (b.kind) {
                BlockKind.CHECK -> if (b.text.isNotBlank()) out += PreviewLine(
                    b.text, b.checked,
                    b.qty.takeIf { it.unit != QtyUnit.PCS || it.amount > 1 }?.label(),
                )
                BlockKind.TEXT -> b.text.lines().filter { it.isNotBlank() }.take(3).forEach { out += PreviewLine(it, null) }
                BlockKind.CODE -> out += PreviewLine("Booking ID  ${b.text}", null)
                BlockKind.PERSON -> out += PreviewLine("👤 ${b.text}", null)
                BlockKind.FILE -> {}
            }
        }
        val files = n.blocks.count { it.kind == BlockKind.FILE }
        if (files > 0) out += PreviewLine(if (files == 1) "1 file" else "$files files", null)
        return out.take(MAX_PREVIEW + 1)
    }

    companion object { const val MAX_PREVIEW = 10 }
}
