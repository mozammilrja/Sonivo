package com.sonivo.data.db

import androidx.room.*
import com.sonivo.core.model.DownloadError
import com.sonivo.core.model.DownloadStatus
import com.sonivo.core.model.TrackKind
import kotlinx.coroutines.flow.Flow

@Dao
abstract class CatalogDao {
    @Query("SELECT * FROM category ORDER BY position") abstract fun categories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM category WHERE id = :id") abstract fun category(id: String): Flow<CategoryEntity?>
    @Query("SELECT * FROM series ORDER BY position") abstract fun series(): Flow<List<SeriesEntity>>
    @Query("SELECT s.* FROM series s JOIN series_category c ON c.seriesId = s.id WHERE c.categoryId = :categoryId ORDER BY s.position")
    abstract fun seriesInCategory(categoryId: String): Flow<List<SeriesEntity>>
    @Query("SELECT * FROM series WHERE id = :id") abstract fun seriesById(id: String): Flow<SeriesEntity?>
    @Query("SELECT * FROM series WHERE artistId = :artistId ORDER BY position") abstract fun seriesByArtist(artistId: String): Flow<List<SeriesEntity>>
    @Query("SELECT * FROM artist WHERE id = :id") abstract fun artist(id: String): Flow<ArtistEntity?>
    @Query("SELECT * FROM track WHERE seriesId = :seriesId ORDER BY number") abstract fun tracks(seriesId: String): Flow<List<TrackEntity>>
    @Query("SELECT COUNT(*) FROM track WHERE seriesId = :seriesId") abstract suspend fun trackCount(seriesId: String): Int
    @Query("SELECT * FROM track WHERE kind IN (:kinds) AND available ORDER BY number, seriesId LIMIT :limit") abstract fun tracksOfKinds(kinds: Set<TrackKind>, limit: Int): Flow<List<TrackEntity>>
    @Query("SELECT * FROM track WHERE id IN (:ids)") abstract suspend fun tracksByIds(ids: List<String>): List<TrackEntity>
    @Query("SELECT COUNT(*) FROM series") abstract suspend fun seriesCount(): Int
    @Query("SELECT COUNT(*) FROM track") abstract suspend fun allTrackCount(): Int
    @Query("SELECT trackCount FROM series WHERE id = :id") abstract suspend fun expectedTracks(id: String): Int?

    @Query("SELECT * FROM track WHERE searchKey LIKE :a ESCAPE '\\' OR searchKey LIKE :b ESCAPE '\\' ORDER BY seriesId, number LIMIT :limit") abstract suspend fun searchTracks(a: String, b: String, limit: Int): List<TrackEntity>
    @Query("SELECT * FROM series WHERE searchKey LIKE :a ESCAPE '\\' OR searchKey LIKE :b ESCAPE '\\' ORDER BY position LIMIT :limit") abstract suspend fun searchSeries(a: String, b: String, limit: Int): List<SeriesEntity>
    @Query("SELECT * FROM artist WHERE searchKey LIKE :a ESCAPE '\\' OR searchKey LIKE :b ESCAPE '\\' LIMIT :limit") abstract suspend fun searchArtists(a: String, b: String, limit: Int): List<ArtistEntity>

