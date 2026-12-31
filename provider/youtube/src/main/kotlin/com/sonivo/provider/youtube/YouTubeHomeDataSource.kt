package com.sonivo.provider.youtube

import com.sonivo.core.model.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What the video shelves of Home are made of. Searching is limited to 100 calls a day for all listeners together, so the shelves don't
 * search: a language shows the newest uploads of official label and artist channels, which costs four to six of 10,000 units. The curated
 * searches in [query] only run when the listener opens them.
 */
class YouTubeHomeDataSource(private val api: YouTubeApi, /** False in versions that leave videos out on purpose. */ private val included: Boolean = true) : VideoSource {
    override val access get() = if (api.configured) ProviderAccess.Ready else if (included) ProviderAccess.Blocked("Needs an API key", Need.API_KEY) else ProviderAccess.Blocked("Not part of this version", Need.LICENCE)
    override val topics = Curated.topics
    override fun query(section: HomeSectionType) = section.language?.let { Curated.searches[it] }

    private val channels = HashMap<String, VideoChannel>()
    private val channelLock = Mutex()
    /** Asks for all labels at once: that costs the same single unit as asking for one. */
    private suspend fun known(ids: List<String>): List<VideoChannel> = channelLock.withLock {
        if (ids.any { it !in channels }) api.channels((ids + Curated.labels.values.flatten().map { it.id }).distinct()).forEach { channels[it.id] = it }
        ids.mapNotNull { channels[it] }
    }

    override suspend fun section(type: HomeSectionType, region: String, page: String?): VideoPage {
        var mark = page
        // The newest uploads can all be teasers. Looking a little further is cheap; an empty shelf would last for hours.
        repeat(MAX_LOOKS - 1) { val p = once(type, region, mark); if (p.videos.isNotEmpty() || p.next == null) return p; mark = p.next }
        return once(type, region, mark)
    }

    private suspend fun once(type: HomeSectionType, region: String, page: String?): VideoPage = when (type) {
        HomeSectionType.POPULAR -> api.popular("IN", page)
        HomeSectionType.DISCOVERY -> api.popular("US", page)
        HomeSectionType.ARTISTS, HomeSectionType.LATEST, HomeSectionType.PLAYLISTS -> VideoPage()
        else -> labels(type.language!!, page)
    }.let { p -> p.copy(videos = p.videos.filter { it.obstacle(region) == null && !it.live && it.durationMs > SHORTEST_MS }) }

    /** The page mark holds one mark per label, "-" for those that have nothing more. */
    private suspend fun labels(language: LanguageFilter, page: String?): VideoPage = coroutineScope {
        val labels = known(Curated.labels.getValue(language).map { it.id }).filter { it.uploads.isNotEmpty() }
        if (labels.isEmpty()) throw VideoException(VideoProblem.NOT_FOUND)
        val marks = page?.split(',')
        val answers = labels.mapIndexed { i, label ->
            async {
                val mark = marks?.getOrNull(i)
                if (marks != null && (mark == null || mark == DONE)) return@async null
                // One closed channel must not take the others with it.
                try { Result.success(api.playlistItems(label.uploads, mark, PER_LABEL)) } catch (e: VideoException) { Result.failure(e) }
            }
        }.awaitAll()
        val asked = answers.filterNotNull()
        // A label that is only out of reach for now must not turn into a short answer that is kept for hours.
        val failures = asked.mapNotNull { it.exceptionOrNull() as? VideoException }
        (failures.firstOrNull { it.problem != VideoProblem.NOT_FOUND && marks == null } ?: failures.firstOrNull { asked.all { a -> a.isFailure } })?.let { throw it }
        val ids = ProviderManager.interleave(answers.map { it?.getOrNull()?.first.orEmpty() })
        val videos = api.videos(ids).filter { it.music && fits(it, language) }
        val next = answers.mapIndexed { i, a -> if (a != null && (a.exceptionOrNull() as? VideoException)?.problem.let { it != null && it != VideoProblem.NOT_FOUND }) marks!![i] else a?.getOrNull()?.second ?: DONE }
        VideoPage(videos, next.takeIf { n -> n.any { it != DONE } }?.joinToString(","))
    }

    /** Labels also publish in other languages; the uploader's own statement decides, when there is one. */
    private fun fits(v: Video, language: LanguageFilter) = v.language.isEmpty() || v.language == "zxx" || (if (language == LanguageFilter.INTERNATIONAL) v.language.substringBefore('-') !in INDIAN else v.language.substringBefore('-') == language.code)

    override suspend fun artists(): List<VideoChannel> = api.channels(Curated.artists.map { it.id })
    override suspend fun search(query: String, region: String, language: String?, page: String?): VideoPage {
        // When only the details fail, the next attempt must not pay for the search again.
        val key = listOf(query, region, language, page)
        val (ids, next) = found?.takeIf { it.first == key }?.second ?: api.search(query, region, language, page).also { found = key to it }
        return VideoPage(api.videos(ids).filter { it.obstacle(region) == null }, next)
    }
    @Volatile private var found: Pair<List<String?>, Pair<List<String>, String?>>? = null
    override suspend fun videos(ids: List<String>) = api.videos(ids)
    override suspend fun channel(id: String) = api.channels(listOf(id)).firstOrNull()
    override suspend fun uploads(channel: VideoChannel, page: String?): VideoPage = if (channel.uploads.isEmpty()) VideoPage() else playlist(channel.uploads, page)
    override suspend fun playlists(channelId: String) = api.playlists(channelId)
    /** Of one label per language, turn by turn: one unit each. */
    override suspend fun labelPlaylists(): List<VideoPlaylist> = coroutineScope {
        val answers = Curated.playlistLabels.map { c -> async { try { Result.success(api.playlists(c.id, 8)) } catch (e: VideoException) { Result.failure(e) } } }.awaitAll()
        if (answers.all { it.isFailure }) throw answers.first().exceptionOrNull()!!
        ProviderManager.interleave(answers.map { it.getOrNull().orEmpty() })
    }
    override suspend fun searchChannels(query: String) = api.searchIds(query, "channel").let { ids -> if (ids.isEmpty()) emptyList() else api.channels(ids) }
    override suspend fun searchPlaylists(query: String) = api.searchIds(query, "playlist").let { ids -> if (ids.isEmpty()) emptyList() else api.playlistsById(ids) }
    override suspend fun playlist(id: String, page: String?): VideoPage = api.playlistItems(id, page).let { (ids, next) -> VideoPage(if (ids.isEmpty()) emptyList() else api.videos(ids), next) }

    private companion object {
        /** Official channels post many Shorts between their videos. Up to 50 uploads cost the same single unit. */
        const val PER_LABEL = 30
        const val DONE = "-"
        const val MAX_LOOKS = 3
        /** Shorts and teasers are no music videos. */
        const val SHORTEST_MS = 75_000L
        val INDIAN = setOf("hi", "pa", "ta", "te", "ml", "kn", "bn", "mr", "gu", "bho", "or", "as")
    }
}
