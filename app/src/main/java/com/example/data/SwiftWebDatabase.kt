package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        FilterSubscriptionEntity::class,
        FilterRuleEntity::class,
        ShieldAllowlistEntity::class,
        CustomSearchEngineEntity::class,
        SitePermissionEntity::class,
        ReadingListEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SwiftWebDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun filterDao(): FilterDao
    abstract fun shieldAllowlistDao(): ShieldAllowlistDao
    abstract fun customSearchEngineDao(): CustomSearchEngineDao
    abstract fun sitePermissionDao(): SitePermissionDao
    abstract fun readingListDao(): ReadingListDao

    companion object {
        @Volatile
        private var INSTANCE: SwiftWebDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `site_permissions` (
                        `host` TEXT NOT NULL,
                        `javascript` TEXT NOT NULL,
                        `popups` TEXT NOT NULL,
                        `cookies` TEXT NOT NULL,
                        `autoplay` TEXT NOT NULL,
                        `camera` TEXT NOT NULL,
                        `microphone` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`host`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reading_list` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `siteName` TEXT NOT NULL,
                        `byline` TEXT NOT NULL,
                        `publishedDate` TEXT NOT NULL,
                        `leadImageUrl` TEXT NOT NULL,
                        `excerpt` TEXT NOT NULL,
                        `wordCount` INTEGER NOT NULL,
                        `readingMinutes` INTEGER NOT NULL,
                        `blocksJson` TEXT NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_list_url` ON `reading_list` (`url`)"
                )
            }
        }

        fun getInstance(context: Context): SwiftWebDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SwiftWebDatabase::class.java,
                    "swiftweb_local.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also {
                        INSTANCE = it
                    }
            }
        }
    }
}

