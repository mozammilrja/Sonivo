package com.sonivo.data.repo

import com.sonivo.core.model.*
import com.sonivo.data.db.*
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class CatalogRepositoryImpl @Inject constructor(
    private val source: AudioCatalogProvider,
    private val dao: CatalogDao,
    private val settings: SettingsRepository,
) : CatalogRepository {
    override val provider get() = source.info
    override val sync = MutableStateFlow(SyncState())
    private val refreshLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The languages switched off under Appearance & Language are hidden everywhere the user browses. */
    private fun Flow<List<SeriesEntity>>.visible() = combine(settings.settings) { list, s -> list.filter { it.language.isVisible(s) }.map(SeriesEntity::toModel) }
    private fun ContentLanguage.isVisible(s: UserSettings) = when (this) {
        ContentLanguage.HINDI -> s.showHindi
        ContentLanguage.ENGLISH -> s.showEnglish
        ContentLanguage.NONE -> true
    }

    override fun categories() = dao.categories().map { l -> l.map { it.toModel() } }
    override fun category(id: String) = dao.category(id).map { it?.toModel() }
    override fun series() = dao.series().visible()
    override fun seriesInCategory(categoryId: String) = dao.seriesInCategory(categoryId).visible()
    override fun seriesById(id: String) = dao.seriesById(id).map { it?.toModel() }
    override fun tracks(seriesId: String) = dao.tracks(seriesId).map { l -> l.map { it.toModel() } }
    override fun artist(id: String) = dao.artist(id).map { it?.toModel() }
    override fun seriesByArtist(artistId: String) = dao.seriesByArtist(artistId).visible()
    override fun tracksOfKinds(kinds: Set<TrackKind>, limit: Int) = dao.tracksOfKinds(kinds, limit).map { l -> l.map { it.toModel() } }
    override suspend fun track(id: String) = tracksByIds(listOf(id)).firstOrNull()
    override suspend fun tracksByIds(ids: List<String>): List<AudioTrack> {
        // SQLite limits the number of bound values per statement.
        val found = ids.distinct().chunked(500).flatMap { dao.tracksByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { found[it]?.toModel() }
    }

    override suspend fun ensureTracks(seriesId: String): Result<Unit> = attempt {
        val have = dao.trackCount(seriesId)
        val expected = dao.expectedTracks(seriesId) ?: 0
        if (have == 0 || have < expected) storeTracks(seriesId)
    }

    private suspend fun storeTracks(seriesId: String) {
        val tracks = source.getTracks(seriesId)
        dao.putTracks(tracks.map { it.toEntity() })
        if (tracks.isNotEmpty()) dao.dropTracksExcept(seriesId, tracks.map { it.id })
    }

    /** Runs to its end even when the screen that asked for it is closed: the first sync starts on the splash screen. */
    override suspend fun refresh(): Result<Unit> = scope.async { runRefresh() }.await()

    private suspend fun runRefresh(): Result<Unit> = refreshLock.withLock {
        sync.value = SyncState(running = true)
        val result = attempt {
            val categories = source.getCategories()
            val artists = source.getArtists()
            val series = LinkedHashMap<String, AudioSeries>()
            var page = 0
            do {
                val p = source.getSeriesPage(page++)
                p.items.forEach { series[it.id] = it }
                sync.value = SyncState(true, series.size, maxOf(p.total, series.size))
            } while (p.hasMore && page < 1_000) // a page may be empty while another part of the catalog continues
            if (series.isEmpty()) throw CatalogException("The catalog is empty")
            dao.replaceCatalog(
                categories.mapIndexed { i, c -> c.toEntity(i) }, artists.map { it.toEntity() },
                series.values.mapIndexed { i, s -> s.toEntity(i) },
                series.values.flatMap { s -> s.categoryIds.map { SeriesCategoryEntity(s.id, it) } },
            )
            settings.update { it.copy(lastSyncAt = System.currentTimeMillis()) }
        }
        sync.value = SyncState(false, sync.value.done, sync.value.total, result.exceptionOrNull()?.let(::describe))
        result
    }

    override suspend fun isEmpty() = dao.seriesCount() == 0

    override suspend fun search(query: String, limit: Int): Result<SearchResults> {
        val local = searchLocal(query, limit)
        val remote = attempt { source.search(query) }
        remote.getOrNull()?.let { found -> if (found.isNotEmpty()) dao.putTracks(found.map { it.toEntity() }) }
        val tracks = (local.tracks + remote.getOrDefault(emptyList())).distinctBy { it.id }.take(limit)
        val merged = local.copy(tracks = tracks)
        // Stored matches are still useful when the network fails; only report the failure if there is nothing to show.
        return if (merged.isEmpty && remote.isFailure) Result.failure(remote.exceptionOrNull()!!) else Result.success(merged)
    }

    override suspend fun suggestions(query: String) = searchLocal(query, 3)

    private suspend fun searchLocal(query: String, limit: Int): SearchResults {
        val raw = query.trim().lowercase()
        if (raw.isEmpty()) return SearchResults(emptyList(), emptyList(), emptyList())
        val a = like(raw)
        val folded = SearchText.fold(raw)
        val b = if (folded.isEmpty()) a else like(folded)
        val s = settings.settings.first()
        return SearchResults(
            dao.searchTracks(a, b, limit).filter { it.language.isVisible(s) }.map { it.toModel() },
            dao.searchSeries(a, b, 20).filter { it.language.isVisible(s) }.map { it.toModel() },
            dao.searchArtists(a, b, 10).map { it.toModel() },
        )
    }

    private fun like(s: String) = "%" + s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    override suspend fun related(track: AudioTrack): SearchResults {
        val current = dao.seriesById(track.seriesId).first()
        val others = series().first().filter { it.id != track.seriesId }
            .sortedByDescending { (if (it.language == track.language) 2 else 0) + (if (it.kind == current?.kind) 2 else 0) + (if (it.artistId == track.artistId) 1 else 0) }
        val tracks = tracksOfKinds(setOf(track.kind), 40).first().filter { it.seriesId != track.seriesId }.distinctBy { it.seriesId }.take(10)
        return SearchResults(tracks, others.take(8), emptyList())
    }

    override suspend fun transcript(trackId: String): List<TranscriptLine> {
        dao.transcript(trackId).let { stored -> if (stored.isNotEmpty()) return stored.map { TranscriptLine(it.startMs, it.text) } }
        val lines = attempt { source.getTranscript(trackId) }.getOrDefault(emptyList())
        if (lines.isNotEmpty()) dao.putTranscript(lines.map { TranscriptEntity(trackId, it.startMs, it.text) })
        return lines
    }
    override suspend fun stream(trackId: String) = source.getStreamUrl(trackId)

    companion object {
        fun describe(e: Throwable) = when (e) {
            is IOException -> "Couldn't reach the catalog. Check your connection."
            is CatalogException -> e.message ?: "Catalog error"
            else -> "Something went wrong while loading the catalog."
        }
        /** `runCatching` that lets coroutine cancellation through. */
        suspend fun <T> attempt(block: suspend () -> T): Result<T> = try { Result.success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
}
