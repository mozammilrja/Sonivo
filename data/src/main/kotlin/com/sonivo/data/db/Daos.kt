package com.sonivo.data.db

import androidx.room.*
import com.sonivo.core.model.DownloadError
import com.sonivo.core.model.DownloadStatus
import com.sonivo.core.model.TrackKind
import kotlinx.coroutines.flow.Flow

/** The listener refers to this track. */
private const val IN_USE = "id IN (SELECT trackId FROM liked) OR id IN (SELECT trackId FROM history) OR id IN (SELECT trackId FROM download) OR id IN (SELECT trackId FROM playlist_track) OR id IN (SELECT trackId FROM queue_item)"

@Dao
abstract class CatalogDao {
    @Query("SELECT * FROM category ORDER BY position") abstract fun categories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM category WHERE id = :id") abstract fun category(id: String): Flow<CategoryEntity?>
    @Query("SELECT * FROM series WHERE atHome ORDER BY position") abstract fun series(): Flow<List<SeriesEntity>>
    @Query("SELECT s.* FROM series s JOIN series_category c ON c.seriesId = s.id WHERE c.categoryId = :categoryId ORDER BY c.place, s.position")
    abstract fun seriesInCategory(categoryId: String): Flow<List<SeriesEntity>>
    /** Without what was only found by leafing through the category. */
    @Query("SELECT s.* FROM series s JOIN series_category c ON c.seriesId = s.id WHERE c.categoryId = :categoryId AND s.atHome ORDER BY c.place, s.position")
    abstract fun homeShelf(categoryId: String): Flow<List<SeriesEntity>>
    @Query("SELECT * FROM series WHERE id = :id") abstract fun seriesById(id: String): Flow<SeriesEntity?>
    @Query("SELECT * FROM series WHERE artistId = :artistId ORDER BY position") abstract fun seriesByArtist(artistId: String): Flow<List<SeriesEntity>>
    @Query("SELECT * FROM artist WHERE id = :id") abstract fun artist(id: String): Flow<ArtistEntity?>
    @Query("SELECT * FROM track WHERE seriesId = :seriesId ORDER BY publishedAt DESC, number") abstract fun tracks(seriesId: String): Flow<List<TrackEntity>>
    @Query("SELECT COUNT(*) FROM track WHERE seriesId = :seriesId") abstract suspend fun trackCount(seriesId: String): Int
    @Query("SELECT * FROM track WHERE kind IN (:kinds) AND available ORDER BY number, seriesId LIMIT :limit") abstract fun tracksOfKinds(kinds: Set<TrackKind>, limit: Int): Flow<List<TrackEntity>>
    @Query("SELECT * FROM track WHERE id IN (:ids)") abstract suspend fun tracksByIds(ids: List<String>): List<TrackEntity>
    @Query("SELECT COUNT(*) FROM series WHERE atHome AND providerId IN (:providers)") abstract suspend fun seriesCount(providers: Set<String>): Int
    @Query("SELECT * FROM track WHERE publishedAt > 1 AND available AND seriesId IN (SELECT id FROM series WHERE atHome) ORDER BY publishedAt DESC LIMIT :limit") abstract fun newestTracks(limit: Int): Flow<List<TrackEntity>>
    @Query("SELECT COUNT(*) FROM track") abstract suspend fun allTrackCount(): Int
    @Query("SELECT * FROM series WHERE id = :id") abstract suspend fun seriesNow(id: String): SeriesEntity?
    @Query("SELECT id FROM track WHERE seriesId = :seriesId") abstract suspend fun trackIds(seriesId: String): List<String>
    @Query("UPDATE series SET trackCount = :count, durationMs = :durationMs WHERE id = :id") abstract suspend fun setSize(id: String, count: Int, durationMs: Long)

    @Query("SELECT * FROM track WHERE searchKey LIKE :a ESCAPE '\\' OR searchKey LIKE :b ESCAPE '\\' ORDER BY seriesId, number LIMIT :limit") abstract suspend fun searchTracks(a: String, b: String, limit: Int): List<TrackEntity>
    @Query("SELECT * FROM series WHERE searchKey LIKE :a ESCAPE '\\' OR searchKey LIKE :b ESCAPE '\\' ORDER BY position LIMIT :limit") abstract suspend fun searchSeries(a: String, b: String, limit: Int): List<SeriesEntity>
    @Query("SELECT * FROM artist WHERE searchKey LIKE :a ESCAPE '\\' OR searchKey LIKE :b ESCAPE '\\' LIMIT :limit") abstract suspend fun searchArtists(a: String, b: String, limit: Int): List<ArtistEntity>

