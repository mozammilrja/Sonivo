package com.sonivo.data.repo

import com.sonivo.core.model.*
import com.sonivo.data.db.*
import com.sonivo.data.repo.CatalogRepositoryImpl.Companion.attempt
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps YouTube's answers for hours, so that opening the app or changing a filter costs nothing, and deletes them after 30 days at the
 * latest. Each list is fetched once even when several screens ask for it at the same moment.
 */
@Singleton
class VideoRepositoryImpl(private val source: VideoSource, private val dao: VideoDao, private val settings: SettingsRepository, private val country: () -> String, private val clock: () -> Long, private val reports: SourceReports = MemoryReports()) : VideoRepository {
    @Inject constructor(source: VideoSource, dao: VideoDao, settings: SettingsRepository, reports: SourceReports) : this(source, dao, settings, { Locale.getDefault().country }, System::currentTimeMillis, reports)

    override val region get() = country().uppercase(Locale.ROOT).takeIf { it.length == 2 } ?: "IN"
    override val topics get() = source.topics
    override fun query(section: HomeSectionType) = source.query(section)
    override val access = settings.settings.map { s ->
        when {
            source.access != ProviderAccess.Ready -> if ((source.access as? ProviderAccess.Blocked)?.need == Need.API_KEY) VideoAccess.NO_KEY else VideoAccess.MISSING
            s.providerChoices[ID] == false -> VideoAccess.OFF
            s.youTubeAgreedAt == 0L -> VideoAccess.ASK
            else -> VideoAccess.ON
        }
    }
    override suspend fun agree() = settings.update { it.copy(youTubeAgreedAt = clock(), providerChoices = it.providerChoices + (ID to true)) }
    override suspend fun switchOff() { settings.update { it.copy(youTubeAgreedAt = 0, providerChoices = it.providerChoices + (ID to false)) }; lists.clear(); dao.drop(Long.MAX_VALUE, Long.MAX_VALUE) }

    /** Notes what YouTube answered, for the diagnostics page: kind of failure and number of results, never words or addresses. */
    private suspend fun <T> asked(load: suspend () -> T): T {
        val r = try { Result.success(load()) } catch (e: CatalogException) { Result.failure(e) }
        val now = clock()
        val n = when (val x = r.getOrNull()) { is VideoPage -> x.videos.size; is List<*> -> x.size; else -> null }
        reports.note(ID) { if (r.isSuccess) it.copy(lastAnswerAt = now, lastSuccessAt = now, titles = n ?: it.titles) else it.copy(lastAnswerAt = now, lastErrorAt = now, lastError = SourceReports.reason(r.exceptionOrNull())) }
        return r.getOrThrow()
    }

    private val locks = ConcurrentHashMap<String, Mutex>()
    private suspend fun allowed() = when (access.first()) { VideoAccess.ON -> Unit; VideoAccess.MISSING, VideoAccess.NO_KEY -> throw VideoException(VideoProblem.NOT_CONFIGURED); else -> throw VideoException(VideoProblem.OFF) }

    /**
     * The stored answer while it is younger than [maxAge], otherwise a new one. When that fails, an older answer is better than none.
     * [refresh] asks again, but not within the first minutes: that would only burn the daily budget all listeners share.
     */
    private suspend fun <T> cached(key: String, maxAge: Long, refresh: Boolean, read: suspend (VideoPageEntity) -> T, load: suspend () -> T, store: suspend (T, Long) -> Unit, outdated: (T, VideoProblem) -> T): Result<T> = attempt {
        allowed()
        locks.getOrPut(key) { Mutex() }.withLock {
            val now = clock()
            val old = dao.page(key)?.takeIf { now - it.fetchedAt in 0 until KEEP_MS }
            if (old != null && now - old.fetchedAt < (if (refresh) minOf(maxAge, REFRESH_MS) else maxAge)) return@withLock read(old)
            try { asked(load).also { allowed(); store(it, clock()) } } catch (e: CatalogException) {
                val problem = (e as? VideoException)?.problem ?: VideoProblem.UNEXPECTED
                if (old == null || problem == VideoProblem.OFF) throw e else outdated(read(old), problem)
            }
        }
    }

    private suspend fun page(key: String, maxAge: Long = LIST_MS, refresh: Boolean = false, load: suspend () -> VideoPage): Result<VideoPage> = cached(
        key, maxAge, refresh, { p -> VideoPage(videos(p.list()), p.next) }, load,
        { p, now -> dao.store(FOLLOWING !in key, VideoPageEntity(key, p.videos.joinToString(",") { it.id }, p.next, now), p.videos.map { it.toEntity(now) }) }, { p, problem -> p.copy(stale = true, problem = problem) },
    )
    private fun following(page: String?) = if (page == null) "" else FOLLOWING + page
    private fun VideoPageEntity.list() = ids.split(',').filter { it.isNotEmpty() }
    private suspend fun videos(ids: List<String>): List<Video> = ids.chunked(500).flatMap { dao.videos(it) }.associateBy { it.id }.let { found -> ids.mapNotNull { found[it]?.toModel() } }