    @Query("SELECT * FROM transcript_line WHERE trackId = :trackId ORDER BY startMs") abstract suspend fun transcript(trackId: String): List<TranscriptEntity>
    @Upsert abstract suspend fun putTranscript(items: List<TranscriptEntity>)
    @Upsert abstract suspend fun putCategories(items: List<CategoryEntity>)
    @Upsert abstract suspend fun putArtists(items: List<ArtistEntity>)
    @Upsert abstract suspend fun putSeries(items: List<SeriesEntity>)
    @Upsert abstract suspend fun putTracks(items: List<TrackEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun putLinks(items: List<SeriesCategoryEntity>)
    @Query("DELETE FROM category") abstract suspend fun clearCategories()
    @Query("DELETE FROM series_category") abstract suspend fun clearLinks()
    @Query("DELETE FROM series") abstract suspend fun clearSeries()
    @Query("DELETE FROM artist") abstract suspend fun clearArtists()

    /** Drops tracks of vanished series, except those the user liked, played, downloaded or put in a playlist. */
    @Query(
        """DELETE FROM track WHERE seriesId NOT IN (SELECT id FROM series)
           AND id NOT IN (SELECT trackId FROM liked) AND id NOT IN (SELECT trackId FROM history)
           AND id NOT IN (SELECT trackId FROM download) AND id NOT IN (SELECT trackId FROM playlist_track)"""
    )
    abstract suspend fun dropOrphanTracks()

    /** All or nothing: a failed refresh never leaves half a catalog. */
    @Transaction
    open suspend fun replaceCatalog(categories: List<CategoryEntity>, artists: List<ArtistEntity>, series: List<SeriesEntity>, links: List<SeriesCategoryEntity>) {
        clearCategories(); clearLinks(); clearSeries(); clearArtists()
        putCategories(categories); putArtists(artists); putSeries(series); putLinks(links)
        dropOrphanTracks()
    }
    @Query("DELETE FROM track WHERE seriesId = :seriesId AND id NOT IN (:keep)") abstract suspend fun dropTracksExcept(seriesId: String, keep: List<String>)
}

@Dao
interface LibraryDao {
    @Query("SELECT t.* FROM track t JOIN liked l ON l.trackId = t.id ORDER BY l.likedAt DESC") fun liked(): Flow<List<TrackEntity>>
    @Query("SELECT EXISTS(SELECT 1 FROM liked WHERE trackId = :id)") fun isLiked(id: String): Flow<Boolean>
    @Upsert suspend fun like(e: LikedEntity)
    @Query("DELETE FROM liked WHERE trackId = :id") suspend fun unlike(id: String)
    @Query("SELECT s.* FROM series s JOIN saved_series v ON v.seriesId = s.id ORDER BY v.savedAt DESC") fun savedSeries(): Flow<List<SeriesEntity>>
    @Query("SELECT EXISTS(SELECT 1 FROM saved_series WHERE seriesId = :id)") fun isSaved(id: String): Flow<Boolean>
    @Upsert suspend fun save(e: SavedSeriesEntity)
    @Query("DELETE FROM saved_series WHERE seriesId = :id") suspend fun unsave(id: String)
    @Query("SELECT a.* FROM artist a JOIN followed_artist f ON f.artistId = a.id ORDER BY f.followedAt DESC") fun followed(): Flow<List<ArtistEntity>>
    @Query("SELECT EXISTS(SELECT 1 FROM followed_artist WHERE artistId = :id)") fun isFollowed(id: String): Flow<Boolean>
    @Upsert suspend fun follow(e: FollowedArtistEntity)
    @Query("DELETE FROM followed_artist WHERE artistId = :id") suspend fun unfollow(id: String)
    @Query("SELECT t.*, h.playedAt, h.positionMs, h.completed FROM track t JOIN history h ON h.trackId = t.id ORDER BY h.playedAt DESC LIMIT :limit") fun history(limit: Int): Flow<List<HistoryRow>>
    @Query("SELECT * FROM history WHERE trackId = :id") suspend fun historyOf(id: String): HistoryEntity?
    @Upsert suspend fun putHistory(e: HistoryEntity)
    @Query("DELETE FROM history") suspend fun clearHistory()
    @Query("SELECT `query` FROM recent_search ORDER BY searchedAt DESC LIMIT 10") fun recentSearches(): Flow<List<String>>
    @Upsert suspend fun putSearch(e: RecentSearchEntity)
    @Query("DELETE FROM recent_search") suspend fun clearSearches()

