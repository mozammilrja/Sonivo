package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Independent songs from Audius, whose Open Music License lets music players stream them. Anybody can upload there, also what isn't theirs,
 * so only artists verified by Audius are shown, and nothing that is sold, restricted, marked "All rights reserved" or a remix of others.
 * That is a sieve, not a proof of rights: the source starts switched off and says why.
 * It stays locked without a key: only the owner of the app can read and accept the API terms, which close themselves to automated readers.
 */
class AudiusProvider(private val http: ProviderHttp, private val policy: UrlPolicy, private val key: String, baseUrl: String = "https://api.audius.co/v1/") : AudioProvider {
    private val base = baseUrl.toHttpUrl()
    override val info = ProviderInfo(
        "audius", "Audius", "New and trending songs by independent artists", "Music by verified artists on Audius (audius.co), under the Open Music License.", "https://audius.co",
        onByDefault = false, notice = "Artists upload their songs themselves. Sonivo shows only artists verified by Audius, but can't check who owns each song. Audius sees your IP address and what you search for or play.",
        licensing = "Open Music License for music players, or the artist's own. Uploads are not checked for rights.",
    )

    override val access get() = if (key.isEmpty()) ProviderAccess.Blocked("Needs an API key and accepted API terms", Need.REGISTRATION) else ProviderAccess.Ready

    override suspend fun categories() = listOf(AudioCategory("audius-electronic", "Electronic songs", "Trending on Audius this week", 0xFFB02897), AudioCategory("audius-hiphop", "Hip-hop", "Trending on Audius this week", 0xFFBC5900), AudioCategory("audius-pop", "Pop", "Trending on Audius this week", 0xFFE8115B))
    private val genres = mapOf("audius-electronic" to "Electronic", "audius-hiphop" to "Hip-Hop/Rap", "audius-pop" to "Pop")

    /** Three lists of its own; one that fails doesn't cost the others. */
    override suspend fun home(): ProviderHome {
        val lists = LinkedHashMap<String, List<AudioSeries>>(); val failed = mutableSetOf<String>(); var error: Exception? = null
        suspend fun list(id: String, load: suspend () -> List<AudioSeries>) = try { lists[id] = load() } catch (e: IOException) { failed += id; error = e } catch (e: CatalogException) { failed += id; error = e }
        list(CategoryIds.TRENDING) { singles(call("tracks/trending", "time" to "week", "limit" to "100")).take(24) }
        // About a hundred uploads arrive every eight hours, and few are by verified artists.
        list(CategoryIds.NEW) { (0..2).flatMap { singles(call("tracks/latest", "limit" to "100", "offset" to "${it * 100}")) }.fair().take(20) }
        list(CategoryIds.MUSIC) { call("playlists/trending", "type" to "album", "time" to "month", "limit" to "50").mapNotNull(::album).take(12) }
        if (lists.isEmpty()) throw error!!
        val all = lists.flatMap { (id, l) -> l.map { it to id } }.groupBy({ it.first.id }, { it }).values.map { same -> same.first().first.copy(categoryIds = same.map { it.second }) }
        return ProviderHome(all, keepCategories = failed, order = lists.mapValues { (_, l) -> l.map { it.id } })
    }

    override suspend fun browse(categoryId: String, page: Int): ProviderPage {
        val query = when (categoryId) {
            CategoryIds.TRENDING -> "tracks/trending" to arrayOf("time" to "week"); CategoryIds.NEW -> "tracks/latest" to emptyArray()
            else -> "tracks/trending" to arrayOf("time" to "week", "genre" to (genres[categoryId] ?: return ProviderPage()))
        }
        val raw = call(query.first, *query.second, "limit" to "$PAGE", "offset" to "${page * PAGE}")
        return ProviderPage(singles(raw).map { it.copy(categoryIds = listOf(categoryId)) }, hasMore = raw.size == PAGE && page < 9)
    }

    override suspend fun search(request: SearchRequest): ProviderPage {
        // The source doesn't state languages, so it can't promise one.
        if (request.type == AudioType.SPOKEN || request.type == AudioType.RADIO || request.language != null) return ProviderPage()
        val raw = call("tracks/search", "query" to request.query.trim().take(100), "limit" to "$PAGE", "offset" to "${request.page * PAGE}")
        val albums = if (request.page == 0) call("playlists/search", "query" to request.query.trim().take(100), "limit" to "30").mapNotNull(::album).take(6) else emptyList()
        return ProviderPage(albums, raw.mapNotNull { track(it) }, raw.size == PAGE)
    }

    /** At most two songs of one artist, so nobody fills a shelf alone. */
    private fun List<AudioSeries>.fair() = groupBy { it.artistId }.values.flatMap { it.take(2) }.toSet().let { keep -> filter { it in keep } }

    private fun usable(t: JsonObject): Boolean {
        val user = t["user"].obj() ?: return false
        return t["id"].text().matches(ID) && user["is_verified"].text() == "true" && user["is_deactivated"].text() != "true" && t["is_stream_gated"].text() != "true" && t["access"].obj()?.get("stream").text() == "true" && t["is_streamable"].text() != "false" &&
            t["is_unlisted"].text() != "true" && t["is_delete"].text() != "true" && t["is_available"].text() != "false" && (t["allowed_api_keys"] as? JsonArray).isNullOrEmpty() && t["remix_of"].obj()?.get("tracks").list().isEmpty() &&
            t["cover_original_song_title"].text().isEmpty() && t["license"].text() !in RESERVED && !OTHERS.containsMatchIn(t["title"].text())
    }

