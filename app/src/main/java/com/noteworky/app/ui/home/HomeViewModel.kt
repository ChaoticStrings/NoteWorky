package com.noteworky.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.Repository
import com.noteworky.app.data.isActive
import com.noteworky.app.data.offsets
import com.noteworky.app.ui.Fmt
import com.noteworky.core.Checklist
import com.noteworky.core.Tag
import com.noteworky.core.TodayPlanner
import com.noteworky.core.WhenSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class TodayRow(val noteId: String, val title: String, val caption: String, val subtitle: String, val overdue: Boolean, val tag: Tag?)
data class NoteRow(val noteId: String, val title: String, val tags: List<Tag>, val progress: String?, val subtitle: String)
data class HomeState(
    val today: List<TodayRow> = emptyList(),
    val notes: List<NoteRow> = emptyList(),
    val filter: Tag? = null,
    val query: String = "",
    val empty: Boolean = true,
)

class HomeViewModel(private val repo: Repository) : ViewModel() {
    val filter = MutableStateFlow<Tag?>(null)
    val query = MutableStateFlow("")
    private val minuteTick = flow { while (true) { emit(LocalDateTime.now()); delay(60_000) } }

    val state: StateFlow<HomeState> = combine(repo.observeAllNotes(), filter, query, minuteTick) { notes, f, q, now ->
        build(notes, f, q, now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun create(tags: List<Tag>, auto: Boolean, onCreated: (String) -> Unit) = viewModelScope.launch {
        onCreated(repo.createNote(tags, auto))
    }

    private fun build(all: List<NoteFull>, f: Tag?, q: String, now: LocalDateTime): HomeState {
        val byScheduleId = all.flatMap { n -> n.schedules.map { it.id to (n to it) } }.toMap()
        val entries = all.flatMap { n ->
            n.schedules.filter { it.isActive() }.map { s -> TodayPlanner.Entry(s.id, Fmt.local(s.whenAt), s.offsets(), done = false) }
        }
        val today = TodayPlanner.today(entries, now).mapNotNull { shown ->
            val (n, s) = byScheduleId[shown.id] ?: return@mapNotNull null
            val isToday = shown.whenAt.toLocalDate() == now.toLocalDate()
            TodayRow(
                noteId = n.note.id,
                title = n.note.title.ifBlank { "Untitled note" },
                caption = when {
                    shown.overdue && !isToday -> "Overdue · " + Fmt.inDays(s.whenAt)
                    isToday -> if (s.tag == null || s.tag == Tag.APPOINTMENT) "Today" else "Due today"
                    else -> Fmt.dayLong(s.whenAt)
                },
                subtitle = listOfNotNull(
                    Fmt.repeat(s),
                    Fmt.time(s.whenAt).takeIf { s.tag == Tag.APPOINTMENT || s.tag == null },
                    Fmt.inDays(s.whenAt).takeIf { !isToday && !shown.overdue },
                ).joinToString(" · "),
                overdue = shown.overdue,
                tag = s.tag,
            )
        }
        val needle = q.trim().lowercase()
        val rows = all.asSequence()
            .filter { f == null || f in it.tags }
            .filter { n -> needle.isEmpty() || n.note.title.lowercase().contains(needle) || n.blocks.any { it.text.lowercase().contains(needle) } }
            .map { n -> row(n) }
            .toList()
        return HomeState(today, rows, f, q, empty = all.isEmpty())
    }

    private fun row(n: NoteFull): NoteRow {
        val checks = n.checks
        val open = checks.filter { !it.checked }
        val ws = WhenSummary.of(n.schedules.filter { it.isActive() }.map { it.tag to Fmt.local(it.whenAt) })
        val whenText = ws?.let { s -> n.schedule(s.tag)?.let { Fmt.whenSlot(s.tag, it.whenAt) } }
        val repeat = ws?.let { Fmt.repeat(n.schedule(it.tag)) }
        val itemsText = open.take(4).joinToString(", ") { it.text }.let { if (open.size > 4) "$it, +${open.size - 4}" else it }
        val firstText = n.blocks.firstOrNull { it.kind == BlockKind.TEXT && it.text.isNotBlank() }?.text?.lineSequence()?.first()
        val subtitle = listOfNotNull(
            whenText,
            repeat?.let { "repeats ${it.lowercase()}" },
            itemsText.takeIf { it.isNotBlank() && whenText == null },
            firstText.takeIf { whenText == null && itemsText.isBlank() },
        ).joinToString(" · ")
        return NoteRow(
            n.note.id, n.note.title.ifBlank { "Untitled note" }, n.tags,
            Checklist.progress(checks.count { it.checked }, checks.size), subtitle,
        )
    }
}
