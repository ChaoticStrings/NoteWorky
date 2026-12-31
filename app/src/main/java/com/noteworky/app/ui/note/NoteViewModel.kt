package com.noteworky.app.ui.note

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noteworky.app.data.AttachmentStore
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.ItemStoreEntity
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.Repository
import com.noteworky.app.data.StoreEntity
import com.noteworky.core.AlertLevel
import com.noteworky.core.PriceMath
import com.noteworky.core.RepeatRule
import com.noteworky.core.Tag
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NoteUi(
    val loaded: Boolean = false,
    val note: NoteFull? = null,
    val lastPrices: Map<String, Long> = emptyMap(),
    val stores: List<StoreEntity> = emptyList(),
    val itemStores: List<ItemStoreEntity> = emptyList(),
) {
    val estimate: PriceMath.Estimate?
        get() = note?.let { PriceMath.estimate(Repository.estimateLines(it, lastPrices)) }
}

/** A message with an Undo button (story 13: every mistake can be taken back). */
data class Undo(val message: String, val undo: suspend () -> Unit)

class NoteViewModel(
    private val repo: Repository,
    private val files: AttachmentStore,
    val noteId: String,
) : ViewModel() {
    val ui: StateFlow<NoteUi> = combine(
        repo.observeNote(noteId), repo.observeLastPrices(), repo.observeStores(), repo.observeItemStores(),
    ) { n, p, s, links -> NoteUi(true, n, p, s, links) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUi())

    /** Block that should take keyboard focus once it appears. */
    val focus = MutableStateFlow<String?>(null)
    private val undo = Channel<Undo>(Channel.BUFFERED)
    val undos = undo.receiveAsFlow()

    private fun go(block: suspend () -> Unit) { viewModelScope.launch { block() } }

    fun setTitle(t: String) = go { repo.setTitle(noteId, t) }
    fun addTag(t: Tag) = go { repo.addTag(noteId, t) }
    fun removeTag(t: Tag) = go {
        val had = ui.value.note?.schedule(t)
        repo.removeTag(noteId, t)
        undo.send(Undo("Removed #${t.label}") { repo.addTag(noteId, t); had?.let { repo.restoreSchedule(it.copy(deletedAt = null)) } })
    }
    fun setAuto(on: Boolean) = go { repo.setAutoTag(noteId, on) }

    fun add(kind: BlockKind, text: String = "") = go { focus.value = repo.addBlock(noteId, kind, text).takeIf { kind == BlockKind.CHECK || kind == BlockKind.TEXT } }
    fun setText(id: String, t: String) = go { repo.setBlockText(id, t) }
    fun toggle(id: String) = go { repo.toggleCheck(id) }
    fun setPrice(id: String, paise: Long?) = go { repo.setLinePrice(id, paise) }
    fun setQuantity(id: String, q: Int) = go { repo.setQuantity(id, q) }
    fun delete(id: String, label: String) = go {
        repo.deleteBlock(id)
        undo.send(Undo("Deleted $label") { repo.restoreBlock(id) })
    }

    fun addFiles(uris: List<Uri>) = go {
        files.copy(uris).forEach { repo.addBlock(noteId, BlockKind.FILE, it.displayName, it.relativePath, it.mimeType) }
    }
    fun viewIntent(path: String, mime: String?) = files.viewIntent(path, mime)
    fun file(path: String) = files.file(path)

    fun setShopStore(id: String?) = go { repo.setShopStore(noteId, id) }
    fun addStore(name: String) = go {
        if (name.isBlank()) return@go
        val s = repo.storeFor(name)
        repo.setShopStore(noteId, s.id)
    }

    fun saveSchedule(tag: Tag?, whenAt: Long, endAt: Long?, place: String?, rule: RepeatRule?, level: AlertLevel, offsets: List<Int>) =
        go { repo.saveSchedule(noteId, tag, whenAt, endAt, place, rule, level, offsets) }

    fun clearSchedule(tag: Tag?) = go {
        val s = ui.value.note?.schedule(tag) ?: return@go
        repo.deleteSchedule(s)
        undo.send(Undo("Time removed") { repo.restoreSchedule(s.copy(deletedAt = null)) })
    }

    fun done(tag: Tag?) = go {
        val s = ui.value.note?.schedule(tag) ?: return@go
        val prev = repo.markDone(s.id) ?: return@go
        undo.send(Undo(if (s.repeatEvery != null) "Done. Next one is set." else "Marked done") { repo.restoreSchedule(prev) })
    }

    fun reopen(tag: Tag?) = go {
        val s = ui.value.note?.schedule(tag) ?: return@go
        repo.restoreSchedule(s.copy(completedAt = null))
    }

    fun deleteNote(after: () -> Unit) = go {
        repo.deleteNote(noteId)
        after()
    }

    suspend fun restoreNote() = repo.restoreNote(noteId)
}
