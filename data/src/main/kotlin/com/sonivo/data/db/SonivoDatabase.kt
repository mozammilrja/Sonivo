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
        TranscriptEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class SonivoDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao
    abstract fun library(): LibraryDao
    abstract fun playlists(): PlaylistDao
    abstract fun downloads(): DownloadDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `transcript_line` (`trackId` TEXT NOT NULL, `startMs` INTEGER NOT NULL, `text` TEXT NOT NULL, PRIMARY KEY(`trackId`, `startMs`))")
            }
        }
        val MIGRATIONS = arrayOf(MIGRATION_1_2)
    }
}
