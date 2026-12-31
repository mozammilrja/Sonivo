package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import java.io.IOException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Stations from the community directory radio-browser.info. Only the directory is free to use; every broadcaster is responsible for its
 * own programme, which is why this source starts switched off. Only stations with a secure stream are listed.
 */
class RadioBrowserProvider(private val http: ProviderHttp, private val policy: UrlPolicy, private val servers: List<String> = SERVERS) : AudioProvider {
    override val info = ProviderInfo(
        "radio", "Internet radio", "Live stations from the community directory Radio Browser", "Station directory: radio-browser.info. Programmes belong to their broadcasters.", "https://www.radio-browser.info",
        onByDefault = false, notice = "Stations are run by independent broadcasters. Sonivo can't check whether each one may be heard in your country.",
        licensing = "The directory is free to use. No permission from the stations.",
    )
    private var server = 0

    private class Shelf(val id: String, val title: String, val description: String, val color: Long, val atHome: Int, vararg val filter: Pair<String, String>)
    private val shelves = listOf(
        Shelf(CategoryIds.RADIO, "Radio", "Popular live stations", 0xFF1E3264, 20), Shelf(CategoryIds.HINDI, "Hindi", "Hindi stations", 0xFF8D67AB, 12, "language" to "hindi"),
        Shelf(CategoryIds.ENGLISH, "English", "English stations", 0xFF1E3264, 0, "language" to "english"), Shelf(CategoryIds.MEDITATION, "Meditation", "Calm stations", 0xFF148A08, 6, "tag" to "meditation"),
        Shelf("radio-news", "News radio", "News stations", 0xFF777777, 0, "tag" to "news"), Shelf("jazz", "Jazz", "Jazz stations", 0xFF0D73EC, 0, "tag" to "jazz"), Shelf("classical", "Classical and piano", "Classical stations", 0xFF27856A, 0, "tag" to "classical"),
        Shelf("radio-india", "Radio from India", "Stations from India", 0xFFBC5900, 0, "countrycode" to "IN"),
    ) + listOf(ContentLanguage.PUNJABI, ContentLanguage.BENGALI, ContentLanguage.MARATHI, ContentLanguage.TAMIL, ContentLanguage.TELUGU, ContentLanguage.MALAYALAM, ContentLanguage.KANNADA, ContentLanguage.BHOJPURI).map { l ->
        l.name.lowercase().let { name -> Shelf(CategoryIds.language(l), name.replaceFirstChar { it.uppercase() }, "Stations in this language", 0xFF503750, 0, "language" to name) }
    }

    override suspend fun categories() = shelves.map { AudioCategory(it.id, it.title, it.description, it.color) }

    override suspend fun home(): ProviderHome {
        val found = LinkedHashMap<String, AudioSeries>()
        for (s in shelves.filter { it.atHome > 0 }) stations(0, s.atHome, *s.filter).forEach { x -> val st = x.series(); val known = found[st.id]; found[st.id] = (known ?: st).copy(categoryIds = known?.categoryIds.orEmpty() + s.id) }
        return ProviderHome(found.values.toList())
    }

    override suspend fun browse(categoryId: String, page: Int): ProviderPage {
        val s = shelves.firstOrNull { it.id == categoryId } ?: return ProviderPage()
        val l = stations(page, PAGE, *s.filter)
        // Many stations state several languages; on the page of one language they belong to that one.
        val language = ContentLanguage.entries.firstOrNull { it != ContentLanguage.NONE && CategoryIds.language(it) == s.id }
        return ProviderPage(l.map { x -> x.series().let { it.copy(categoryIds = listOf(s.id), language = language ?: it.language) } }, hasMore = l.isNotEmpty())
    }

    override suspend fun search(request: SearchRequest): ProviderPage {
        if (request.type == AudioType.MUSIC || request.type == AudioType.SPOKEN) return ProviderPage()
        val language = request.language?.takeIf { it != ContentLanguage.NONE }?.let { arrayOf("language" to it.name.lowercase()) } ?: emptyArray()
        val byName = stations(request.page, PAGE, "name" to request.query.trim(), *language)
        // Words such as "jazz", "hindi" or "india" describe stations better than they name them.
        val word = request.query.trim().lowercase()
        val more = if (request.page > 0 || byName.size >= 10 || ' ' in word) emptyList() else stations(0, 15, "tag" to word) + stations(0, 15, "language" to word) + stations(0, 15, "country" to word)
        return ProviderPage(tracks = (byName + more).distinctBy { it["stationuuid"].text() }.map { x -> x.track().let { t -> request.language?.let { t.copy(language = it) } ?: t } }, hasMore = byName.size == PAGE)
    }