    @Query("SELECT * FROM transcript_line WHERE trackId = :trackId ORDER BY startMs") abstract suspend fun transcript(trackId: String): List<TranscriptEntity>
    @Upsert abstract suspend fun putTranscript(items: List<TranscriptEntity>)
    @Upsert abstract suspend fun putCategories(items: List<CategoryEntity>)
    @Upsert abstract suspend fun putArtists(items: List<ArtistEntity>)
    @Upsert abstract suspend fun putSeries(items: List<SeriesEntity>)
    @Upsert abstract suspend fun putTracks(items: List<TrackEntity>)
    /** The source's own order replaces the place a title got by leafing. */
    @Upsert abstract suspend fun setLinks(items: List<SeriesCategoryEntity>)
    @Query("DELETE FROM series_category WHERE categoryId IN (:shelves) AND seriesId IN (SELECT id FROM series WHERE NOT atHome)") abstract suspend fun dropOldPlaces(shelves: Set<String>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun putLinks(items: List<SeriesCategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addSeries(items: List<SeriesEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addArtists(items: List<ArtistEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addCategories(items: List<CategoryEntity>)
    @Query("DELETE FROM category") abstract suspend fun clearCategories()
    @Query("DELETE FROM series_category WHERE seriesId IN (:ids)") abstract suspend fun clearLinks(ids: List<String>)
    /** What stays on the home page may still have left a list, for example the new releases. */
    @Query("DELETE FROM series_category WHERE categoryId NOT IN (:keep) AND seriesId NOT IN (:stay) AND seriesId IN (SELECT id FROM series WHERE atHome AND providerId = :provider)") abstract suspend fun clearHomeLinks(provider: String, keep: Set<String>, stay: Set<String>)
    /** One song of each of the first albums in a category. Mixes and recorded radio shows of an hour are no songs. */
    @Query("SELECT t.* FROM track t JOIN series_category c ON c.seriesId = t.seriesId JOIN series s ON s.id = t.seriesId AND s.atHome WHERE c.categoryId = :categoryId AND t.kind = 'MUSIC' AND t.available AND t.durationMs <= 900000 AND t.number = (SELECT MIN(n.number) FROM track n WHERE n.seriesId = t.seriesId AND n.available AND n.durationMs <= 900000) ORDER BY c.place LIMIT :limit")
    abstract fun firstTracks(categoryId: String, limit: Int): Flow<List<TrackEntity>>
    @Query("UPDATE series SET atHome = 0 WHERE id IN (:ids)") abstract suspend fun leaveHome(ids: List<String>)
    @Query("SELECT id FROM series WHERE atHome AND providerId = :provider") abstract suspend fun homeIds(provider: String): List<String>
    @Query("SELECT DISTINCT c.seriesId FROM series_category c JOIN series s ON s.id = c.seriesId WHERE s.providerId = :provider AND c.categoryId IN (:categories)") abstract suspend fun idsIn(provider: String, categories: Set<String>): List<String>
    @Query("SELECT id, trackCount, durationMs FROM series WHERE trackCount > 0") abstract suspend fun sizes(): List<SeriesSize>
    @Query("SELECT DISTINCT providerId FROM series WHERE atHome") abstract suspend fun providersAtHome(): List<String>

    /** Series nobody needs any more: not on the home page, not saved, and without a track the listener liked, played, downloaded or put in a playlist. */
    @Query("DELETE FROM series WHERE NOT atHome AND id NOT IN (SELECT seriesId FROM saved_series) AND artistId NOT IN (SELECT artistId FROM followed_artist) AND id NOT IN (SELECT seriesId FROM track WHERE $IN_USE)") abstract suspend fun dropUnusedSeries()
    @Query("DELETE FROM track WHERE seriesId NOT IN (SELECT id FROM series) AND NOT ($IN_USE)") abstract suspend fun dropOrphanTracks()
    @Query("DELETE FROM series_category WHERE seriesId NOT IN (SELECT id FROM series)") abstract suspend fun dropOrphanLinks()
    @Query("DELETE FROM artist WHERE id NOT IN (SELECT artistId FROM series) AND id NOT IN (SELECT artistId FROM track) AND id NOT IN (SELECT artistId FROM followed_artist)") abstract suspend fun dropOrphanArtists()
    @Query("DELETE FROM transcript_line WHERE trackId NOT IN (SELECT id FROM track)") abstract suspend fun dropOrphanTranscripts()
    @Query("DELETE FROM track WHERE id IN (:ids) AND NOT ($IN_USE)") abstract suspend fun dropTracks(ids: List<String>)

    /**
     * Replaces the home page of the sources that answered, all or nothing. Sources that failed keep what they had, as do the series and
     * categories in [keep]; [active] lists all that are switched on, so content of the others disappears. Nothing is deleted here:
     * the listener may be looking at it. [tidy] does that at the next start.
     */
    @Transaction
    open suspend fun replaceHome(active: Set<String>, answered: Set<String>, keepSeries: Set<String>, keepCategories: Map<String, Set<String>>, categories: List<CategoryEntity>, artists: List<ArtistEntity>, series: List<SeriesEntity>, links: List<SeriesCategoryEntity>) {
        val keep = keepSeries + keepCategories.flatMap { (provider, c) -> idsIn(provider, c) }
        val gone = providersAtHome().filter { it !in active }
        val leaving = answered.flatMap { homeIds(it) }.filter { it !in keep } + gone.flatMap { homeIds(it) }
        leaving.chunked(500).forEach { clearLinks(it); leaveHome(it) }
        answered.forEach { p -> clearHomeLinks(p, keepCategories[p].orEmpty(), keepSeries) }
        if (answered.containsAll(active)) clearCategories()
        // Sources often don't tell the size of a series; what was counted when it was opened stays valid.
        val known = sizes().associateBy { it.id }
        putCategories(categories); putArtists(artists)
        putSeries(series.map { s -> known[s.id]?.takeIf { s.trackCount == 0 }?.let { s.copy(trackCount = it.trackCount, durationMs = if (s.durationMs > 0) s.durationMs else it.durationMs) } ?: s })
        setLinks(links)
    }
    @Query("SELECT artworkUrl FROM series WHERE id = :id AND artworkUrl IS NOT NULL UNION SELECT artworkUrl FROM track WHERE seriesId = :id AND artworkUrl IS NOT NULL") abstract suspend fun covers(id: String): List<String>
    @Query("DELETE FROM saved_series WHERE seriesId = :id") abstract suspend fun unsave(id: String)
    @Query("DELETE FROM series WHERE id = :id AND id NOT IN (SELECT seriesId FROM track)") abstract suspend fun dropEmptySeries(id: String)
    @Transaction open suspend fun forget(id: String): List<String> {
        val covers = covers(id)
        clearLinks(listOf(id)); leaveHome(listOf(id)); unsave(id) // the player owns the queue and has left the series out already
        trackIds(id).chunked(500).forEach { dropTracks(it) }
        dropEmptySeries(id); dropOrphanArtists(); dropOrphanTranscripts()
        return covers
    }
    @Transaction open suspend fun tidy() { dropOldPlaces(com.sonivo.core.model.CategoryIds.SHELVES); dropUnusedSeries(); dropOrphanTracks(); dropOrphanLinks(); dropOrphanArtists(); dropOrphanTranscripts() }

    @Transaction
    open suspend fun replaceTracks(seriesId: String, items: List<TrackEntity>) {
        if (seriesNow(seriesId) == null) return // removed while its tracks were loading
        val now = items.mapTo(HashSet()) { it.id }
        val old = trackIds(seriesId).filter { it !in now }
        putTracks(items)
        old.chunked(500).forEach { dropTracks(it) } // SQLite limits the number of bound values
        setSize(seriesId, items.size, items.sumOf { it.durationMs })
    }
}

data class SeriesSize(val id: String, val trackCount: Int, val durationMs: Long)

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
    @Query("DELETE FROM history") suspend fun clearPlayed()
    @Query("DELETE FROM queue_state") suspend fun clearQueueState()
    @Transaction suspend fun clearHistory() { clearPlayed(); clearQueue(); clearQueueState() }
    @Query("DELETE FROM liked") suspend fun unlikeAll()
    @Query("DELETE FROM saved_series") suspend fun unsaveAll()
    @Query("DELETE FROM followed_artist") suspend fun unfollowAll()
    @Query("DELETE FROM saved_video") suspend fun unsaveVideos()
    @Query("DELETE FROM playlist_track") suspend fun emptyPlaylists()
    @Query("DELETE FROM playlist") suspend fun deletePlaylists()
    @Transaction suspend fun clearCollected() { unlikeAll(); unsaveAll(); unfollowAll(); unsaveVideos(); emptyPlaylists(); deletePlaylists() }
    @Query("SELECT `query` FROM recent_search ORDER BY searchedAt DESC LIMIT 10") fun recentSearches(): Flow<List<String>>
    @Upsert suspend fun putSearch(e: RecentSearchEntity)
    @Query("DELETE FROM recent_search WHERE `query` = :query COLLATE NOCASE") suspend fun dropSearch(query: String)
    /** "Kabir" and "kabir" are the same search; the last spelling stays. */
    @Transaction suspend fun addSearch(e: RecentSearchEntity) { dropSearch(e.query); putSearch(e) }
    @Query("DELETE FROM recent_search") suspend fun clearRecentSearches()
    @Query("DELETE FROM video_page WHERE `key` LIKE 'search:%'") suspend fun clearVideoSearches()
    /** Stored answers of YouTube contain the search words too. */
    @Transaction suspend fun clearSearches() { clearRecentSearches(); clearVideoSearches() }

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
interface FeedDao {
    @Query("SELECT * FROM podcast_feed ORDER BY addedAt") fun feeds(): Flow<List<PodcastFeedEntity>>
    @Upsert suspend fun add(e: PodcastFeedEntity)
    @Query("DELETE FROM podcast_feed WHERE url = :url") suspend fun remove(url: String)
}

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

@Dao
interface ReportDao {
    @Query("SELECT * FROM source_report") fun all(): Flow<List<SourceReportEntity>>
    @Query("SELECT * FROM source_report WHERE providerId = :id") suspend fun of(id: String): SourceReportEntity?
    @Upsert suspend fun put(e: SourceReportEntity)
}