    private fun singles(raw: List<JsonObject>): List<AudioSeries> = raw.mapNotNull { t ->
        track(t)?.let { x -> AudioSeries(x.seriesId, x.title, artistId = x.artistId, artistName = x.artistName, artworkUrl = x.artworkUrl, kind = SeriesKind.SINGLE, trackCount = 1, durationMs = x.durationMs, sourceUrl = page(t), rights = x.rights, publishedAt = x.publishedAt) }
    }

    private fun track(t: JsonObject, album: AudioSeries? = null, number: Int = 1): AudioTrack? {
        if (!usable(t)) return null
        val id = t["id"].text(); val artist = plain(t["user"].obj()!!["name"].text()).ifEmpty { return null }
        return AudioTrack(id, album?.id ?: (SINGLE + id), album?.title ?: plain(t["title"].text()), number, plain(t["title"].text()).ifEmpty { return null }, "", "by/" + t["user"].obj()!!["id"].text(), artist, (t["duration"].text().toLongOrNull() ?: 0) * 1000,
            picture(t) ?: album?.artworkUrl, TrackKind.MUSIC, rights = rights(t["license"].text(), artist), publishedAt = date(t))
    }

    private fun album(p: JsonObject): AudioSeries? {
        val user = p["user"].obj() ?: return null
        if (!p["id"].text().matches(ID) || user["is_verified"].text() != "true" || p["is_stream_gated"].text() == "true" || p["is_private"].text() == "true" || p["is_album"].text() == "false") return null
        val title = plain(p["playlist_name"].text()); val artist = plain(user["name"].text())
        if (title.isEmpty() || artist.isEmpty() || OTHERS.containsMatchIn(title)) return null
        return AudioSeries(ALBUM + p["id"].text(), title, description = plain(p["description"].text()).take(600), artistId = "by/" + user["id"].text(), artistName = artist, artworkUrl = picture(p), kind = SeriesKind.ALBUM, sourceUrl = page(p), rights = rights("", artist), publishedAt = date(p))
    }

    private fun picture(x: JsonObject) = policy.secured(x["artwork"].obj()?.get("480x480").text())
    private fun page(x: JsonObject) = x["permalink"].text().takeIf { it.startsWith("/") }?.let { policy.secured("https://audius.co$it") }
    /** Artists may state a licence of their own; otherwise the general one of the platform applies. */
    private fun rights(licence: String, artist: String) = if (licence.isEmpty()) Rights("Open Music License", OML, "$artist, via Audius") else Rights(licence, null, "$artist, via Audius")
    private fun date(x: JsonObject): Long = listOf("release_date", "created_at").firstNotNullOfOrNull { try { Instant.parse(x[it].text()).toEpochMilli().takeIf { t -> t <= System.currentTimeMillis() + 86_400_000 } } catch (_: DateTimeParseException) { null } } ?: 0

    override suspend fun series(id: String): AudioSeries? = when {
        id.startsWith(SINGLE) -> singles(listOfNotNull(one("tracks/" + checked(id, SINGLE)))).firstOrNull()
        id.startsWith(ALBUM) -> call("playlists/" + checked(id, ALBUM)).firstNotNullOfOrNull(::album)
        else -> null
    }

    override suspend fun tracks(seriesId: String): List<AudioTrack> {
        if (seriesId.startsWith(SINGLE)) return listOf(one("tracks/" + checked(seriesId, SINGLE))?.let { track(it) } ?: throw CatalogException("This song is no longer offered"))
        val album = series(seriesId) ?: throw CatalogException("This album is no longer offered")
        return call("playlists/" + checked(seriesId, ALBUM) + "/tracks").mapIndexedNotNull { i, t -> track(t, album, i + 1) }.ifEmpty { throw CatalogException("This album has no song that may be played here") }
    }

    /** Checked again before playing: a song may have been taken down or put up for sale meanwhile. The address of the stream is signed and short-lived. */
    override suspend fun resolveStream(trackId: String): StreamResult {
        if (!trackId.matches(ID)) return StreamResult.Unavailable("Unknown track")
        if (one("tracks/$trackId")?.let(::usable) != true) return StreamResult.Unavailable("The artist no longer offers this song here")
        return StreamResult.Available(url("tracks/$trackId/stream").toString(), "audio/mpeg")
    }

    private fun checked(id: String, prefix: String) = id.removePrefix(prefix).takeIf { it.matches(ID) } ?: throw CatalogException("Unknown item")
    private fun url(path: String, vararg query: Pair<String, String>) = base.newBuilder().addPathSegments(path).apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.addQueryParameter("app_name", APP).addQueryParameter("api_key", key).build()
    private suspend fun data(path: String, vararg query: Pair<String, String>) = parse(http.get(url(path, *query))).obj()?.get("data") ?: throw CatalogException("Audius sent an unexpected answer")
    private suspend fun call(path: String, vararg query: Pair<String, String>): List<JsonObject> = data(path, *query).let { d -> d.obj()?.let(::listOf) ?: d.list() }
    private suspend fun one(path: String): JsonObject? = data(path).let { it.obj() ?: it.list().firstOrNull() }

    private companion object {
        /** The API asks apps for their name. */
        const val APP = "Sonivo"
        const val PAGE = 50
        const val SINGLE = "s/"
        const val ALBUM = "p/"
        const val OML = "https://openaudiofoundation.org/open-music-license.pdf"
        val ID = Regex("[A-Za-z0-9]{3,20}")
        val RESERVED = setOf("All rights reserved")
        /** Titles that name somebody else's work. */
        val OTHERS = Regex("\\b(remix|rmx|bootleg|mashup|mash-up|flip|cover|edit|vip mix|dj set|live set|type beat)\\b", RegexOption.IGNORE_CASE)
    }
}
