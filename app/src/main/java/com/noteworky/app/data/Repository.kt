package com.noteworky.app.data

import androidx.room.withTransaction
import com.noteworky.core.AlertLevel
import com.noteworky.core.AutoTagger
import com.noteworky.core.LineParser
import com.noteworky.core.Ordering
import com.noteworky.core.Qty
import com.noteworky.core.QtyUnit
import com.noteworky.core.ReminderPlanner
import com.noteworky.core.RepeatCalculator
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatRule
import com.noteworky.core.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val finished get() = note.finishedAt != null
}

/** What a swipe-to-finish changed, so Undo can put it all back. */
data class FinishOutcome(val before: NoteEntity, val schedulesBefore: List<ScheduleEntity>, val finishedNote: Boolean, val nextAt: Long?)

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
            notes.upsert(NoteEntity(id = id, title = title.trim(), autoTag = autoTag, sortKey = -t.toDouble(), createdAt = t, updatedAt = t))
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

    /**
     * Swipe right. Every open time is marked done. If any of them repeats, the note stays
     * (it just moved to its next date); otherwise the whole note is finished and leaves the list.
     */
    suspend fun finish(noteId: String): FinishOutcome? {
        val n = notes.note(noteId) ?: return null
        val before = schedules.forNote(noteId)
        val open = before.filter { it.isActive() }
        open.forEach { markDone(it.id) }
        val repeats = open.any { it.rule() != null }
        if (!repeats) notes.upsert(n.copy(finishedAt = now(), updatedAt = now()))
        val nextAt = if (repeats) schedules.forNote(noteId).filter { it.isActive() }.minOfOrNull { it.whenAt } else null
        return FinishOutcome(n, before, finishedNote = !repeats, nextAt = nextAt)
    }

    suspend fun undoFinish(o: FinishOutcome) {
        db.withTransaction {
            notes.note(o.before.id)?.let { notes.upsert(it.copy(finishedAt = o.before.finishedAt, updatedAt = now())) }
        }
        o.schedulesBefore.forEach { restoreSchedule(it) }
    }

    /** Back on the list. Times still ahead come back to life; past ones stay done. */
    suspend fun reopen(noteId: String) {
        val n = notes.note(noteId) ?: return
        notes.upsert(n.copy(finishedAt = null, updatedAt = now()))
        schedules.forNote(noteId).filter { it.completedAt != null && it.whenAt > now() }.forEach { restoreSchedule(it.copy(completedAt = null)) }
    }

    /**
     * A fresh copy right above the original. Ticks stay, but purchases belong to the original only.
     * The copy keeps its times but rings quietly (found on a phone: an exact copy fired a second
     * alert at the same minute), and its title says it's a copy so the two can be told apart.
     */
    suspend fun duplicate(noteId: String): String? {
        val src = noteFull(noteId) ?: return null
        val id = newId()
        val t = now()
        val keys = notes.allNotes().map { it.sortKey }
        val above = keys.filter { it < src.note.sortKey }.maxOrNull()
        val copies = mutableListOf<ScheduleEntity>()
        db.withTransaction {
            notes.upsert(
                src.note.copy(
                    id = id, title = copyTitle(src.note.title), sortKey = Ordering.between(above, src.note.sortKey), finishedAt = null,
                    createdAt = t, updatedAt = t, deletedAt = null,
                ),
            )
            src.tags.forEachIndexed { i, tag -> notes.upsertTag(NoteTagEntity(newId(), id, tag, i, t, t)) }
            src.blocks.forEach { b -> blocks.upsert(b.copy(id = newId(), noteId = id, purchaseId = null, createdAt = t, updatedAt = t)) }
            src.schedules.forEach { s ->
                val c = s.copy(id = newId(), noteId = id, snoozedUntil = null, alertLevel = AlertLevel.QUIET, createdAt = t, updatedAt = t)
                schedules.upsert(c); copies += c
            }
        }
        copies.forEach { onScheduleChanged(it) }
        return id
    }

    private fun copyTitle(t: String) = when {
        t.isBlank() -> t
        t.endsWith(" (copy)") -> t
        else -> "$t (copy)"
    }

    /** Drag to reorder. [toIndex] is the slot in the full list, as shown in the All tab. */
    suspend fun move(noteId: String, toIndex: Int) {
        val rest = notes.allNotes().filter { it.id != noteId }
        moveAfter(noteId, rest.getOrNull(toIndex - 1)?.id)
    }

    /**
     * Drop [noteId] right after [afterId] (null = top of the list). Tabs show a filtered
     * list, so the drop is described by neighbours rather than by an index.
     */
    suspend fun moveAfter(noteId: String, afterId: String?) {
        val list = notes.allNotes().filter { it.id != noteId }
        val i = if (afterId == null) -1 else list.indexOfFirst { it.id == afterId }
        val before = list.getOrNull(i)?.sortKey
        val after = list.getOrNull(i + 1)?.sortKey
        if (Ordering.tooClose(before, after)) { renumber(); return moveAfter(noteId, afterId) }
        notes.setSortKey(noteId, Ordering.between(before, after), now())
    }

    /** Rare: after dozens of drags into the same gap, spread all keys out again. */
    private suspend fun renumber() {
        val t = now()
        db.withTransaction { notes.allNotes().forEachIndexed { i, n -> notes.setSortKey(n.id, i.toDouble(), t) } }
    }

    /** From a tag tab it is a move (swap the tag). From All it just adds the tag. */
    suspend fun moveToTag(noteId: String, from: Tag?, to: Tag) {
        if (from == to) return
        addTag(noteId, to)
        if (from != null) removeTag(noteId, from)
    }

    suspend fun setPlace(noteId: String, label: String?, lat: Double?, lng: Double?) {
        val n = notes.note(noteId) ?: return
        val clean = label?.trim()?.take(MAX_TITLE)?.ifEmpty { null }
        val pinned = lat != null && lng != null
        notes.upsert(n.copy(place = clean ?: if (pinned) "Dropped pin" else null, placeLat = lat.takeIf { pinned }, placeLng = lng.takeIf { pinned }, updatedAt = now()))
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
        // Link by the name without its amount, so "Tur dal 2kg" never becomes its own catalogue item.
        val itemId = if (kind == BlockKind.CHECK && text.isNotBlank() && hasTag(noteId, Tag.SHOPPING)) itemFor(LineParser.parse(text).name).id else null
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
        // A shopping line is linked to its catalogue item by name. While typing it only links to an
        // item that already exists: found on a phone, creating one per keystroke filled the
        // suggestions with "Tur dal 5", "Tur dal 50". New items are made in commitLine (on leaving the line).
        if (b.kind == BlockKind.CHECK && hasTag(b.noteId, Tag.SHOPPING)) {
            itemId = if (clean.isBlank()) null else shop.itemByName(LineParser.parse(clean).name.trim())?.id
        }
        blocks.upsert(b.copy(text = clean, itemId = itemId, updatedAt = now()))
        touch(b.noteId)
        autoTag(b.noteId)
    }

    /**
     * A typed price keeps its price per piece/kg/L when the amount changes (2 kg at ₹480 -> 3 kg at ₹720).
     * Switching pieces to kilos drops it: "₹40 for 1 piece" says nothing about a kilo.
     */
    suspend fun setQty(blockId: String, qty: Qty) {
        val b = blocks.block(blockId) ?: return
        val price = b.pricePaise?.let { com.noteworky.core.UnitPrice.rescale(it, b.qty, qty) }
        blocks.upsert(
            b.copy(
                amount = qty.amount, unit = qty.unit, quantity = if (qty.unit == QtyUnit.PCS) qty.amount.toInt().coerceAtMost(999) else 1,
                pricePaise = price, updatedAt = now(),
            ),
        )
    }

    /** Pins a line to a store (null = let the cheapest known store decide). */
    suspend fun setLineStore(blockId: String, storeId: String?) {
        val b = blocks.block(blockId) ?: return
        blocks.upsert(b.copy(storeId = storeId, updatedAt = now()))
    }

    suspend fun setCaption(blockId: String, caption: String) {
        val b = blocks.block(blockId) ?: return
        blocks.upsert(b.copy(caption = caption.trim().take(MAX_TITLE), updatedAt = now()))
    }

    /**
     * When a shopping line is left (focus moves on), "Tur dal 2kg" becomes the item
     * "Tur dal" with 2 kg on the counter. Only in #Shopping notes: in a task, "2km" is a distance.
     */
    suspend fun commitLine(blockId: String) {
        val b = blocks.block(blockId) ?: return
        if (b.kind != BlockKind.CHECK || !hasTag(b.noteId, Tag.SHOPPING)) return
        if (b.text.isBlank()) return
        val parsed = LineParser.parse(b.text)
        val itemId = itemFor(parsed.name).id
        val qty = parsed.qty
        blocks.upsert(
            b.copy(
                text = if (qty != null) parsed.name else b.text, itemId = itemId, updatedAt = now(),
            ),
        )
        if (qty != null) setQty(blockId, qty)
    }

    /**
     * Catalogue items nothing points to: no purchase, no store, no line. Made by v2.0 for every
     * keystroke of a new line; removed at start-up so they leave the suggestions.
     */
    suspend fun pruneOrphanItems(): Int = shop.pruneOrphanItems(now())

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
    suspend fun toggleCheck(blockId: String, atStoreId: String? = null) {
        val raw = blocks.block(blockId) ?: return
        if (raw.kind == BlockKind.CHECK && raw.itemId == null && raw.text.isNotBlank() && !raw.checked && hasTag(raw.noteId, Tag.SHOPPING)) commitLine(blockId)
        val b = blocks.block(blockId) ?: return
        val t = now()
        db.withTransaction {
            if (!b.checked) {
                var purchaseId: String? = null
                if (b.itemId != null && hasTag(b.noteId, Tag.SHOPPING)) {
                    purchaseId = newId()
                    // The store it was ticked under, else the one picked on the line, else v1's "shopping at".
                    val store = atStoreId ?: b.storeId ?: notes.note(b.noteId)?.shopStoreId
                    shop.upsertPurchase(
                        PurchaseEntity(
                            id = purchaseId, itemId = b.itemId, storeId = store, pricePaise = b.pricePaise,
                            quantity = b.quantity, amount = b.amount, unit = b.unit, boughtAt = t, noteId = b.noteId, createdAt = t, updatedAt = t,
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

    /** The alert type is the note's, not the tag's (Chaotic, v2): saving one time sets it for all of them. */
    suspend fun saveSchedule(
        noteId: String,
        tag: Tag?,
        whenAt: Long,
        rule: RepeatRule?,
        alert: AlertLevel,
        offsetsMinutes: List<Int>,
    ) {
        val t = now()
        val all = schedules.forNote(noteId)
        val existing = all.firstOrNull { it.tag == tag }
        val s = (existing ?: ScheduleEntity(id = newId(), noteId = noteId, tag = tag, whenAt = whenAt, anchorAt = whenAt, createdAt = t, updatedAt = t))
            .copy(
                whenAt = whenAt,
                anchorAt = whenAt,
                endAt = null,
                repeatEvery = rule?.every, repeatUnit = rule?.unit, repeatMode = rule?.mode,
                alertLevel = alert,
                alertOffsets = offsetsMinutes.filter { it >= 0 }.distinct().sortedDescending().ifEmpty { listOf(0) }.joinToString(","),
                completedAt = null, snoozedUntil = null, updatedAt = t,
            )
        schedules.upsert(s)
        touch(noteId)
        onScheduleChanged(s)
        all.filter { it.id != s.id && it.alertLevel != alert }.forEach { other ->
            val o = other.copy(alertLevel = alert, updatedAt = t)
            schedules.upsert(o)
            onScheduleChanged(o)
        }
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
    suspend fun liveSchedules() = schedules.live()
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

    /** Estimate per open line (typed price, else history scaled to the amount), for notifications. */
    suspend fun lineEstimates(note: NoteFull): Map<String, Long> {
        val plan = ShoppingPlan.plan(note.checks, shop.observePurchases().first(), shop.observeItemStores().first(), zone())
        return plan.byBlock.mapNotNull { (id, l) -> l.estimatePaise?.let { id to it } }.toMap()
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
    suspend fun addPrice(itemId: String, storeId: String?, pricePaise: Long, qty: Qty = Qty.ONE) {
        val t = now()
        shop.upsertPurchase(
            PurchaseEntity(
                id = newId(), itemId = itemId, storeId = storeId, pricePaise = pricePaise, amount = qty.amount, unit = qty.unit,
                boughtAt = t, createdAt = t, updatedAt = t,
            ),
        )
        storeId?.let { linkStore(itemId, it) }
    }

    /**
     * "Update prices": one price check per changed row, for one piece/kg/L at that store.
     * Price checks have no note, which is how Buy again and "last amount" tell them from a real buy.
     */
    suspend fun savePrices(changes: List<com.noteworky.core.BulkPrices.Change>): Int {
        db.withTransaction {
            changes.forEach { c -> addPrice(c.itemId, c.storeId, c.perBasePaise, com.noteworky.core.UnitPrice.base(c.unit)) }
        }
        return changes.size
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
                // Comes back with the amount you bought last time (500 g of dal, not "1").
                val last = shop.purchasesFor(id).firstOrNull { it.noteId != null }
                blocks.upsert(
                    BlockEntity(
                        newId(), noteId, BlockKind.CHECK, pos++, text = item.name, itemId = id,
                        amount = last?.amount ?: 1, unit = last?.unit ?: QtyUnit.PCS, quantity = last?.quantity ?: 1,
                        createdAt = t, updatedAt = t,
                    ),
                )
            }
        }
        touch(noteId)
    }

    companion object {
        const val MAX_TITLE = 200
        const val MAX_BLOCK = 10_000

    }
}
