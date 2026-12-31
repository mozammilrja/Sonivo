package com.sonivo.data.repo

import com.sonivo.core.model.*
import com.sonivo.data.db.*
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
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

/** Screens read the local copy; the sources behind [manager] fill it. */
@Singleton
class CatalogRepositoryImpl @Inject constructor(private val manager: ProviderManager, private val dao: CatalogDao, private val settings: SettingsRepository) : CatalogRepository {
    override val sync = MutableStateFlow(SyncState())
    override val sources = manager.states
    private val refreshLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Languages and sources that are switched off are hidden everywhere the listener browses. */
    private fun visible(provider: String, language: ContentLanguage, s: UserSettings) = manager.isEnabled(provider, s.providerChoices) && when (language) {
        ContentLanguage.HINDI -> s.showHindi
        ContentLanguage.ENGLISH -> s.showEnglish
        else -> true
    }
    private fun Flow<List<SeriesEntity>>.visible() = combine(settings.settings) { list, s -> list.filter { visible(it.providerId, it.language, s) }.map(SeriesEntity::toModel) }

    override fun categories() = dao.categories().map { l -> l.map { it.toModel() } }
    override fun category(id: String) = dao.category(id).map { it?.toModel() }
    override fun series() = dao.series().visible()
    override fun seriesInCategory(categoryId: String) = dao.seriesInCategory(categoryId).visible()
    override fun homeShelf(categoryId: String) = dao.homeShelf(categoryId).visible()
    override fun seriesById(id: String) = dao.seriesById(id).map { it?.toModel() }
    override fun tracks(seriesId: String) = dao.tracks(seriesId).map { l -> l.map { it.toModel() } }
    override fun artist(id: String) = dao.artist(id).map { it?.toModel() }
    override fun seriesByArtist(artistId: String) = dao.seriesByArtist(artistId).visible()
    override fun tracksOfKinds(kinds: Set<TrackKind>, limit: Int) = dao.tracksOfKinds(kinds, limit * 3).combine(settings.settings) { l, s -> l.filter { visible(it.providerId, it.language, s) }.take(limit).map { it.toModel() } }
    override fun firstTracks(categoryId: String, limit: Int) = dao.firstTracks(categoryId, limit * 2).combine(settings.settings) { l, s -> l.filter { visible(it.providerId, it.language, s) }.take(limit).map { it.toModel() } }
    override fun newEpisodes(limit: Int) = dao.newestTracks(limit * 3).combine(settings.settings) { l, s -> l.filter { visible(it.providerId, it.language, s) }.take(limit).map { it.toModel() } }
    override suspend fun track(id: String) = tracksByIds(listOf(id)).firstOrNull()
    override suspend fun tracksByIds(ids: List<String>): List<AudioTrack> {
        // SQLite limits the number of bound values per statement.
        val found = ids.distinct().chunked(500).flatMap { dao.tracksByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { found[it]?.toModel() }
    }
    override fun providerInfo(id: String) = manager.info(id)

    override suspend fun ensureTracks(seriesId: String): Result<Unit> = attempt {
        var series = dao.seriesNow(seriesId)
        // Found by searching: only the track was stored so far.
        if (series == null) manager.series(seriesId)?.let { remember(listOf(it)); series = dao.seriesNow(seriesId) }
        val have = dao.trackCount(seriesId)
        // New podcast episodes appear any time. An unknown size means that maybe only a search result is stored.
        val complete = have > 0 && series != null && series!!.trackCount in 1..have && series!!.kind != SeriesKind.PODCAST
        if (complete) return@attempt
        try { dao.replaceTracks(seriesId, manager.tracks(seriesId).map { it.toEntity() }) } catch (e: IOException) { if (have == 0) throw e } catch (e: CatalogException) { if (have == 0) throw e }
    }

    /** Keeps found series for their pages without putting them on the home page. */
    private suspend fun remember(found: List<AudioSeries>, position: Int = 1_000_000) {
        dao.addSeries(found.mapIndexed { i, s -> s.toEntity(position + i, atHome = false) })
        dao.addArtists(artistsOf(found))
    }

    private fun artistsOf(series: List<AudioSeries>) = series.distinctBy { it.artistId }.map { s ->
        Artist(s.artistId, s.artistName, when (s.kind) { SeriesKind.AUDIOBOOK -> "Author"; SeriesKind.PODCAST -> "Publisher"; SeriesKind.STATION -> "Radio"; SeriesKind.SERIES -> "Speaker"; else -> "Artist" }, s.artworkUrl).toEntity()
    }

    override suspend fun loadMore(categoryId: String, page: Int): Result<CategoryPage> = attempt {
        val p = manager.browse(categoryId, page)
        remember(p.series, 1_000_000 + page * 1_000)
        dao.putLinks(p.series.mapIndexed { i, s -> SeriesCategoryEntity(s.id, categoryId, 1_000_000 + page * 1_000 + i) })
        CategoryPage(p.hasMore, p.incomplete)
    }

    /** Runs to its end even when the screen that asked for it is closed: the first sync starts on the splash screen. */
    override suspend fun refresh(): Result<Unit> = scope.async { runRefresh() }.await()

    /** Refreshes in a row in which a source or a part was missing; null before the first one since the app was started. */
    @Volatile private var troubles: Int? = null
    @Volatile private var triedAt = 0L
    internal var clock: () -> Long = System::currentTimeMillis
    override suspend fun refreshIfOlder(maxAgeMs: Long): Boolean {
        if (sync.value.running) return false
        val now = clock()
        // Also a failed attempt counts, otherwise a source in trouble would be asked again and again.
        val age = now - maxOf(settings.settings.first().lastSyncAt, triedAt)
        val wait = when (val n = troubles) { null -> minOf(maxAgeMs, FIRST_MS); 0 -> maxAgeMs; else -> minOf(maxAgeMs, RETRY_MS shl (n - 1).coerceAtMost(6)) }
        // A negative age means that the clock was set back.
        if (age in 0 until wait) return false
        refresh(); return true
    }

    private suspend fun runRefresh(): Result<Unit> = refreshLock.withLock {
        sync.value = SyncState(running = true)
        var whole = false
        val result = attempt {
            val enabled = manager.enabled()
            if (enabled.isEmpty()) { dao.replaceHome(emptySet(), emptySet(), emptySet(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyList()); throw CatalogException("No audio source is connected.") }
            val loaded = AtomicInteger()
            val answers = manager.home { n -> loaded.addAndGet(n).let { sync.value = SyncState(true, it, it) } }
            val parts = answers.mapNotNull { it.getOrNull() }
            whole = parts.size == answers.size && parts.all { it.missing == 0 }
            if (parts.isEmpty()) throw answers.first().exceptionOrNull()!!
            // Series of all sources take turns, so none fills the home page alone.
            val series = ProviderManager.interleave(parts.map { it.series })
            val named = parts.flatMap { it.artists }.map { it.toEntity() }
            dao.replaceHome(
                enabled.map { it.info.id }.toSet(), parts.map { it.provider.id }.toSet(), parts.flatMap { it.keepSeries }.toSet(), parts.associate { it.provider.id to it.keepCategories }, parts.flatMap { it.categories }.distinctBy { it.id }.mapIndexed { i, c -> c.toEntity(i) },
                (named + artistsOf(series)).distinctBy { it.id }, series.mapIndexed { i, s -> s.toEntity(i) }, links(series, parts.flatMap { it.places.entries }),
            )
            // Every podcast host was unreachable, for example: that was no successful sync.
            if (series.isEmpty() && parts.any { it.keepSeries.isNotEmpty() || it.keepCategories.isNotEmpty() }) throw IOException("No source delivered anything")
            settings.update { it.copy(lastSyncAt = clock()) }
            // Nothing to show although a source failed: that failure is the reason, not an empty catalog.
            if (dao.seriesCount(enabled.map { it.info.id }.toSet()) == 0) answers.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        }
        triedAt = clock(); troubles = if (whole && result.isSuccess) 0 else (troubles ?: 0) + 1
        sync.value = SyncState(false, sync.value.done, sync.value.total, result.exceptionOrNull()?.let(::describe))
        result
    }

    /** New releases of all sources are sorted by date; charts keep the places their source gave them. */
    private fun links(series: List<AudioSeries>, places: List<Map.Entry<String, Map<String, Int>>>): List<SeriesCategoryEntity> {
        val chart = places.groupBy({ it.key }, { it.value })
        val newest = series.filter { CategoryIds.NEW in it.categoryIds }.sortedByDescending { it.publishedAt }.withIndex().associate { (i, s) -> s.id to i }
        return series.flatMapIndexed { i, s -> s.categoryIds.distinct().map { c -> SeriesCategoryEntity(s.id, c, if (c == CategoryIds.NEW) newest.getValue(s.id) else chart[c]?.firstNotNullOfOrNull { it[s.id] } ?: i) } }
    }

    override suspend fun isEmpty() = dao.seriesCount(manager.enabled().map { it.info.id }.toSet()) == 0
    override suspend fun tidy() = dao.tidy()
    override suspend fun forget(seriesId: String) = dao.forget(seriesId)
    override suspend fun clearMetadata() = refreshLock.withLock { dao.replaceHome(emptySet(), emptySet(), emptySet(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyList()); dao.tidy(); settings.update { it.copy(lastSyncAt = 0) }; Unit }

    override suspend fun search(request: SearchRequest, provider: String?): SearchOutcome {
        val s = settings.settings.first()
        fun fits(id: String, language: ContentLanguage, type: AudioType) = visible(id, language, s) && (provider == null || provider == id) && (request.language == null || language == request.language) && (request.type == AudioType.ALL || type == request.type)
        val known = if (request.page > 0) NOTHING else local(request.query, 500)
        val remote = manager.search(request, provider)
        dao.putTracks(remote.results.tracks.map { it.toEntity() })
        remember(remote.results.series)
        dao.addArtists(remote.results.tracks.distinctBy { it.artistId }.map { Artist(it.artistId, it.artistName, when (it.kind) { TrackKind.RADIO -> "Radio"; TrackKind.DISCOURSE -> "Speaker"; else -> "Artist" }, it.artworkUrl).toEntity() })
        val series = (known.series + remote.results.series).distinctBy { it.id }.filter { fits(it.providerId, it.language, typeOf(it.kind)) }
        // Stored titles are limited, so a long podcast can't push out what the sources found.
        val tracks = (known.tracks.filter { fits(it.providerId, it.language, typeOf(it.kind)) }.take(60) + remote.results.tracks.filter { fits(it.providerId, it.language, typeOf(it.kind)) }).distinctBy { it.id }
        return remote.copy(results = SearchResults(tracks, series, if (request.page == 0 && request.type == AudioType.ALL) people(request.query, known.artists.filter { provider == null || ProviderIds.provider(it.id) == provider }, series, tracks) else emptyList()))
    }

    /** Sources rarely list people, but every title names one: those whose name fits the words. */
    private fun people(query: String, known: List<Artist>, series: List<AudioSeries>, tracks: List<AudioTrack>): List<Artist> {
        val words = SearchText.fold(query).split(' ').filter { it.isNotEmpty() }
        val found = artistsOf(series).map { it.toModel() } + tracks.filter { it.kind == TrackKind.MUSIC }.map { Artist(it.artistId, it.artistName, "Artist", it.artworkUrl) }
        return (known + found.filter { a -> SearchText.key(a.name).let { k -> words.isNotEmpty() && words.all { it in k } } }).distinctBy { it.id }.take(20)
    }

    override suspend fun search(query: String, limit: Int): Result<SearchResults> = attempt {
        val o = search(SearchRequest(query))
        // Stored matches are still useful when the network fails; only report the failure if there is nothing to show.
        if (o.results.isEmpty && o.failures.isNotEmpty()) throw IOException(o.failures.joinToString { it.name })
        o.results.copy(tracks = o.results.tracks.take(limit))
    }

    override suspend fun suggestions(query: String): SearchResults {
        val s = settings.settings.first()
        return local(query, 12).let { r -> SearchResults(r.tracks.filter { visible(it.providerId, it.language, s) }.take(3), r.series.filter { visible(it.providerId, it.language, s) }.take(5), r.artists.take(3)) }
    }

    private suspend fun local(query: String, limit: Int): SearchResults {
        val raw = query.trim().lowercase()
        if (raw.isEmpty()) return NOTHING
        val a = like(raw)
        val folded = SearchText.fold(raw)
        val b = if (folded.isEmpty()) a else like(folded)
        return SearchResults(dao.searchTracks(a, b, limit).map { it.toModel() }, dao.searchSeries(a, b, 30).map { it.toModel() }, dao.searchArtists(a, b, 10).map { it.toModel() })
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
        val lines = attempt { manager.transcript(trackId) }.getOrDefault(emptyList())
        if (lines.isNotEmpty()) dao.putTranscript(lines.map { TranscriptEntity(trackId, it.startMs, it.text) })
        return lines
    }
    override suspend fun stream(trackId: String) = manager.resolve(trackId)

    companion object {
        /** Doubled each time, so a podcast that is gone for good doesn't keep all sources busy. */
        private const val RETRY_MS = 10 * 60_000L
        private const val FIRST_MS = 3_600_000L
        private val NOTHING = SearchResults(emptyList(), emptyList(), emptyList())
        fun typeOf(k: SeriesKind) = when (k) { SeriesKind.STATION -> AudioType.RADIO; SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST -> AudioType.SPOKEN; else -> AudioType.MUSIC }
        fun typeOf(k: TrackKind) = when (k) { TrackKind.RADIO -> AudioType.RADIO; TrackKind.DISCOURSE -> AudioType.SPOKEN; else -> AudioType.MUSIC }
        fun describe(e: Throwable) = when (e) {
            is IOException -> "Couldn't reach the audio sources. Check your connection."
            is CatalogException -> e.message ?: "Catalogue error"
            else -> "Something went wrong while loading the catalogue."
        }
        /** `runCatching` that lets coroutine cancellation through. */
        suspend fun <T> attempt(block: suspend () -> T): Result<T> = try { Result.success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
    }
}
