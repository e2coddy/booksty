package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [BookEntity::class, AppStateEntity::class],
    version = 4,
    exportSchema = false
)
abstract class BooknestDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun appStateDao(): AppStateDao

    companion object {
        @Volatile
        private var instance: BooknestDatabase? = null

        fun getInstance(context: Context): BooknestDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BooknestDatabase::class.java,
                    "booknest.db"
                ).addMigrations(object : androidx.room.migration.Migration(1, 2) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE books ADD COLUMN paperPages INTEGER NOT NULL DEFAULT 0") }
                }, object : androidx.room.migration.Migration(2, 3) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE books ADD COLUMN readerPages INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE books ADD COLUMN phonePages INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE books ADD COLUMN readingHistory TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE books ADD COLUMN baseFraction REAL NOT NULL DEFAULT -1")
                        db.execSQL("UPDATE books SET phonePages=pages WHERE paperPages>0")
                    }
                }, object : androidx.room.migration.Migration(3, 4) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE books ADD COLUMN shelf TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE books ADD COLUMN series TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE books ADD COLUMN isbn TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE books ADD COLUMN quotes TEXT NOT NULL DEFAULT ''")
                        db.execSQL("ALTER TABLE books ADD COLUMN review TEXT NOT NULL DEFAULT ''")
                    }
                }).build().also { instance = it }
            }
        }
    }
}
