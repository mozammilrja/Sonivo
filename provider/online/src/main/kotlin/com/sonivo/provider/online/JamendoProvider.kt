package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Creative Commons music from Jamendo, API v3.0. The API is free for non-commercial apps, but each app needs its own client id from
 * devportal.jamendo.com. Without one this source stays off. Offline storage is forbidden by the API terms.
 */
class JamendoProvider(private val http: ProviderHttp, private val policy: UrlPolicy, private val clientId: String, private val baseUrl: String = "https://api.jamendo.com/v3.0/") : AudioProvider {
    override val info = ProviderInfo("jamendo", "Jamendo", "Independent artists with Creative Commons music", "Music provided by Jamendo (jamendo.com) and its artists.", "https://www.jamendo.com", licensing = "Creative Commons, stated per track. The API is free for non-commercial apps only.")
    override val access get() = if (clientId.isEmpty()) ProviderAccess.Blocked("Needs an app registration at Jamendo", Need.REGISTRATION) else ProviderAccess.Ready

    private val shelves = listOf(Triple(CategoryIds.MUSIC, "", 0xFFE8115B to "Music"), Triple(CategoryIds.MEDITATION, "meditation+relaxation+ambient", 0xFF148A08 to "Meditation"), Triple("jazz", "jazz", 0xFF0D73EC to "Jazz"), Triple("electronic", "electronic", 0xFFB02897 to "Electronic"), Triple("classical", "classical", 0xFF27856A to "Classical and piano"))
    override suspend fun categories() = shelves.map { AudioCategory(it.first, it.third.second, "Creative Commons music", it.third.first) }

    override suspend fun home(): ProviderHome {
        val lists = linkedMapOf(CategoryIds.NEW to albums(0, 24, "releasedate_desc"), CategoryIds.TRENDING to albums(0, 24, "popularity_week"), CategoryIds.MUSIC to albums(0, 24))
        val all = lists.flatMap { (id, l) -> l.map { it to id } }.groupBy({ it.first.id }, { it }).values.map { same -> same.first().first.copy(categoryIds = same.map { it.second }) }
        return ProviderHome(all, order = lists.mapValues { (_, l) -> l.map { it.id } })
    }

    override suspend fun browse(categoryId: String, page: Int): ProviderPage {
        val s = shelves.firstOrNull { it.first == categoryId } ?: return ProviderPage()
        if (s.second.isEmpty()) return albums(page, PAGE).let { ProviderPage(it.map { a -> a.copy(categoryIds = listOf(categoryId)) }, hasMore = it.size == PAGE) }
        // Tags belong to tracks, so the albums of matching tracks are shown.
        val t = call("tracks", "fuzzytags" to s.second, "order" to "popularity_total", *paging(page))
        return ProviderPage(t.mapNotNull { x -> x["album_id"].text().takeIf { it.isNotEmpty() }?.let { id -> album(id, x["album_name"].text(), x) } }.distinctBy { it.id }.map { it.copy(categoryIds = listOf(categoryId)) }, hasMore = t.size == PAGE)
    }

    override suspend fun search(request: SearchRequest): ProviderPage {
        if (request.type == AudioType.SPOKEN || request.type == AudioType.RADIO) return ProviderPage()
        val t = call("tracks", "search" to request.query.trim(), "order" to "relevance", *paging(request.page))
        val a = if (request.page == 0) call("albums", "namesearch" to request.query.trim(), "limit" to "10") else emptyList()
        return ProviderPage(a.map { album(it["id"].text(), it["name"].text(), it) }, t.mapNotNull { track(it, it["album_id"].text(), it["album_name"].text()) }, t.size == PAGE)
    }

    private fun paging(page: Int) = arrayOf("limit" to PAGE.toString(), "offset" to (page * PAGE).toString())
    private suspend fun albums(page: Int, size: Int, order: String = "popularity_month") = call("albums", "order" to order, "limit" to size.toString(), "offset" to (page * size).toString()).map { album(it["id"].text(), it["name"].text(), it) }

    private fun album(id: String, name: String, x: JsonObject) = AudioSeries(id, name, artistId = "artist/" + x["artist_id"].text(), artistName = x["artist_name"].text(), artworkUrl = policy.secured(x["image"].text().ifEmpty { x["album_image"].text() }), kind = SeriesKind.ALBUM,
        sourceUrl = policy.secured("https://www.jamendo.com/album/$id"), rights = Rights("Creative Commons, see each track", null, "${x["artist_name"].text()} via Jamendo"), publishedAt = try { java.time.LocalDate.parse(x["releasedate"].text()).toEpochDay() * 86_400_000 } catch (_: java.time.format.DateTimeParseException) { 0 })

    /** Tracks without a stated licence are left out. */
    private fun track(x: JsonObject, albumId: String, albumName: String, artistId: String = x["artist_id"].text(), artist: String = x["artist_name"].text(), image: String = x["image"].text(), number: Int = x["position"].text().toIntOrNull() ?: 1): AudioTrack? {
        val licence = x["license_ccurl"].text().replace("http://", "https://"); val name = Licences.name(licence) ?: return null
        return AudioTrack(x["id"].text(), albumId, albumName, number, x["name"].text(), "", "artist/$artistId", artist, (x["duration"].text().toLongOrNull() ?: 0) * 1000, policy.secured(image), TrackKind.MUSIC, available = policy.isAllowed(x["audio"].text()), rights = Rights(name, licence, "$artist via Jamendo"))
    }

    override suspend fun series(id: String) = call("albums", "id" to id).firstOrNull()?.let { album(id, it["name"].text(), it) }
    override suspend fun tracks(seriesId: String): List<AudioTrack> {
        val a = call("albums/tracks", "id" to seriesId).firstOrNull() ?: throw CatalogException("This album is no longer available")
        return a["tracks"].list().mapNotNull { track(it, seriesId, a["name"].text(), a["artist_id"].text(), a["artist_name"].text(), a["image"].text()) }
    }

    override suspend fun resolveStream(trackId: String): StreamResult = call("tracks", "id" to trackId).firstOrNull()?.get("audio").text().let { url -> if (policy.isAllowed(url)) StreamResult.Available(url) else StreamResult.Unavailable("This track is no longer offered by Jamendo") }

    private suspend fun call(path: String, vararg query: Pair<String, String>): List<JsonObject> {
        if (clientId.isEmpty()) throw CatalogException("Jamendo is not configured")
        val url = (baseUrl + path + "/").toHttpUrl().newBuilder().addQueryParameter("client_id", clientId).addQueryParameter("format", "json").apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val r = parse(http.get(url)).obj() ?: throw CatalogException("Jamendo sent an unexpected answer")
        val code = r["headers"].obj()?.get("code").text()
        if (code != "0") throw CatalogException(if (code == "5" || code == "6") "Jamendo didn't accept this app's registration" else "Jamendo reported a problem")
        return r["results"].list()
    }

    private companion object { const val PAGE = 30 }
}
