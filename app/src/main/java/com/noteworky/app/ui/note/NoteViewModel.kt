package com.noteworky.app.ui.note

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noteworky.app.data.AttachmentStore
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.ItemEntity
import com.noteworky.app.data.ItemStoreEntity
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.PurchaseEntity
import com.noteworky.app.data.Repository
import com.noteworky.app.data.ShoppingPlan
import com.noteworky.app.data.StoreEntity
import com.noteworky.core.AlertLevel
import com.noteworky.core.PriceBook
import com.noteworky.core.Qty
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
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

data class NoteUi(
    val loaded: Boolean = false,
    val note: NoteFull? = null,
    val stores: List<StoreEntity> = emptyList(),
    val items: List<ItemEntity> = emptyList(),
    val purchases: List<PurchaseEntity> = emptyList(),
    val links: List<ItemStoreEntity> = emptyList(),
    val plan: ShoppingPlan.Plan = ShoppingPlan.Plan(emptyList(), emptyMap()),
) {
    val storeNames: Map<String, String> get() = stores.associate { it.id to it.name }
}

/** A past item offered while typing a shopping line. */
data class Suggestion(val item: ItemEntity, val hint: String, val lastQty: Qty?)

/** A message with an Undo button (story 13: every mistake can be taken back). */
data class Undo(val message: String, val undo: suspend () -> Unit)