    private suspend fun stations(page: Int, size: Int, vararg filter: Pair<String, String>): List<JsonObject> =
        call(listOf("json", "stations", "search"), *filter, "hidebroken" to "true", "is_https" to "true", "order" to "clickcount", "reverse" to "true", "limit" to size.toString(), "offset" to (page * size).toString())
            .filter { usable(it) }

    private fun usable(s: JsonObject) = s["stationuuid"].text().matches(UUID) && s["name"].text().isNotBlank() && s["lastcheckok"].text() != "0" && policy.isAllowed(s["url_resolved"].text()) && s["tags"].text().lowercase().split(',').none { it.trim() in ADULT }

    /** The directory runs on several volunteer servers; the next one takes over when one fails. */
    private suspend fun call(path: List<String>, vararg query: Pair<String, String>): List<JsonObject> {
        var error: Exception? = null
        repeat(servers.size) {
            val url = servers[server % servers.size].toHttpUrl().newBuilder().apply { path.forEach(::addPathSegment); query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
            try {
                withTimeoutOrNull(SERVER_MS) { parse(http.get(url)).let { it.obj()?.let(::listOf) ?: it.list() } }?.let { return it }
                error = IOException("Too slow")
            } catch (e: IOException) { error = e } catch (e: CatalogException) { error = e }
            server++
        }
        throw error ?: IOException("No directory server")
    }

    private fun JsonObject.place() = listOf(this["country"].text(), this["language"].text().split(',').firstOrNull().orEmpty().replaceFirstChar { it.uppercase() }).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "Live radio" }
    private fun JsonObject.language() = ContentLanguage.of(this["language"].text())
    private fun JsonObject.credit() = Rights(attribution = "Programme: ${this["name"].text().trim()}. Directory: radio-browser.info")

    private fun JsonObject.series(): AudioSeries = this["stationuuid"].text().let { id ->
        AudioSeries(id, this["name"].text().trim(), description = this["tags"].text().split(',').filter { it.isNotBlank() }.take(6).joinToString(", "), artistId = "place/" + place().lowercase(), artistName = place(), artworkUrl = policy.secured(this["favicon"].text()),
            kind = SeriesKind.STATION, language = language(), trackCount = 1, sourceUrl = policy.secured(this["homepage"].text()), rights = credit())
    }

    private fun JsonObject.track(): AudioTrack = this["stationuuid"].text().let { id ->
        AudioTrack(id, id, this["name"].text().trim(), 1, this["name"].text().trim(), "", "place/" + place().lowercase(), place(), 0, policy.secured(this["favicon"].text()), TrackKind.RADIO, language(), rights = credit(), streamType = if (this["hls"].text() == "1") StreamType.HLS else StreamType.PROGRESSIVE)
    }

    private suspend fun station(id: String): JsonObject? = if (!id.matches(UUID)) null else call(listOf("json", "stations", "byuuid"), "uuids" to id).firstOrNull()
    override suspend fun series(id: String) = station(id)?.takeIf(::usable)?.series()
    override suspend fun tracks(seriesId: String): List<AudioTrack> = station(seriesId)?.let { listOf(it.track().copy(available = usable(it))) } ?: throw CatalogException("This station is no longer listed")

    override suspend fun resolveStream(trackId: String): StreamResult {
        val s = station(trackId) ?: return StreamResult.Unavailable("This station is no longer listed")
        if (!usable(s)) return StreamResult.Unavailable("This station is off the air or has no secure stream")
        // The directory asks players to report a start; it only counts per station and must never stop playback.
        try { withTimeoutOrNull(1_500) { call(listOf("json", "url", trackId)) } } catch (_: IOException) { } catch (_: CatalogException) { }
        return StreamResult.Available(s["url_resolved"].text())
    }

    private companion object {
        const val PAGE = 30
        const val SERVER_MS = 7_000L
        val SERVERS = listOf("https://de1.api.radio-browser.info/", "https://fi1.api.radio-browser.info/")
        val UUID = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
        val ADULT = setOf("adult", "xxx", "porn", "sex", "erotic", "nsfw")
    }
}
