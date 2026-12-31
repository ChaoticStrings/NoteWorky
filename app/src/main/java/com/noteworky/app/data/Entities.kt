package com.noteworky.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.noteworky.core.AlertLevel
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
    val quantity: Int = 1,
    /** Optional price typed on this line (story 9: never required). */
    val pricePaise: Long? = null,
    /** The purchase recorded when this line was ticked, so un-ticking can undo it. */
    val purchaseId: String? = null,
    /** FILE: path relative to the app's files folder. */
    val filePath: String? = null,
    val mimeType: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)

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
    /** Appointment end time, optional. */
    val endAt: Long? = null,
    /** First occurrence. Fixed repeats count from here so the 31st never drifts. */
    val anchorAt: Long,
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
    val pricePaise: Long? = null,
    val quantity: Int = 1,
    val boughtAt: Long,
    val noteId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val ownerId: String? = null,
)