class NoteViewModel(
    private val repo: Repository,
    private val files: AttachmentStore,
    val noteId: String,
) : ViewModel() {
    private val zone = ZoneId.systemDefault()
    private val shop = combine(repo.observeStores(), repo.observeItems(), repo.observePurchases(), repo.observeItemStores()) { s, i, p, l -> Shop(s, i, p, l) }
    private data class Shop(val stores: List<StoreEntity>, val items: List<ItemEntity>, val purchases: List<PurchaseEntity>, val links: List<ItemStoreEntity>)

    val ui: StateFlow<NoteUi> = combine(repo.observeNote(noteId), shop) { n, sh ->
        val plan = if (n != null && Tag.SHOPPING in n.tags) ShoppingPlan.plan(n.checks, sh.purchases, sh.links, zone) else ShoppingPlan.Plan(emptyList(), emptyMap())
        NoteUi(true, n, sh.stores, sh.items, sh.purchases, sh.links, plan)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteUi())

    /** Block that should take keyboard focus once it appears. */
    val focus = MutableStateFlow<String?>(null)

    /**
     * The shopping line whose panel (amount, price, stores) is open. Kept apart from keyboard
     * focus on purpose: tapping a button in the panel takes focus from the text field, and
     * the panel must not vanish under the finger when that happens.
     */
    val active = MutableStateFlow<String?>(null)
    private val undo = Channel<Undo>(Channel.BUFFERED)
    val undos = undo.receiveAsFlow()

    // One write at a time, in order. Found on a phone: "Tur dal 2kg" typed then the line left
    // ran commitLine before the last keystroke's save, so the "2kg" stayed in the name.
    private val writes = kotlinx.coroutines.sync.Mutex()
    private fun go(block: suspend () -> Unit) { viewModelScope.launch { writes.withLock { block() } } }

    fun setTitle(t: String) = go { repo.setTitle(noteId, t) }
    fun addTag(t: Tag) = go { repo.addTag(noteId, t) }
    fun removeTag(t: Tag) = go {
        val had = ui.value.note?.schedule(t)
        repo.removeTag(noteId, t)
        undo.send(Undo("Removed #${t.label}") { repo.addTag(noteId, t); had?.let { repo.restoreSchedule(it.copy(deletedAt = null)) } })
    }
    fun setAuto(on: Boolean) = go { repo.setAutoTag(noteId, on) }

    fun add(kind: BlockKind, text: String = "") = go {
        val id = repo.addBlock(noteId, kind, text)
        if (kind == BlockKind.CHECK || kind == BlockKind.TEXT) focus.value = id
        if (kind == BlockKind.CHECK) active.value = id
    }
    fun setText(id: String, t: String) = go { repo.setBlockText(id, t) }
    fun commitLine(id: String) = go { repo.commitLine(id) }
    fun toggle(id: String, atStoreId: String? = null) = go { repo.toggleCheck(id, atStoreId) }
    fun setPrice(id: String, paise: Long?) = go { repo.setLinePrice(id, paise) }
    fun setQty(id: String, q: Qty) = go { repo.setQty(id, q) }
    fun setLineStore(id: String, storeId: String?) = go { repo.setLineStore(id, storeId) }
    fun addStoreTo(lineId: String, name: String) = go {
        if (name.isBlank()) return@go
        repo.setLineStore(lineId, repo.storeFor(name).id)
    }
    fun delete(id: String, label: String) = go {
        repo.deleteBlock(id)
        if (active.value == id) active.value = null
        undo.send(Undo("Deleted $label") { repo.restoreBlock(id) })
    }
    fun deleteMany(ids: Collection<String>, label: String) = go {
        val list = ids.toList()
        list.forEach { repo.deleteBlock(it) }
        undo.send(Undo("Deleted $label") { list.forEach { repo.restoreBlock(it) } })
    }
    fun setCaption(id: String, caption: String) = go { repo.setCaption(id, caption) }

    /** Picking a suggestion: the line becomes that item, with the amount you bought last time. */
    fun pick(lineId: String, s: Suggestion) = go {
        repo.setBlockText(lineId, s.item.name)
        s.lastQty?.let { repo.setQty(lineId, it) }
    }

    fun suggestions(lineId: String, typed: String): List<Suggestion> {
        val q = typed.trim().lowercase()
        if (q.length < 2) return emptyList()
        val u = ui.value
        val onList = u.note?.checks?.filter { it.id != lineId }?.mapNotNull { it.itemId }?.toSet().orEmpty()
        return u.items.asSequence()
            .filter { it.name.lowercase().contains(q) && it.name.lowercase() != q && it.id !in onList }
            .sortedWith(compareBy<ItemEntity>({ !it.name.lowercase().startsWith(q) }, { it.name.lowercase() }))
            .take(4)
            .map { item ->
                val mine = u.purchases.filter { it.itemId == item.id }
                // The amount comes from a real buy; a price check is always "1 kg" and says nothing about habit.
                val last = mine.filter { it.noteId != null }.maxByOrNull { it.boughtAt } ?: mine.maxByOrNull { it.boughtAt }
                val best = last?.let { l -> PriceBook.best(ShoppingPlan.history(mine, zone), l.qty) }
                val hint = listOfNotNull(
                    best?.let { b -> PriceBook.unitLabel(b.basedOn.totalPaise!!, b.basedOn.qty) },
                    best?.store?.let(u.storeNames::get),
                ).joinToString(" · ")
                Suggestion(item, hint, last?.qty)
            }.toList()
    }

    fun addFiles(uris: List<Uri>) = go {
        files.copy(uris).forEach { repo.addBlock(noteId, BlockKind.FILE, it.displayName, it.relativePath, it.mimeType) }
    }
    fun viewIntent(path: String, mime: String?) = files.viewIntent(path, mime)
    fun file(path: String) = files.file(path)

    fun setPlace(label: String?, lat: Double?, lng: Double?) = go { repo.setPlace(noteId, label, lat, lng) }

    fun saveSchedule(tag: Tag?, whenAt: Long, rule: RepeatRule?, level: AlertLevel, offsets: List<Int>) =
        go { repo.saveSchedule(noteId, tag, whenAt, rule, level, offsets) }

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

    fun duplicate(then: (String) -> Unit) = go { repo.duplicate(noteId)?.let(then) }

    fun deleteNote(after: () -> Unit) = go {
        repo.deleteNote(noteId)
        after()
    }

    suspend fun restoreNote() = repo.restoreNote(noteId)
}