    override suspend fun section(type: HomeSectionType, refresh: Boolean) = page("home:$type:$region", refresh = refresh) { source.section(type, region) }
    override suspend fun more(type: HomeSectionType, page: String) = page("home:$type:$region$FOLLOWING$page") { source.section(type, region, page) }
    override suspend fun artists(refresh: Boolean) = channelList("artists", refresh) { source.artists() }
    private suspend fun channelList(key: String, refresh: Boolean, load: suspend () -> List<VideoChannel>): Result<List<VideoChannel>> = cached(
        key, DAY_MS * 7, refresh, { p -> p.list().let { ids -> dao.channels(ids).associateBy { it.id }.let { f -> ids.mapNotNull { f[it]?.toModel() } } } }, load,
        { l, now -> dao.storeChannels(VideoPageEntity(key, l.joinToString(",") { it.id }, null, now), l.map { it.toEntity(now) }) }, { l, _ -> l },
    )

    /** Kept for a day: the same words again must not cost another of the 100 searches. */
    override suspend fun search(query: String, page: String?, language: String?): Result<VideoPage> {
        val words = query.trim().lowercase().replace(Regex("\\s+"), " ").take(150)
        return page("$SEARCH${language.orEmpty()}:$region:$words" + following(page), DAY_MS) { source.search(words, region, language, page) }
    }

    /** Playlists aren't written to the database; the last answers stay in memory while the app runs. */
    private val lists = ConcurrentHashMap<String, Pair<Long, List<Any>>>()
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> remembered(key: String, maxAge: Long, load: suspend () -> List<T>): Result<List<T>> = attempt {
        allowed()
        locks.getOrPut(key) { Mutex() }.withLock { lists[key]?.takeIf { clock() - it.first in 0 until maxAge }?.second as List<T>? ?: asked(load).also { allowed(); lists[key] = clock() to it } }
    }
    override suspend fun labelPlaylists(refresh: Boolean) = remembered("label-playlists", if (refresh) REFRESH_MS else LIST_MS) { source.labelPlaylists() }
    override suspend fun searchChannels(query: String) = remembered("channels:" + query.trim().lowercase(), DAY_MS) { source.searchChannels(query.trim().take(150)) }
    override suspend fun searchPlaylists(query: String) = remembered("playlists:" + query.trim().lowercase(), DAY_MS) { source.searchPlaylists(query.trim().take(150)) }

    /** Leaves no trace of its own: a stored video looks the same whether a shelf brought it or the listener opened it. */
    override suspend fun video(id: String): Result<Video> = attempt {
        allowed()
        val now = clock()
        val old = dao.videos(listOf(id)).firstOrNull()?.takeIf { now - it.fetchedAt in 0 until KEEP_MS }
        if (old != null && now - old.fetchedAt < DAY_MS) return@attempt old.toModel()
        val new = try { asked { source.videos(listOf(id)) }.firstOrNull() ?: throw VideoException(VideoProblem.NOT_FOUND) } catch (e: VideoException) { if (old == null || e.problem == VideoProblem.NOT_FOUND) throw e else return@attempt old.toModel() }
        allowed(); dao.putVideos(listOf(new.toEntity(clock()))); new
    }
    override suspend fun channel(id: String): Result<VideoChannel> = channelList("channel:$id", false) { listOf(source.channel(id) ?: throw VideoException(VideoProblem.NOT_FOUND)) }.mapCatching { it.firstOrNull() ?: throw VideoException(VideoProblem.NOT_FOUND) }
    override suspend fun uploads(channelId: String, page: String?): Result<VideoPage> = channel(channelId).fold({ c -> page("uploads:$channelId" + following(page)) { source.uploads(c, page) } }, { Result.failure(it) })
    /** Not stored: only channel pages need them, and one call returns all. */
    override suspend fun playlists(channelId: String) = attempt { allowed(); source.playlists(channelId) }
    override suspend fun playlist(id: String, page: String?) = page("playlist:$id" + following(page)) { source.playlist(id, page) }

    override fun saved() = combine(dao.saved(), access) { l, a -> if (!a.possible) emptyList() else clock().let { now -> l.map { it.videoId to it.video?.takeIf { v -> now - v.fetchedAt in 0 until KEEP_MS }?.toModel() } } }
    override fun isSaved(id: String) = dao.isSaved(id)
    override suspend fun setSaved(id: String, saved: Boolean) = if (saved) dao.save(SavedVideoEntity(id, removed?.takeIf { it.videoId == id }?.savedAt ?: clock())) else { removed = dao.savedVideo(id); dao.unsave(id) }
    override suspend fun clearSaved() { removed = null; dao.unsaveAll() }
    /** So that "Undo" puts a video back where it was. */
    @Volatile private var removed: SavedVideoEntity? = null
    override suspend fun refreshSaved(): Result<Unit> = attempt {
        allowed()
        val old = dao.savedOlderThan(clock() - DAY_MS * 7)
        if (old.isNotEmpty()) source.videos(old).let { l -> allowed(); val now = clock(); dao.putVideos(l.map { it.toEntity(now) }) }
    }
    override suspend fun tidy() = clock().let { now -> dao.drop(now - KEEP_MS, now) }

    companion object {
        /** The id of YouTube among the listener's choices of sources. It is no audio provider. */
        const val ID = "youtube"
        const val SEARCH = "search:"
        private const val DAY_MS = 24 * 3_600_000L
        private const val LIST_MS = 12 * 3_600_000L
        private const val REFRESH_MS = 5 * 60_000L
        /** YouTube allows 30 days. A few less, because Android may run the daily clean-up late. */
        const val KEEP_MS = 26 * DAY_MS
        /** Separates a list from the mark of a following page. Never part of search words. */
        private const val FOLLOWING = "\n"
    }
}
