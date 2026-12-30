package com.sonivo.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class SyncState(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val error: String? = null)

data class SearchResults(val tracks: List<AudioTrack>, val series: List<AudioSeries>, val artists: List<Artist>) {
    val isEmpty get() = tracks.isEmpty() && series.isEmpty() && artists.isEmpty()
}

interface CatalogRepository {
    val provider: ProviderInfo
    val sync: StateFlow<SyncState>
    fun categories(): Flow<List<AudioCategory>>
    fun category(id: String): Flow<AudioCategory?>
    fun series(): Flow<List<AudioSeries>>
    fun seriesInCategory(categoryId: String): Flow<List<AudioSeries>>
    fun seriesById(id: String): Flow<AudioSeries?>
    fun tracks(seriesId: String): Flow<List<AudioTrack>>
    fun artist(id: String): Flow<Artist?>
    fun seriesByArtist(artistId: String): Flow<List<AudioSeries>>
    fun tracksOfKinds(kinds: Set<TrackKind>, limit: Int): Flow<List<AudioTrack>>
    suspend fun track(id: String): AudioTrack?
    suspend fun tracksByIds(ids: List<String>): List<AudioTrack>
    /** Loads the tracks of a series from the provider when they aren't stored yet. */
    suspend fun ensureTracks(seriesId: String): Result<Unit>
    suspend fun refresh(): Result<Unit>
    suspend fun isEmpty(): Boolean
    suspend fun search(query: String, limit: Int): Result<SearchResults>
    suspend fun suggestions(query: String): SearchResults
    suspend fun related(track: AudioTrack): SearchResults
    suspend fun transcript(trackId: String): List<TranscriptLine>
    suspend fun stream(trackId: String): StreamResult
}

interface LibraryRepository {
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
    suspend fun recordProgress(trackId: String, positionMs: Long, durationMs: Long)
    suspend fun resumePosition(trackId: String): Long
    suspend fun clearHistory()
    fun recentSearches(): Flow<List<String>>
    suspend fun addSearch(query: String)
    suspend fun clearSearches()
    /** [queueChanged] = false only updates position, index and modes. */
    suspend fun savePlayback(snapshot: PlaybackSnapshot, queueChanged: Boolean = true)
    suspend fun loadPlayback(): PlaybackSnapshot?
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
}