    @Query("SELECT * FROM queue_item ORDER BY position") suspend fun queue(): List<QueueItemEntity>
    @Query("SELECT * FROM queue_state WHERE id = 0") suspend fun queueState(): QueueStateEntity?
    @Query("DELETE FROM queue_item") suspend fun clearQueue()
    @Insert suspend fun putQueue(items: List<QueueItemEntity>)
    @Upsert suspend fun putQueueState(e: QueueStateEntity)
    @Transaction suspend fun replaceQueue(items: List<QueueItemEntity>, state: QueueStateEntity) {
        clearQueue(); putQueue(items); putQueueState(state)
    }
}

private const val PLAYLIST_ROW = """SELECT p.*, COUNT(t.id) AS trackCount, COALESCE(SUM(t.durationMs), 0) AS durationMs,
    (SELECT t2.artworkUrl FROM playlist_track x JOIN track t2 ON t2.id = x.trackId WHERE x.playlistId = p.id ORDER BY x.position LIMIT 1) AS artworkUrl
    FROM playlist p LEFT JOIN playlist_track pt ON pt.playlistId = p.id LEFT JOIN track t ON t.id = pt.trackId"""

@Dao
interface PlaylistDao {
    @Query("$PLAYLIST_ROW GROUP BY p.id ORDER BY p.createdAt DESC") fun playlists(): Flow<List<PlaylistRow>>
    @Query("$PLAYLIST_ROW WHERE p.id = :id GROUP BY p.id") fun playlist(id: Long): Flow<PlaylistRow?>
    @Query("SELECT t.* FROM track t JOIN playlist_track p ON p.trackId = t.id WHERE p.playlistId = :id ORDER BY p.position") fun tracks(id: Long): Flow<List<TrackEntity>>
    @Query("SELECT playlistId FROM playlist_track WHERE trackId = :trackId") fun containing(trackId: String): Flow<List<Long>>
    @Insert suspend fun create(e: PlaylistEntity): Long
    @Query("UPDATE playlist SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM playlist WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_track WHERE playlistId = :id") suspend fun nextPosition(id: Long): Int
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(items: List<PlaylistTrackEntity>)
    @Query("DELETE FROM playlist_track WHERE playlistId = :id AND trackId = :trackId") suspend fun remove(id: Long, trackId: String)
    @Query("DELETE FROM playlist_track WHERE playlistId = :id") suspend fun clear(id: Long)
    @Transaction suspend fun append(id: Long, trackId: String) = insert(listOf(PlaylistTrackEntity(id, trackId, nextPosition(id))))
    @Transaction suspend fun replace(id: Long, trackIds: List<String>) { clear(id); insert(trackIds.distinct().mapIndexed { i, t -> PlaylistTrackEntity(id, t, i) }) }
}

private const val DOWNLOAD_ROW = "SELECT t.*, d.status, d.bytesDone, d.bytesTotal, d.error, d.updatedAt FROM download d JOIN track t ON t.id = d.trackId"

@Dao
interface DownloadDao {
    @Query("$DOWNLOAD_ROW ORDER BY d.queuedAt") fun all(): Flow<List<DownloadRow>>
    @Query("$DOWNLOAD_ROW WHERE d.trackId = :id") fun row(id: String): Flow<DownloadRow?>
    @Query("SELECT * FROM download WHERE trackId = :id") suspend fun get(id: String): DownloadEntity?
    @Query("SELECT * FROM download") suspend fun snapshot(): List<DownloadEntity>
    @Query("SELECT * FROM download WHERE status IN ('QUEUED', 'RUNNING') ORDER BY queuedAt LIMIT 1") suspend fun next(): DownloadEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(items: List<DownloadEntity>)
    @Query("UPDATE download SET status = :to, error = NULL, updatedAt = :now WHERE trackId = :id AND status IN (:from)") suspend fun move(id: String, from: List<DownloadStatus>, to: DownloadStatus, now: Long): Int
    @Query("UPDATE download SET status = :to, error = NULL, updatedAt = :now WHERE status IN (:from)") suspend fun moveAll(from: List<DownloadStatus>, to: DownloadStatus, now: Long): Int
    // Progress only counts while the row is still RUNNING, so a pause or cancel always wins.
    @Query("UPDATE download SET bytesDone = :done, bytesTotal = :total, updatedAt = :now WHERE trackId = :id AND status = 'RUNNING'") suspend fun progress(id: String, done: Long, total: Long, now: Long): Int
    @Query("UPDATE download SET status = 'COMPLETED', bytesDone = :bytes, bytesTotal = :bytes, path = :path, error = NULL, updatedAt = :now WHERE trackId = :id AND status = 'RUNNING'") suspend fun complete(id: String, bytes: Long, path: String, now: Long): Int
    @Query("UPDATE download SET status = 'FAILED', error = :error, updatedAt = :now WHERE trackId = :id AND status = 'RUNNING'") suspend fun fail(id: String, error: DownloadError, now: Long)
    @Query("DELETE FROM download WHERE trackId = :id") suspend fun delete(id: String)
    @Query("DELETE FROM download") suspend fun deleteAll()
}
