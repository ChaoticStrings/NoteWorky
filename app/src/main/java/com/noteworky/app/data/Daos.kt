package com.noteworky.app.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY sortKey, createdAt DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun observeNote(id: String): Flow<NoteEntity?>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun note(id: String): NoteEntity?

    @Upsert suspend fun upsert(note: NoteEntity)

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY sortKey, createdAt DESC")
    suspend fun allNotes(): List<NoteEntity>

    @Query("UPDATE notes SET sortKey = :key, updatedAt = :at WHERE id = :id")
    suspend fun setSortKey(id: String, key: Double, at: Long)

    @Query("SELECT * FROM note_tags WHERE deletedAt IS NULL ORDER BY position")
    fun observeAllTags(): Flow<List<NoteTagEntity>>

    @Query("SELECT * FROM note_tags WHERE noteId = :noteId ORDER BY position")
    suspend fun tagsIncludingDeleted(noteId: String): List<NoteTagEntity>

    @Upsert suspend fun upsertTag(tag: NoteTagEntity)
}

@Dao
interface BlockDao {
    @Query("SELECT * FROM blocks WHERE deletedAt IS NULL ORDER BY position")
    fun observeAll(): Flow<List<BlockEntity>>

    @Query("SELECT * FROM blocks WHERE noteId = :noteId AND deletedAt IS NULL ORDER BY position")
    fun observeForNote(noteId: String): Flow<List<BlockEntity>>

    @Query("SELECT * FROM blocks WHERE noteId = :noteId AND deletedAt IS NULL ORDER BY position")
    suspend fun forNote(noteId: String): List<BlockEntity>

    @Query("SELECT * FROM blocks WHERE id = :id")
    suspend fun block(id: String): BlockEntity?

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM blocks WHERE noteId = :noteId")
    suspend fun nextPosition(noteId: String): Int

    @Upsert suspend fun upsert(block: BlockEntity)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules WHERE deletedAt IS NULL")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules WHERE deletedAt IS NULL")
    suspend fun all(): List<ScheduleEntity>

    /** Reminders that can still ring: their note is neither deleted nor finished. */
    @Query("SELECT s.* FROM schedules s JOIN notes n ON n.id = s.noteId WHERE s.deletedAt IS NULL AND n.deletedAt IS NULL AND n.finishedAt IS NULL")
    suspend fun live(): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE noteId = :noteId AND deletedAt IS NULL")
    fun observeForNote(noteId: String): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules WHERE noteId = :noteId AND deletedAt IS NULL")
    suspend fun forNote(noteId: String): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE id = :id")
    suspend fun schedule(id: String): ScheduleEntity?

    @Upsert suspend fun upsert(schedule: ScheduleEntity)
}

@Dao
interface ShopDao {
    @Query("SELECT * FROM items WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :id")
    fun observeItem(id: String): Flow<ItemEntity?>

    @Query("SELECT * FROM items WHERE deletedAt IS NULL AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun itemByName(name: String): ItemEntity?

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun item(id: String): ItemEntity?

    @Upsert suspend fun upsertItem(item: ItemEntity)

    @Query(
        """UPDATE items SET deletedAt = :now, updatedAt = :now WHERE deletedAt IS NULL
           AND id NOT IN (SELECT itemId FROM purchases WHERE deletedAt IS NULL AND itemId IS NOT NULL)
           AND id NOT IN (SELECT itemId FROM item_stores WHERE deletedAt IS NULL)
           AND id NOT IN (SELECT itemId FROM blocks WHERE deletedAt IS NULL AND itemId IS NOT NULL)""",
    )
    suspend fun pruneOrphanItems(now: Long): Int

    @Query("SELECT * FROM stores WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun observeStores(): Flow<List<StoreEntity>>

    @Query("SELECT * FROM stores WHERE deletedAt IS NULL AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun storeByName(name: String): StoreEntity?

    @Upsert suspend fun upsertStore(store: StoreEntity)

    @Query("SELECT * FROM item_stores WHERE deletedAt IS NULL")
    fun observeItemStores(): Flow<List<ItemStoreEntity>>

    @Query("SELECT * FROM item_stores WHERE itemId = :itemId AND storeId = :storeId")
    suspend fun itemStore(itemId: String, storeId: String): ItemStoreEntity?

    @Upsert suspend fun upsertItemStore(link: ItemStoreEntity)

    @Query("SELECT * FROM purchases WHERE deletedAt IS NULL ORDER BY boughtAt DESC")
    fun observePurchases(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases WHERE itemId = :itemId AND deletedAt IS NULL ORDER BY boughtAt DESC")
    fun observePurchasesFor(itemId: String): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases WHERE itemId = :itemId AND deletedAt IS NULL ORDER BY boughtAt DESC")
    suspend fun purchasesFor(itemId: String): List<PurchaseEntity>

    @Query("SELECT * FROM purchases WHERE id = :id")
    suspend fun purchase(id: String): PurchaseEntity?

    @Upsert suspend fun upsertPurchase(purchase: PurchaseEntity)
}
