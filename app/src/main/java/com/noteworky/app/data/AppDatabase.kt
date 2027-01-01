package com.noteworky.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NoteEntity::class, NoteTagEntity::class, BlockEntity::class, ScheduleEntity::class,
        ItemEntity::class, StoreEntity::class, ItemStoreEntity::class, PurchaseEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun blocks(): BlockDao
    abstract fun schedules(): ScheduleDao
    abstract fun shop(): ShopDao

    companion object {
        /**
         * v1 -> v2. Only ADD COLUMN and UPDATE, no table rebuilds, so nothing can be lost.
         * Prices change meaning from "per piece" to "for the whole line", so they are
         * multiplied out here; the note order keeps what v1 showed (newest edit on top).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            // Room without a SQLiteDriver calls this overload; the SQLiteConnection one would never run.
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "ALTER TABLE notes ADD COLUMN finishedAt INTEGER",
                    "ALTER TABLE notes ADD COLUMN sortKey REAL NOT NULL DEFAULT 0",
                    "ALTER TABLE notes ADD COLUMN place TEXT",
                    "ALTER TABLE notes ADD COLUMN placeLat REAL",
                    "ALTER TABLE notes ADD COLUMN placeLng REAL",
                    "UPDATE notes SET sortKey = -updatedAt",
                    """UPDATE notes SET place = (SELECT s.place FROM schedules s
                        WHERE s.noteId = notes.id AND s.place IS NOT NULL AND s.deletedAt IS NULL
                        ORDER BY s.createdAt LIMIT 1)""",
                    "ALTER TABLE blocks ADD COLUMN amount INTEGER NOT NULL DEFAULT 1",
                    "ALTER TABLE blocks ADD COLUMN unit TEXT NOT NULL DEFAULT 'PCS'",
                    "ALTER TABLE blocks ADD COLUMN storeId TEXT",
                    "ALTER TABLE blocks ADD COLUMN caption TEXT NOT NULL DEFAULT ''",
                    "UPDATE blocks SET amount = MAX(quantity, 1), pricePaise = pricePaise * MAX(quantity, 1)",
                    "ALTER TABLE purchases ADD COLUMN amount INTEGER NOT NULL DEFAULT 1",
                    "ALTER TABLE purchases ADD COLUMN unit TEXT NOT NULL DEFAULT 'PCS'",
                    "UPDATE purchases SET amount = MAX(quantity, 1), pricePaise = pricePaise * MAX(quantity, 1)",
                ).forEach { db.execSQL(it) }
            }
        }

        // Pitfall: never add fallbackToDestructiveMigration() here. It silently
        // wipes every note on the first schema change. Write a Migration instead.
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "noteworky.db").addMigrations(MIGRATION_1_2).build()

        fun inMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }
}
