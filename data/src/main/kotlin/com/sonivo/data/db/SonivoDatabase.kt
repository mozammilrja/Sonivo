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
    ],
    version = 3,
    exportSchema = true,
)
abstract class SonivoDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao
    abstract fun library(): LibraryDao
    abstract fun playlists(): PlaylistDao
    abstract fun downloads(): DownloadDao
    abstract fun feeds(): FeedDao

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
        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
    }
}
