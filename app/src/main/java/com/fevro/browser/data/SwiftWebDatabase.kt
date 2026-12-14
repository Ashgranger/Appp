package com.fevro.browser.data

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
        ReadingListEntity::class,
        PersistedTabGroupEntity::class,
        PersistedTabEntity::class,
        SearchQueryHistoryEntity::class,
        SiteTrackerStatsEntity::class,
        SiteTrackerExceptionEntity::class,
        NewsFeedSourceEntity::class
    ],
    version = 9,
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
    abstract fun tabSessionDao(): TabSessionDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun siteTrackerDao(): SiteTrackerDao
    abstract fun newsFeedSourceDao(): NewsFeedSourceDao

    companion object {
        @Volatile
        private var INSTANCE: SwiftWebDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `filter_subscriptions` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `sourceUrl` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `ruleCount` INTEGER NOT NULL,
                        `lastUpdatedAt` INTEGER NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `filter_rules` (
                        `domain` TEXT NOT NULL,
                        `subscriptionId` TEXT NOT NULL,
                        `isUserCustom` INTEGER NOT NULL,
                        PRIMARY KEY(`domain`, `subscriptionId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shield_allowlist` (
                        `host` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`host`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_search_engines` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `searchUrlTemplate` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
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

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tab_groups` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `colorName` TEXT NOT NULL,
                        `isCollapsed` INTEGER NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `open_tabs` (
                        `id` TEXT NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `groupId` TEXT,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `isDesktopMode` INTEGER NOT NULL,
                        `textZoomPercent` INTEGER NOT NULL,
                        `parentTabId` TEXT,
                        `isActive` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `search_history` (
                        `normalizedQuery` TEXT NOT NULL,
                        `query` TEXT NOT NULL,
                        `searchCount` INTEGER NOT NULL,
                        `lastSearchedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedQuery`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `isIncognito` INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `site_tracker_stats` (
                        `siteHost` TEXT NOT NULL,
                        `totalBlocked` INTEGER NOT NULL,
                        `analyticsBlocked` INTEGER NOT NULL,
                        `adsBlocked` INTEGER NOT NULL,
                        `socialBlocked` INTEGER NOT NULL,
                        `fingerprintingBlocked` INTEGER NOT NULL,
                        `otherBlocked` INTEGER NOT NULL,
                        `uniqueTrackersCount` INTEGER NOT NULL,
                        `topCompaniesCsv` TEXT NOT NULL,
                        `lastVisitedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`siteHost`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `site_tracker_exceptions` (
                        `siteHost` TEXT NOT NULL,
                        `trackerHost` TEXT NOT NULL,
                        `allowTracker` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`siteHost`, `trackerHost`)
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `site_permissions` ADD COLUMN `textZoomPercent` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `site_permissions` ADD COLUMN `desktopMode` TEXT NOT NULL DEFAULT 'DEFAULT'")
                db.execSQL("ALTER TABLE `site_permissions` ADD COLUMN `darkMode` TEXT NOT NULL DEFAULT 'DEFAULT'")
                db.execSQL("ALTER TABLE `open_tabs` ADD COLUMN `lastActiveAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `open_tabs` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `news_feed_sources` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `feedUrl` TEXT NOT NULL,
                        `categoryName` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `lastFetchedAt` INTEGER NOT NULL,
                        `lastArticleCount` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_news_feed_sources_feedUrl` ON `news_feed_sources` (`feedUrl`)"
                )
            }
        }

        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tab_groups` ADD COLUMN `workspaceId` TEXT NOT NULL DEFAULT 'default'")
                db.execSQL("ALTER TABLE `open_tabs` ADD COLUMN `workspaceId` TEXT NOT NULL DEFAULT 'default'")
                db.execSQL("ALTER TABLE `open_tabs` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `open_tabs` ADD COLUMN `isSleeping` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): SwiftWebDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SwiftWebDatabase::class.java,
                    "swiftweb_local.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9
                    )
                    .build()
                    .also {
                        INSTANCE = it
                    }
            }
        }
    }
}
