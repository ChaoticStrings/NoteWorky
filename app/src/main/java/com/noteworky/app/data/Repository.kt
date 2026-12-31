package com.noteworky.app.data

import androidx.room.withTransaction
import com.noteworky.core.AlertLevel
import com.noteworky.core.AutoTagger
import com.noteworky.core.PriceMath
import com.noteworky.core.ReminderPlanner
import com.noteworky.core.RepeatCalculator
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatRule
import com.noteworky.core.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.util.UUID

/** A note with everything on it, ready for the screens. */
data class NoteFull(
    val note: NoteEntity,
    val tags: List<Tag>,
    val blocks: List<BlockEntity>,
    val schedules: List<ScheduleEntity>,
) {
    fun schedule(tag: Tag?): ScheduleEntity? = schedules.firstOrNull { it.tag == tag }
    val checks get() = blocks.filter { it.kind == BlockKind.CHECK }
}

fun ScheduleEntity.rule(): RepeatRule? =
    if (repeatEvery != null && repeatUnit != null && repeatMode != null) RepeatRule(repeatEvery, repeatUnit, repeatMode) else null

fun ScheduleEntity.offsets(): List<Int> = alertOffsets.split(',').mapNotNull { it.trim().toIntOrNull() }

fun ScheduleEntity.isActive() = completedAt == null

/** Defaults per tag, from the design: who counts from when, and how loudly. */
object TagDefaults {
    fun repeatMode(tag: Tag?) = if (tag == Tag.APPOINTMENT) RepeatMode.FIXED else RepeatMode.FROM_DONE
    fun offsets(tag: Tag?) = when (tag) {
        Tag.APPOINTMENT -> listOf(24 * 60, 120)
        else -> listOf(0)
    }
    fun alert(tag: Tag?) = AlertLevel.NOTIFY
}

