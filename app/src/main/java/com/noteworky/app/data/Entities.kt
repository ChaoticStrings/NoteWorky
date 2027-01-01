package com.noteworky.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.noteworky.core.AlertLevel
import com.noteworky.core.Qty
import com.noteworky.core.QtyUnit
import com.noteworky.core.RepeatMode
import com.noteworky.core.RepeatUnit
import com.noteworky.core.Tag

/*
 * Sync-ready rules for every table (no sync in v1, but no rewrite later):
 *  - id is a random UUID string, so two phones never pick the same id.
 *  - updatedAt is set on every write: "last writer wins" needs it.
 *  - deletedAt marks a delete instead of removing the row (a tombstone),
 *    so a future sync can tell other devices the row is gone.
 *  - ownerId stays null until Google login exists.
 * Times are epoch milliseconds (UTC). Money is whole paise.
 */

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String = "",
    /** Auto tagging for this note. Off by default in v1. */
    val autoTag: Boolean = false,
    /** Tags the user removed from an auto-tagged note; Auto never adds them back. */
    val autoDismissed: String = "",
    /** The store you are shopping at right now; ticked lines record this store. */
    val shopStoreId: String? = null,
    /** v2: set when the note is finished (swiped right). Finished notes leave the main list. */
    val finishedAt: Long? = null,
    /** v2: manual order, ascending. New notes get -createdAt so they land on top. See core Ordering. */
    @ColumnInfo(defaultValue = "0") val sortKey: Double = 0.0,
    /** v2: the Where slot. Moved here from schedules: a note has one place, whatever its tags. */
    val place: String? = null,
    val placeLat: Double? = null,
    val placeLng: Double? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)

@Entity(
    tableName = "note_tags",
    indices = [Index(value = ["noteId", "tag"], unique = true)],
)
data class NoteTagEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val tag: Tag,
    /** Cards stack in this order. */
    val position: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)

enum class BlockKind { TEXT, CHECK, FILE, PERSON, CODE }

/** Everything inside a note is a block, so any note can hold any mix (story 12). */
@Entity(tableName = "blocks", indices = [Index("noteId"), Index("itemId")])
data class BlockEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val kind: BlockKind,
    val position: Int,
    val text: String = "",
    val checked: Boolean = false,
    /** CHECK lines in a #Shopping note point at one catalogue item (story 8: one item, not copies). */
    val itemId: String? = null,
    /** v1 count. Kept in step with [amount] for pieces; read [qty] instead. */
    val quantity: Int = 1,
    /**
     * Optional price typed on this line (story 9: never required).
     * v2: the price for the whole line (500 g for ₹120), no longer per piece.
     */
    val pricePaise: Long? = null,
    /** v2: how much, in pieces, grams or millilitres. */
    @ColumnInfo(defaultValue = "1") val amount: Long = 1,
    @ColumnInfo(defaultValue = "PCS") val unit: QtyUnit = QtyUnit.PCS,
    /** v2: store picked on this line. Null lets the cheapest known store decide. */
    val storeId: String? = null,
    /** v2: FILE: a caption under the thumbnail. [text] keeps the original file name. */
    @ColumnInfo(defaultValue = "") val caption: String = "",
    /** The purchase recorded when this line was ticked, so un-ticking can undo it. */
    val purchaseId: String? = null,
    /** FILE: path relative to the app's files folder. */
    val filePath: String? = null,
    val mimeType: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
) {
    val qty: Qty get() = Qty(amount.coerceIn(1, Qty.MAX_AMOUNT), unit)
}

/**
 * One When/Repeat/Alert per tag on a note (tag null = a plain note's reminder).
 * Kept apart from notes so a note with two tags has two independent times.
 */
@Entity(tableName = "schedules", indices = [Index("noteId")])
data class ScheduleEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val tag: Tag?,
    val whenAt: Long,
    /** v1 appointment end time. Dropped from the UI in v2 (Chaotic: "what is the end time of an appointment?"). */
    val endAt: Long? = null,
    /** First occurrence. Fixed repeats count from here so the 31st never drifts. */
    val anchorAt: Long,
    /** v1 only. v2 keeps the place on the note; the migration copies it there. */
    val place: String? = null,
    val repeatEvery: Int? = null,
    val repeatUnit: RepeatUnit? = null,
    val repeatMode: RepeatMode? = null,
    val alertLevel: AlertLevel = AlertLevel.NOTIFY,
    /** Minutes before whenAt, comma separated, e.g. "10080,0" = 7 days before and on time. */
    val alertOffsets: String = "0",
    val snoozedUntil: Long? = null,
    val lastDoneAt: Long? = null,
    /** Set when a one-off is done; repeating ones move whenAt instead. */
    val completedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)

enum class BrandRule { THIS_BRAND, ANY_BRAND }

@Entity(tableName = "items", indices = [Index("name")])
data class ItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val detail: String = "",
    val brandRule: BrandRule = BrandRule.THIS_BRAND,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)

@Entity(tableName = "stores")
data class StoreEntity(
    @PrimaryKey val id: String,
    val name: String,
    val online: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)

@Entity(tableName = "item_stores", indices = [Index(value = ["itemId", "storeId"], unique = true), Index("storeId")])
data class ItemStoreEntity(
    @PrimaryKey val id: String,
    val itemId: String,
    val storeId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)

@Entity(tableName = "purchases", indices = [Index("itemId")])
data class PurchaseEntity(
    @PrimaryKey val id: String,
    val itemId: String,
    val storeId: String? = null,
    /** v2: what was paid for [amount] in total (v1 stored it per piece; the migration multiplied it out). */
    val pricePaise: Long? = null,
    val quantity: Int = 1,
    @ColumnInfo(defaultValue = "1") val amount: Long = 1,
    @ColumnInfo(defaultValue = "PCS") val unit: QtyUnit = QtyUnit.PCS,
    val boughtAt: Long,
    val noteId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
) {
    val qty: Qty get() = Qty(amount.coerceIn(1, Qty.MAX_AMOUNT), unit)
}
