package com.sonivo.data.repo

import com.sonivo.core.model.*
import com.sonivo.data.db.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock

private val now get() = System.currentTimeMillis()
private const val PASSING_MS = 5_000L

@Singleton
class LibraryRepositoryImpl @Inject constructor(private val dao: LibraryDao) : LibraryRepository {
    override fun liked() = dao.liked().map { l -> l.map { it.toModel() } }
    override fun isLiked(trackId: String) = dao.isLiked(trackId)
    override suspend fun setLiked(trackId: String, liked: Boolean) = if (liked) dao.like(LikedEntity(trackId, now)) else dao.unlike(trackId)
    override fun savedSeries() = dao.savedSeries().map { l -> l.map { it.toModel() } }
    override fun isSeriesSaved(seriesId: String) = dao.isSaved(seriesId)
    override suspend fun setSeriesSaved(seriesId: String, saved: Boolean) = if (saved) dao.save(SavedSeriesEntity(seriesId, now)) else dao.unsave(seriesId)
    override fun followedArtists() = dao.followed().map { l -> l.map { it.toModel() } }
    override fun isFollowed(artistId: String) = dao.isFollowed(artistId)
    override suspend fun setFollowed(artistId: String, followed: Boolean) = if (followed) dao.follow(FollowedArtistEntity(artistId, now)) else dao.unfollow(artistId)
    override fun history(limit: Int) = dao.history(limit).map { l -> l.map { it.toModel() } }
    override suspend fun recordProgress(trackId: String, positionMs: Long, durationMs: Long) {
        // Merely passing a track must not erase how far it was heard before.
        val before = if (positionMs < PASSING_MS && (durationMs <= 0 || positionMs < durationMs)) dao.historyOf(trackId) else null
        dao.putHistory(before?.copy(playedAt = now) ?: HistoryEntity(trackId, now, positionMs, PlaybackRules.isCompleted(positionMs, durationMs)))
    }
    override suspend fun resumePosition(trackId: String) = dao.historyOf(trackId)?.takeIf { !it.completed }?.positionMs ?: 0
    override suspend fun clearHistory() = dao.clearHistory()
    override suspend fun clearCollected() = dao.clearCollected()
    override fun recentSearches() = dao.recentSearches()
    override suspend fun addSearch(query: String) { query.trim().takeIf { it.isNotEmpty() }?.let { dao.addSearch(RecentSearchEntity(it, now)) } }
    override suspend fun clearSearches() = dao.clearSearches()
    override suspend fun savePlayback(snapshot: PlaybackSnapshot, queueChanged: Boolean) {
        val state = QueueStateEntity(0, snapshot.index, snapshot.positionMs, snapshot.contextTitle, snapshot.shuffle, snapshot.repeat)
        if (queueChanged) dao.replaceQueue(snapshot.trackIds.mapIndexed(::QueueItemEntity), state) else dao.putQueueState(state)
    }
    override suspend fun loadPlayback(): PlaybackSnapshot? {
        val state = dao.queueState() ?: return null
        val ids = dao.queue().map { it.trackId }
        return if (ids.isEmpty()) null else PlaybackSnapshot(ids, state.currentIndex.coerceIn(ids.indices), state.positionMs, state.contextTitle, state.shuffle, state.repeat)
    }
}

@Singleton
class FeedStoreImpl @Inject constructor(private val dao: FeedDao) : FeedStore {
    override fun feeds() = dao.feeds().map { l -> l.map { PodcastFeed(it.url, it.title, it.addedAt) } }
    override suspend fun add(feed: PodcastFeed) = dao.add(PodcastFeedEntity(feed.url, feed.title, feed.addedAt))
    override suspend fun remove(url: String) = dao.remove(url)
}

@Singleton
class PlaylistRepositoryImpl @Inject constructor(private val dao: PlaylistDao) : PlaylistRepository {
    override fun playlists() = dao.playlists().map { l -> l.map { it.toModel() } }
    override fun playlist(id: Long) = dao.playlist(id).map { it?.toModel() }
    override fun tracks(id: Long) = dao.tracks(id).map { l -> l.map { it.toModel() } }
    override fun playlistsContaining(trackId: String) = dao.containing(trackId).map { it.toSet() }
    override suspend fun create(name: String) = dao.create(PlaylistEntity(name = clean(name), createdAt = now))
    override suspend fun rename(id: Long, name: String) = dao.rename(id, clean(name))
    override suspend fun delete(id: Long) = dao.delete(id)
    override suspend fun addTrack(id: Long, trackId: String) = dao.append(id, trackId)
    override suspend fun removeTrack(id: Long, trackId: String) = dao.remove(id, trackId)
    override suspend fun setTracks(id: Long, trackIds: List<String>) = dao.replace(id, trackIds)
    private fun clean(name: String) = name.trim().take(80).ifEmpty { "My playlist" }
}

@Singleton
class SourceReportsImpl @Inject constructor(private val dao: ReportDao) : SourceReports {
    private val lock = kotlinx.coroutines.sync.Mutex()
    private fun SourceReportEntity.model() = ProviderReport(lastAnswerAt, lastSuccessAt, lastError, lastErrorAt, titles)
    override val all = dao.all().map { l -> l.associate { it.providerId to it.model() } }
    override suspend fun note(providerId: String, change: (ProviderReport) -> ProviderReport) = lock.withLock { change(dao.of(providerId)?.model() ?: ProviderReport()).let { dao.put(SourceReportEntity(providerId, it.lastAnswerAt, it.lastSuccessAt, it.lastError, it.lastErrorAt, it.titles)) } }
}