class Repository(
    private val db: AppDatabase,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** Called after any schedule changes, so alarms can be set or cancelled. */
    private val onScheduleChanged: suspend (ScheduleEntity) -> Unit = {},
) {
    private val notes = db.notes()
    private val blocks = db.blocks()
    private val schedules = db.schedules()
    private val shop = db.shop()

    private fun newId() = UUID.randomUUID().toString()

    // ---------------------------------------------------------------- reading

    fun observeAllNotes(): Flow<List<NoteFull>> = combine(
        notes.observeNotes(), notes.observeAllTags(), blocks.observeAll(), schedules.observeAll(),
    ) { ns, ts, bs, ss ->
        val t = ts.groupBy { it.noteId }
        val b = bs.groupBy { it.noteId }
        val s = ss.groupBy { it.noteId }
        ns.map { n -> NoteFull(n, t[n.id].orEmpty().map { it.tag }, b[n.id].orEmpty(), s[n.id].orEmpty()) }
    }

    fun observeNote(id: String): Flow<NoteFull?> = observeAllNotes().map { list -> list.firstOrNull { it.note.id == id } }

    suspend fun noteFull(id: String): NoteFull? {
        val n = notes.note(id)?.takeIf { it.deletedAt == null } ?: return null
        return NoteFull(
            n,
            notes.tagsIncludingDeleted(id).filter { it.deletedAt == null }.map { it.tag },
            blocks.forNote(id),
            schedules.forNote(id),
        )
    }

    // ---------------------------------------------------------------- notes

    suspend fun createNote(tags: List<Tag>, autoTag: Boolean, title: String = ""): String {
        val id = newId()
        val t = now()
        db.withTransaction {
            notes.upsert(NoteEntity(id = id, title = title.trim(), autoTag = autoTag, createdAt = t, updatedAt = t))
            tags.distinct().forEachIndexed { i, tag ->
                notes.upsertTag(NoteTagEntity(newId(), id, tag, i, t, t))
            }
        }
        return id
    }

    suspend fun setTitle(noteId: String, title: String) {
        val n = notes.note(noteId) ?: return
        notes.upsert(n.copy(title = title.take(MAX_TITLE), updatedAt = now()))
        autoTag(noteId)
    }

    suspend fun addTag(noteId: String, tag: Tag) {
        val t = now()
        val existing = notes.tagsIncludingDeleted(noteId)
        val row = existing.firstOrNull { it.tag == tag }
        val position = (existing.filter { it.deletedAt == null }.maxOfOrNull { it.position } ?: -1) + 1
        if (row == null) notes.upsertTag(NoteTagEntity(newId(), noteId, tag, position, t, t))
        else if (row.deletedAt != null) notes.upsertTag(row.copy(deletedAt = null, position = position, updatedAt = t))
        touch(noteId)
    }

    /** Removes the tag and its time. Content stays: it belongs to the note, not the tag. */
    suspend fun removeTag(noteId: String, tag: Tag) {
        val t = now()
        db.withTransaction {
            notes.tagsIncludingDeleted(noteId).firstOrNull { it.tag == tag && it.deletedAt == null }
                ?.let { notes.upsertTag(it.copy(deletedAt = t, updatedAt = t)) }
            notes.note(noteId)?.let { n ->
                if (n.autoTag) {
                    val dismissed = (n.autoDismissed.split(',').filter { it.isNotBlank() } + tag.name).distinct()
                    notes.upsert(n.copy(autoDismissed = dismissed.joinToString(","), updatedAt = t))
                }
            }
        }
        schedules.forNote(noteId).firstOrNull { it.tag == tag }?.let { deleteSchedule(it) }
    }

    suspend fun setAutoTag(noteId: String, on: Boolean) {
        val n = notes.note(noteId) ?: return
        notes.upsert(n.copy(autoTag = on, updatedAt = now()))
        autoTag(noteId)
    }

    /** Soft delete. Returns a token for undo. */
    suspend fun deleteNote(noteId: String) {
        val n = notes.note(noteId) ?: return
        notes.upsert(n.copy(deletedAt = now(), updatedAt = now()))
        schedules.forNote(noteId).forEach { onScheduleChanged(it.copy(deletedAt = now())) }
    }

    suspend fun restoreNote(noteId: String) {
        val n = notes.note(noteId) ?: return
        notes.upsert(n.copy(deletedAt = null, updatedAt = now()))
        schedules.forNote(noteId).forEach { onScheduleChanged(it) }
    }

    private suspend fun touch(noteId: String) {
        notes.note(noteId)?.let { notes.upsert(it.copy(updatedAt = now())) }
    }

    private suspend fun autoTag(noteId: String) {
        val n = notes.note(noteId) ?: return
        if (!n.autoTag) return
        val text = buildString {
            append(n.title).append('\n')
            blocks.forNote(noteId).forEach { append(it.text).append('\n') }
        }
        val dismissed = n.autoDismissed.split(',').filter { it.isNotBlank() }.toSet()
        val have = notes.tagsIncludingDeleted(noteId).filter { it.deletedAt == null }.map { it.tag }.toSet()
        AutoTagger.suggest(text).filter { it !in have && it.name !in dismissed }.sortedBy { it.ordinal }
            .forEach { addTag(noteId, it) }
    }

    // ---------------------------------------------------------------- blocks

    suspend fun addBlock(noteId: String, kind: BlockKind, text: String = "", filePath: String? = null, mimeType: String? = null): String {
        val t = now()
        val id = newId()
        val itemId = if (kind == BlockKind.CHECK && text.isNotBlank() && hasTag(noteId, Tag.SHOPPING)) itemFor(text).id else null
        blocks.upsert(
            BlockEntity(
                id = id, noteId = noteId, kind = kind, position = blocks.nextPosition(noteId), text = text,
                itemId = itemId, filePath = filePath, mimeType = mimeType, createdAt = t, updatedAt = t,
            ),
        )
        touch(noteId)
        return id
    }

    suspend fun setBlockText(blockId: String, text: String) {
        val b = blocks.block(blockId) ?: return
        val clean = text.take(MAX_BLOCK)
        var itemId = b.itemId
        // A shopping line is linked to its catalogue item by name. Renaming the line relinks it.
        if (b.kind == BlockKind.CHECK && hasTag(b.noteId, Tag.SHOPPING)) {
            itemId = if (clean.isBlank()) null else itemFor(clean).id
        }
        blocks.upsert(b.copy(text = clean, itemId = itemId, updatedAt = now()))
        touch(b.noteId)
        autoTag(b.noteId)
    }

    suspend fun setQuantity(blockId: String, quantity: Int) {
        val b = blocks.block(blockId) ?: return
        blocks.upsert(b.copy(quantity = quantity.coerceIn(1, 999), updatedAt = now()))
    }

    suspend fun setLinePrice(blockId: String, pricePaise: Long?) {
        val b = blocks.block(blockId) ?: return
        val t = now()
        blocks.upsert(b.copy(pricePaise = pricePaise, updatedAt = t))
        b.purchaseId?.let { pid -> shop.purchase(pid)?.let { shop.upsertPurchase(it.copy(pricePaise = pricePaise, updatedAt = t)) } }
    }

    /**
     * Tick or un-tick. In a #Shopping note a tick records a purchase (date, store,
     * optional price) and un-ticking removes it again, so mistakes cost nothing (story 13).
     */
    suspend fun toggleCheck(blockId: String) {
        val b = blocks.block(blockId) ?: return
        val t = now()
        db.withTransaction {
            if (!b.checked) {
                var purchaseId: String? = null
                if (b.itemId != null && hasTag(b.noteId, Tag.SHOPPING)) {
                    purchaseId = newId()
                    val store = notes.note(b.noteId)?.shopStoreId
                    shop.upsertPurchase(
                        PurchaseEntity(
                            id = purchaseId, itemId = b.itemId, storeId = store, pricePaise = b.pricePaise,
                            quantity = b.quantity, boughtAt = t, noteId = b.noteId, createdAt = t, updatedAt = t,
                        ),
                    )
                    store?.let { linkStore(b.itemId, it) }
                }
                blocks.upsert(b.copy(checked = true, purchaseId = purchaseId, updatedAt = t))
            } else {
                b.purchaseId?.let { pid -> shop.purchase(pid)?.let { shop.upsertPurchase(it.copy(deletedAt = t, updatedAt = t)) } }
                blocks.upsert(b.copy(checked = false, purchaseId = null, updatedAt = t))
            }
        }
        touch(b.noteId)
    }

    suspend fun deleteBlock(blockId: String) {
        val b = blocks.block(blockId) ?: return
        blocks.upsert(b.copy(deletedAt = now(), updatedAt = now()))
    }

    suspend fun restoreBlock(blockId: String) {
        val b = blocks.block(blockId) ?: return
        blocks.upsert(b.copy(deletedAt = null, updatedAt = now()))
    }

    private suspend fun hasTag(noteId: String, tag: Tag) =
        notes.tagsIncludingDeleted(noteId).any { it.tag == tag && it.deletedAt == null }

    // ---------------------------------------------------------------- schedules

    suspend fun saveSchedule(
        noteId: String,
        tag: Tag?,
        whenAt: Long,
        endAt: Long?,
        place: String?,
        rule: RepeatRule?,
        alert: AlertLevel,
        offsetsMinutes: List<Int>,
    ) {
        val t = now()
        val existing = schedules.forNote(noteId).firstOrNull { it.tag == tag }
        val s = (existing ?: ScheduleEntity(id = newId(), noteId = noteId, tag = tag, whenAt = whenAt, anchorAt = whenAt, createdAt = t, updatedAt = t))
            .copy(
                whenAt = whenAt,
                anchorAt = whenAt,
                endAt = endAt?.takeIf { it > whenAt },
                place = place?.trim()?.ifEmpty { null },
                repeatEvery = rule?.every, repeatUnit = rule?.unit, repeatMode = rule?.mode,
                alertLevel = alert,
                alertOffsets = offsetsMinutes.filter { it >= 0 }.distinct().sortedDescending().ifEmpty { listOf(0) }.joinToString(","),
                completedAt = null, snoozedUntil = null, updatedAt = t,
            )
        schedules.upsert(s)
        touch(noteId)
        onScheduleChanged(s)
    }

    suspend fun deleteSchedule(s: ScheduleEntity) {
        val gone = s.copy(deletedAt = now(), updatedAt = now())
        schedules.upsert(gone)
        onScheduleChanged(gone)
    }

    /**
     * Done: a one-off is completed; a repeat moves to its next date and the
     * note's ticks are cleared for the next round. Returns the previous row for Undo.
     */
    suspend fun markDone(scheduleId: String): ScheduleEntity? {
        val s = schedules.schedule(scheduleId) ?: return null
        val t = now()
        val z = zone()
        val rule = s.rule()
        val updated = if (rule == null) {
            s.copy(completedAt = t, lastDoneAt = t, snoozedUntil = null, updatedAt = t)
        } else {
            val due = ReminderPlanner.fromEpochMillis(s.whenAt, z)
            val next = RepeatCalculator.nextDue(
                ReminderPlanner.fromEpochMillis(s.anchorAt, z), due, ReminderPlanner.fromEpochMillis(t, z), rule,
            )
            val nextMillis = ReminderPlanner.toEpochMillis(next, z)
            s.copy(
                whenAt = nextMillis,
                endAt = s.endAt?.let { it - s.whenAt + nextMillis },
                anchorAt = if (rule.mode == RepeatMode.FROM_DONE) nextMillis else s.anchorAt,
                lastDoneAt = t, snoozedUntil = null, updatedAt = t,
            )
        }
        db.withTransaction {
            schedules.upsert(updated)
            if (rule != null) {
                blocks.forNote(s.noteId).filter { it.kind == BlockKind.CHECK && it.checked }
                    .forEach { blocks.upsert(it.copy(checked = false, purchaseId = null, updatedAt = t)) }
            }
        }
        onScheduleChanged(updated)
        return s
    }

    suspend fun restoreSchedule(previous: ScheduleEntity) {
        val s = previous.copy(updatedAt = now())
        schedules.upsert(s)
        onScheduleChanged(s)
    }

    suspend fun snooze(scheduleId: String, untilMillis: Long) {
        val s = schedules.schedule(scheduleId) ?: return
        val u = s.copy(snoozedUntil = untilMillis, updatedAt = now())
        schedules.upsert(u)
        onScheduleChanged(u)
    }

    suspend fun allSchedules() = schedules.all()
    suspend fun schedule(id: String) = schedules.schedule(id)

    // ---------------------------------------------------------------- shopping

    fun observeItems() = shop.observeItems()
    fun observeStores() = shop.observeStores()
    fun observeItemStores() = shop.observeItemStores()
    fun observePurchases() = shop.observePurchases()
    fun observeItem(id: String) = shop.observeItem(id)
    fun observePurchasesFor(id: String) = shop.observePurchasesFor(id)

    /** Last price paid per item, for the estimate and the line subtitles. */
    fun observeLastPrices(): Flow<Map<String, Long>> = shop.observePurchases().map { ps ->
        ps.filter { it.pricePaise != null }.groupBy { it.itemId }.mapValues { (_, v) -> v.maxBy { it.boughtAt }.pricePaise!! }
    }

    suspend fun itemFor(name: String): ItemEntity {
        val clean = name.trim()
        shop.itemByName(clean)?.let { return it }
        val t = now()
        return ItemEntity(id = newId(), name = clean, createdAt = t, updatedAt = t).also { shop.upsertItem(it) }
    }

    suspend fun updateItem(item: ItemEntity) = shop.upsertItem(item.copy(updatedAt = now()))

    suspend fun storeFor(name: String, online: Boolean = false): StoreEntity {
        val clean = name.trim()
        shop.storeByName(clean)?.let { return it }
        val t = now()
        return StoreEntity(id = newId(), name = clean, online = online, createdAt = t, updatedAt = t).also { shop.upsertStore(it) }
    }

    suspend fun deleteStore(store: StoreEntity) = shop.upsertStore(store.copy(deletedAt = now(), updatedAt = now()))

    suspend fun linkStore(itemId: String, storeId: String) {
        val t = now()
        val existing = shop.itemStore(itemId, storeId)
        if (existing == null) shop.upsertItemStore(ItemStoreEntity(newId(), itemId, storeId, t, t))
        else if (existing.deletedAt != null) shop.upsertItemStore(existing.copy(deletedAt = null, updatedAt = t))
    }

    suspend fun unlinkStore(itemId: String, storeId: String) {
        shop.itemStore(itemId, storeId)?.let { shop.upsertItemStore(it.copy(deletedAt = now(), updatedAt = now())) }
    }

    suspend fun setShopStore(noteId: String, storeId: String?) {
        notes.note(noteId)?.let { notes.upsert(it.copy(shopStoreId = storeId, updatedAt = now())) }
    }

    /** "Add today's price" on the item screen: a purchase with a price, no note needed. */
    suspend fun addPrice(itemId: String, storeId: String?, pricePaise: Long) {
        val t = now()
        shop.upsertPurchase(PurchaseEntity(id = newId(), itemId = itemId, storeId = storeId, pricePaise = pricePaise, boughtAt = t, createdAt = t, updatedAt = t))
        storeId?.let { linkStore(itemId, it) }
    }

    suspend fun deletePurchase(p: PurchaseEntity) = shop.upsertPurchase(p.copy(deletedAt = now(), updatedAt = now()))

    /** Buy again: add the picked past items as unticked lines in one go (story 7). */
    suspend fun addItemsToNote(noteId: String, itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        if (!hasTag(noteId, Tag.SHOPPING)) addTag(noteId, Tag.SHOPPING)
        val onList = blocks.forNote(noteId).filter { it.kind == BlockKind.CHECK && !it.checked }.mapNotNull { it.itemId }.toSet()
        db.withTransaction {
            var pos = blocks.nextPosition(noteId)
            val t = now()
            for (id in itemIds.distinct()) {
                if (id in onList) continue
                val item = shop.item(id) ?: continue
                blocks.upsert(BlockEntity(newId(), noteId, BlockKind.CHECK, pos++, text = item.name, itemId = id, createdAt = t, updatedAt = t))
            }
        }
        touch(noteId)
    }

    companion object {
        const val MAX_TITLE = 200
        const val MAX_BLOCK = 10_000

        fun estimateLines(note: NoteFull, lastPrices: Map<String, Long>) = note.checks.map {
            PriceMath.Line(it.quantity, it.pricePaise ?: it.itemId?.let(lastPrices::get), it.checked)
        }
    }
}
