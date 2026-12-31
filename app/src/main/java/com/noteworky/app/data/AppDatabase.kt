package com.noteworky.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        NoteEntity::class, NoteTagEntity::class, BlockEntity::class, ScheduleEntity::class,
        ItemEntity::class, StoreEntity::class, ItemStoreEntity::class, PurchaseEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun blocks(): BlockDao
    abstract fun schedules(): ScheduleDao
    abstract fun shop(): ShopDao

    companion object {
        // Pitfall: never add fallbackToDestructiveMigration() here. It silently
        // wipes every note on the first schema change. Write a Migration instead.
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "noteworky.db").build()

        fun inMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }
}
