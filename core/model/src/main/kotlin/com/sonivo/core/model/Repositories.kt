package com.sonivo.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class SyncState(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val error: String? = null)

data class SearchResults(val tracks: List<AudioTrack>, val series: List<AudioSeries>, val artists: List<Artist>) {
    val isEmpty get() = tracks.isEmpty() && series.isEmpty() && artists.isEmpty()
}

/** Browsing: what the enabled sources offer, read from the local copy. */
interface AudioCatalogueRepository {
    val sync: StateFlow<SyncState>
    /** Every source of this build with its real state. */
    val sources: Flow<List<ProviderState>>
    fun categories(): Flow<List<AudioCategory>>
    fun category(id: String): Flow<AudioCategory?>
    fun series(): Flow<List<AudioSeries>>
    fun seriesInCategory(categoryId: String): Flow<List<AudioSeries>>
    /** What the sources put into this category for the home page. */
    fun homeShelf(categoryId: String): Flow<List<AudioSeries>>
    fun seriesById(id: String): Flow<AudioSeries?>
    fun tracks(seriesId: String): Flow<List<AudioTrack>>
    fun artist(id: String): Flow<Artist?>
    fun seriesByArtist(artistId: String): Flow<List<AudioSeries>>
    fun tracksOfKinds(kinds: Set<TrackKind>, limit: Int): Flow<List<AudioTrack>>
    /** Podcast episodes, newest first. */
    fun newEpisodes(limit: Int): Flow<List<AudioTrack>>
    /** One song from each of the first albums in a category, as far as their tracks are known. */
    fun firstTracks(categoryId: String, limit: Int): Flow<List<AudioTrack>>
    /** Loads the tracks of a series from its source when they aren't stored yet or may have changed. */
    suspend fun ensureTracks(seriesId: String): Result<Unit>
    /** Fetches another page of a category. Returns whether there may be more. */
    suspend fun loadMore(categoryId: String, page: Int): Result<CategoryPage>
    suspend fun refresh(): Result<Unit>
    /** Asks the sources only when the stored answer is older than [maxAgeMs]; much sooner when one of them failed last time. Returns whether it asked. */
    suspend fun refreshIfOlder(maxAgeMs: Long): Boolean
    suspend fun isEmpty(): Boolean
    /** Deletes titles that are neither on the home page nor needed by the library. Only for the start of the app. */
    suspend fun tidy()
    /** Deletes a removed series. Tracks the listener liked, played, downloaded or put in a playlist stay. Returns the addresses of its covers. */
    suspend fun forget(seriesId: String): List<String>
    /** Forgets the catalog; the library stays. */
    suspend fun clearMetadata()
}

interface AudioSearchRepository {
    suspend fun search(request: SearchRequest, provider: String? = null): SearchOutcome
    suspend fun search(query: String, limit: Int): Result<SearchResults>
    suspend fun suggestions(query: String): SearchResults
    suspend fun related(track: AudioTrack): SearchResults
}

interface AudioStreamRepository {
    suspend fun stream(trackId: String): StreamResult
}

interface AudioMetadataRepository {
    suspend fun track(id: String): AudioTrack?
    suspend fun tracksByIds(ids: List<String>): List<AudioTrack>
    suspend fun transcript(trackId: String): List<TranscriptLine>
    fun providerInfo(id: String): ProviderInfo?
}

/** [incomplete]: one of several sources did not answer. */
data class CategoryPage(val hasMore: Boolean, val incomplete: Boolean = false)

interface CatalogRepository : AudioCatalogueRepository, AudioSearchRepository, AudioStreamRepository, AudioMetadataRepository

data class PodcastFeed(val url: String, val title: String, val addedAt: Long)

/** The feeds the listener added. */
interface FeedStore {
    fun feeds(): Flow<List<PodcastFeed>>
    suspend fun add(feed: PodcastFeed)
    suspend fun remove(url: String)
}

/** Adding and removing podcast feeds. */
interface PodcastSubscriptions {
    /** Checks the feed first. Returns the id of its series. */
    suspend fun add(address: String): String
    /** Returns the id of its series. */
    suspend fun remove(url: String): String
}

/** What is needed to continue where the listener stopped. */
interface PlaybackRepository {
    suspend fun recordProgress(trackId: String, positionMs: Long, durationMs: Long)
    suspend fun resumePosition(trackId: String): Long
    /** [queueChanged] = false only updates position, index and modes. */
    suspend fun savePlayback(snapshot: PlaybackSnapshot, queueChanged: Boolean = true)
    suspend fun loadPlayback(): PlaybackSnapshot?
}

interface LibraryRepository : PlaybackRepository {
    fun liked(): Flow<List<AudioTrack>>
    fun isLiked(trackId: String): Flow<Boolean>
    suspend fun setLiked(trackId: String, liked: Boolean)
    fun savedSeries(): Flow<List<AudioSeries>>
    fun isSeriesSaved(seriesId: String): Flow<Boolean>
    suspend fun setSeriesSaved(seriesId: String, saved: Boolean)
    fun followedArtists(): Flow<List<Artist>>
    fun isFollowed(artistId: String): Flow<Boolean>
    suspend fun setFollowed(artistId: String, followed: Boolean)
    fun history(limit: Int = 200): Flow<List<HistoryItem>>
    /** Also the queue and the place in it. */
    suspend fun clearHistory()
    /** Likes, saved titles and videos, followed artists and playlists: all or nothing. */
    suspend fun clearCollected()
    fun recentSearches(): Flow<List<String>>
    suspend fun addSearch(query: String)
    suspend fun clearSearches()
}

interface PlaylistRepository {
    fun playlists(): Flow<List<Playlist>>
    fun playlist(id: Long): Flow<Playlist?>
    fun tracks(id: Long): Flow<List<AudioTrack>>
    fun playlistsContaining(trackId: String): Flow<Set<Long>>
    suspend fun create(name: String): Long
    suspend fun rename(id: Long, name: String)
    suspend fun delete(id: Long)
    suspend fun addTrack(id: Long, trackId: String)
    suspend fun removeTrack(id: Long, trackId: String)
    /** Replaces the contents, in this order. */
    suspend fun setTracks(id: Long, trackIds: List<String>)
}

interface DownloadRepository {
    fun downloads(): Flow<List<DownloadItem>>
    fun status(trackId: String): Flow<DownloadItem?>
    suspend fun enqueue(trackIds: List<String>)
    suspend fun pause(trackId: String)
    suspend fun resume(trackId: String)
    suspend fun pauseAll()
    suspend fun resumeAll()
    suspend fun retryFailed()
    /** Cancels a running download or deletes a finished one, including its file. */
    suspend fun remove(trackId: String)
    suspend fun removeAll()
    suspend fun localPath(trackId: String): String?
    suspend fun freeBytes(): Long
    /** Forgets finished downloads whose file is gone, as after restoring a backup on a new phone. */
    suspend fun forgetMissing()
}

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun update(transform: (UserSettings) -> UserSettings)
}

interface Connectivity {
    val online: StateFlow<Boolean>
    /** Changes whenever the phone joins another network, or the same one again; null without one. */
    val network: StateFlow<Long?>
}
