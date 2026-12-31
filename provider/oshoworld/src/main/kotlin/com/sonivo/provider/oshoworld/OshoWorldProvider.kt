package com.sonivo.provider.oshoworld

import com.sonivo.core.model.*
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Osho World catalog over a JSON feed.
 *
 * oshoworld.com has no public API and its terms ask for written consent, so [Config.feedUrl] is empty until the operator supplies an
 * authorised feed. The payloads match the objects the site itself uses (docs/API_INTEGRATION.md). HTML pages are never scraped.
 */
class OshoWorldProvider(private val client: OkHttpClient, private val config: Config) : AudioProvider {
    data class Config(
        val feedUrl: String,
        val mediaUrl: String = "https://oshoworld.com/",
        /** Only true when offline use has been agreed with the rights holder. */
        val downloadsPermitted: Boolean = false,
        val accessToken: String = "",
    )

    @Serializable private data class SeriesListDto(val total: Int = 0, val items: List<SeriesDto> = emptyList())
    @Serializable private data class SeriesDto(val slug: String, val title: String, val image: String? = null, val count: Int = 0)
    @Serializable private data class SeriesDetailDto(val categoryData: SeriesHeadDto, val listData: List<TrackDto> = emptyList(), val total: Int = 0)
    @Serializable private data class SeriesHeadDto(val slug: String, val title: String, val language: String = "")
    @Serializable private data class TrackDto(
        val slug: String, val title: String, val duration: String? = null, val imageFile: String? = null,
        @SerialName("audio_index") val index: Int = 0, val file: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val streams = ConcurrentHashMap<String, String>()
    /** Per language: series loaded so far and the total the feed announced. */
    private val progress = ConcurrentHashMap<String, Pair<Int, Int>>()
    private val feed: HttpUrl? = config.feedUrl.trimEnd('/').takeIf { it.isNotEmpty() }?.plus("/")?.toHttpUrlOrNull()
    private val media = config.mediaUrl.toHttpUrlOrNull() ?: error("Invalid media URL")

    override val info = ProviderInfo(ID, "Osho World", "Hindi and English discourses", "Audio discourses from the Osho World archive (oshoworld.com) with original discourse ordering preserved.", "https://oshoworld.com")
    override val access get() = if (feed == null) ProviderAccess.Blocked("Waiting for written permission from the rights holder") else ProviderAccess.Ready

    override suspend fun categories() = listOf(
        AudioCategory(CategoryIds.HINDI, "Hindi discourses", "Original Hindi discourse series by Osho", 0xFF8D67AB),
        AudioCategory(CategoryIds.ENGLISH, "English discourses", "Original English discourse series by Osho", 0xFF1E3264),
    )

    override suspend fun artists() = listOf(Artist(ARTIST_ID, "Osho", "Speaker", summary = "Discourses in Hindi and English"))

    /** Pages 0, 2, 4… are Hindi and 1, 3, 5… English, so both languages show up early in a long sync. */
    override suspend fun home(): ProviderHome {
        val all = LinkedHashMap<String, AudioSeries>()
        var page = 0
        do { val p = getSeriesPage(page++); p.items.forEach { all[it.id] = it } } while (p.hasMore && page < 1_000)
        return ProviderHome(all.values.toList())
    }

    data class SeriesPage(val items: List<AudioSeries>, val total: Int, val hasMore: Boolean)

    suspend fun getSeriesPage(page: Int): SeriesPage {
        val language = if (page % 2 == 0) "hindi" else "english"
        val dto = get<SeriesListDto>(listOf("audio", "series-home", language), "page" to (page / 2 + 1).toString())
        val items = dto.items.map { it.toModel(language) }
        if (page == 0) progress.clear()
        val loaded = (progress[language]?.first ?: 0) + items.size
        progress[language] = loaded to if (items.isEmpty()) loaded else maxOf(dto.total, loaded)
        // The languages have different lengths: the sync only ends when both are complete.
        return SeriesPage(items, progress.values.sumOf { it.second }, hasMore = progress.size < 2 || progress.values.any { (have, total) -> have < total })
    }

    override suspend fun series(id: String): AudioSeries? = detail(id, 1)?.let { d ->
        AudioSeries(id, d.categoryData.title, artistId = ARTIST_ID, artistName = "Osho", language = language(d.categoryData.language), trackCount = d.total,
            artworkUrl = d.listData.firstOrNull()?.imageFile?.let(::mediaUrl), categoryIds = listOf(d.categoryData.language), sourceUrl = "https://oshoworld.com/$id")
    }

    override suspend fun tracks(seriesId: String): List<AudioTrack> {
        val out = LinkedHashMap<String, AudioTrack>()
        var page = 1
        while (true) {
            val d = detail(seriesId, page++) ?: throw CatalogException("This series is no longer in the catalogue")
            val before = out.size
            d.listData.forEach { t ->
                val url = t.file?.let(::mediaUrl)
                if (url != null) streams[t.slug] = url
                out[t.slug] = AudioTrack(
                    t.slug, seriesId, d.categoryData.title, t.index, t.title, "", ARTIST_ID, "Osho", Durations.parse(t.duration), t.imageFile?.let(::mediaUrl),
                    TrackKind.DISCOURSE, language(d.categoryData.language), available = url != null, downloadable = config.downloadsPermitted,
                )
            }
            if (out.size >= d.total || out.size == before) return out.values.toList()
        }
    }

    override suspend fun search(request: SearchRequest) = ProviderPage() // The feed has no search; the repository searches the synced catalog.

    override suspend fun resolveStream(trackId: String): StreamResult {
        val url = streams[trackId] ?: get<TrackDto>(listOf("audio", "item", trackId)).file?.let(::mediaUrl)
        return if (url == null) StreamResult.Unavailable("This audio is not available at the source") else StreamResult.Available(url, "audio/mpeg", config.downloadsPermitted)
    }

    private fun SeriesDto.toModel(lang: String) = AudioSeries(
        slug, title, artistId = ARTIST_ID, artistName = "Osho", artworkUrl = image?.let(::mediaUrl), language = language(lang), trackCount = count,
        categoryIds = listOf(lang), sourceUrl = "https://oshoworld.com/$slug",
    )

    private fun language(s: String) = when (s) { "hindi" -> ContentLanguage.HINDI; "english" -> ContentLanguage.ENGLISH; else -> ContentLanguage.NONE }

    /** Relative paths are resolved against the media host. Anything that isn't HTTPS on that host is refused (plain HTTP only when the host itself is configured so, as in tests). */
    private fun mediaUrl(path: String): String? = media.resolve(if (path.startsWith("http") || path.startsWith("/")) path else "/$path")
        ?.takeIf { it.host == media.host && it.scheme == media.scheme }?.toString()

    private suspend fun detail(slug: String, page: Int): SeriesDetailDto? = try { get<SeriesDetailDto>(listOf("audio", "series", slug), "page" to page.toString()) } catch (e: NotFound) { null }

    private class NotFound : IOException("Not found")

    private suspend inline fun <reified T> get(path: List<String>, vararg query: Pair<String, String>): T {
        val base = feed ?: throw CatalogException(NOT_CONFIGURED)
        val url = base.newBuilder().apply { path.forEach(::addPathSegment); query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val request = Request.Builder().url(url).header("Accept", "application/json").apply { if (config.accessToken.isNotEmpty()) header("Authorization", "Bearer ${config.accessToken}") }.build()
        val body = withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { r ->
                when (r.code) {
                    in 200..299 -> r.body.string()
                    401, 403 -> throw CatalogException("The audio source refused access")
                    404 -> throw NotFound()
                    else -> throw IOException("HTTP ${r.code}")
                }
            }
        }
        return try { json.decodeFromString<T>(body) } catch (e: SerializationException) { throw CatalogException("The audio source sent an unexpected answer", e) }
    }

    companion object {
        const val ID = "oshoworld"
        const val ARTIST_ID = "osho"
        const val NOT_CONFIGURED = "No audio source is connected."
    }
}
