package com.sonivo.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class, ArtistEntity::class, SeriesEntity::class, SeriesCategoryEntity::class, TrackEntity::class, LikedEntity::class,
        SavedSeriesEntity::class, FollowedArtistEntity::class, HistoryEntity::class, RecentSearchEntity::class, PlaylistEntity::class,
        PlaylistTrackEntity::class, DownloadEntity::class, QueueItemEntity::class, QueueStateEntity::class,
        TranscriptEntity::class, PodcastFeedEntity::class,
        VideoEntity::class, VideoChannelEntity::class, VideoPageEntity::class, SavedVideoEntity::class, SourceReportEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class SonivoDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao
    abstract fun library(): LibraryDao
    abstract fun playlists(): PlaylistDao
    abstract fun downloads(): DownloadDao
    abstract fun feeds(): FeedDao
    abstract fun videos(): VideoDao
    abstract fun reports(): ReportDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `transcript_line` (`trackId` TEXT NOT NULL, `startMs` INTEGER NOT NULL, `text` TEXT NOT NULL, PRIMARY KEY(`trackId`, `startMs`))")
            }
        }
        /** Several audio sources: who a title comes from and under which licence. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("series", "track")) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `providerId` TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `licence` TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `licenceUrl` TEXT")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `attribution` TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("ALTER TABLE `series` ADD COLUMN `atHome` INTEGER NOT NULL DEFAULT 1")
                // Version 1.0 had no sources; its catalog is loaded again. Likes, history and playlists stay.
                db.execSQL("UPDATE `series` SET `atHome` = 0")
                db.execSQL("ALTER TABLE `track` ADD COLUMN `streamType` TEXT NOT NULL DEFAULT 'PROGRESSIVE'")
                db.execSQL("ALTER TABLE `track` ADD COLUMN `downloadable` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `track` ADD COLUMN `publishedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `podcast_feed` (`url` TEXT NOT NULL, `title` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`url`))")
            }
        }
        /** YouTube videos, apart from all audio tables. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `video` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `channelId` TEXT NOT NULL, `channelTitle` TEXT NOT NULL, `thumbnailUrl` TEXT, `durationMs` INTEGER NOT NULL, `publishedAt` INTEGER NOT NULL, `live` INTEGER NOT NULL, `music` INTEGER NOT NULL, `language` TEXT NOT NULL, `embeddable` INTEGER NOT NULL, `madeForKids` INTEGER NOT NULL, `ageRestricted` INTEGER NOT NULL, `allowedIn` TEXT, `blockedIn` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_video_fetchedAt` ON `video` (`fetchedAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `video_channel` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `thumbnailUrl` TEXT, `description` TEXT NOT NULL, `uploads` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `video_page` (`key` TEXT NOT NULL, `ids` TEXT NOT NULL, `next` TEXT, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `saved_video` (`videoId` TEXT NOT NULL, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`videoId`))")
            }
        }
        /** Dates and places, so that new and popular titles can be told apart from the others. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `series` ADD COLUMN `publishedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `series_category` ADD COLUMN `place` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `source_report` (`providerId` TEXT NOT NULL, `lastAnswerAt` INTEGER NOT NULL, `lastSuccessAt` INTEGER NOT NULL, `lastError` TEXT NOT NULL, `lastErrorAt` INTEGER NOT NULL, `titles` INTEGER NOT NULL, PRIMARY KEY(`providerId`))")
            }
        }
        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
    }
}
