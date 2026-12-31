package com.sonivo.provider.youtube

import com.sonivo.core.model.VideoChannel
import com.sonivo.core.model.VideoException
import com.sonivo.core.model.VideoPage
import com.sonivo.core.model.VideoPlaylist
import com.sonivo.core.model.VideoProblem
import com.sonivo.core.model.Video
import com.sonivo.core.network.SecureHttp
import com.sonivo.core.network.ask
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Names the app to Google, which is how a key limited to one Android app works: package name and SHA-1 of the signing certificate.
 * The key belongs to one Google Cloud project and comes from the build settings, never from the repository.
 */
data class YouTubeKey(val key: String, val packageName: String = "", val certificateSha1: String = "")

/**
 * The official YouTube Data API v3, reading only. It never touches audio or video streams.
 * Google counts two budgets per project and day: 100 calls of search.list, and 10,000 units for everything else (1 per call here).
 */
class YouTubeApi(client: OkHttpClient, private val key: YouTubeKey, private val baseUrl: String = "https://www.googleapis.com/youtube/v3/", private val clock: () -> Long = System::currentTimeMillis, private val pauseMs: Long = 1_000) {
    private enum class Budget { SEARCH, OTHER }
    private val client = client.newBuilder().callTimeout(Duration.ofSeconds(20)).build()
    private val usedUpUntil = ConcurrentHashMap<Budget, Long>()
    val configured get() = key.key.isNotEmpty()

    /** Ids in the order of relevance. Only embeddable music videos that may be shown outside YouTube. */
    suspend fun search(query: String, region: String, language: String?, page: String?, size: Int = 20): Pair<List<String>, String?> =
        call("search", Budget.SEARCH, "part" to "snippet", "type" to "video", "q" to query, "videoCategoryId" to MUSIC, "videoEmbeddable" to "true", "videoSyndicated" to "true", "safeSearch" to "moderate", "maxResults" to "$size",
            "regionCode" to region, "relevanceLanguage" to language, "pageToken" to page).let { a -> a.items.map { it.found("video") }.filter { it.isNotEmpty() } to a.nextPageToken }

    /** Channels or playlists by name. Costs a search like any other. */
    suspend fun searchIds(query: String, type: String): List<String> = call("search", Budget.SEARCH, "part" to "snippet", "type" to type, "q" to query, "safeSearch" to "moderate", "maxResults" to "15").items.map { it.found(type) }.filter { it.isNotEmpty() }

    /** The music part of the official chart. Google fills it from its trending music charts, but it isn't the YouTube Music chart. */
    suspend fun popular(region: String, page: String?, size: Int = 20): VideoPage =
        call("videos", Budget.OTHER, "part" to VIDEO_PARTS, "chart" to "mostPopular", "videoCategoryId" to MUSIC, "regionCode" to region, "maxResults" to "$size", "pageToken" to page).let { a -> VideoPage(a.items.mapNotNull { it.toVideo() }, a.nextPageToken) }

    /** In the order of [ids]; missing ones no longer exist. */
    suspend fun videos(ids: List<String>): List<Video> {
        val found = ids.distinct().chunked(MAX_IDS).flatMap { part -> call("videos", Budget.OTHER, "part" to VIDEO_PARTS, "id" to part.joinToString(","), "maxResults" to "$MAX_IDS").items }.mapNotNull { it.toVideo() }.associateBy { it.id }
        return ids.distinct().mapNotNull(found::get)
    }

    suspend fun channels(ids: List<String>): List<VideoChannel> {
        val found = ids.distinct().chunked(MAX_IDS).flatMap { part -> call("channels", Budget.OTHER, "part" to "snippet,contentDetails", "id" to part.joinToString(","), "maxResults" to "$MAX_IDS").items }.mapNotNull { it.toChannel() }.associateBy { it.id }
        return ids.distinct().mapNotNull(found::get)
    }

    suspend fun playlists(channelId: String, size: Int = 25): List<VideoPlaylist> = call("playlists", Budget.OTHER, "part" to "snippet,contentDetails", "channelId" to channelId, "maxResults" to "$size").items.mapNotNull { it.toPlaylist() }
    suspend fun playlistsById(ids: List<String>): List<VideoPlaylist> = call("playlists", Budget.OTHER, "part" to "snippet,contentDetails", "id" to ids.joinToString(","), "maxResults" to "$MAX_IDS").items.mapNotNull { it.toPlaylist() }.associateBy { it.id }.let { f -> ids.mapNotNull(f::get) }

    suspend fun playlistItems(playlistId: String, page: String?, size: Int = 20): Pair<List<String>, String?> =
        call("playlistItems", Budget.OTHER, "part" to "contentDetails", "playlistId" to playlistId, "maxResults" to "$size", "pageToken" to page).let { a -> a.items.mapNotNull { it.contentDetails?.videoId?.takeIf(String::isNotEmpty) } to a.nextPageToken }

    private suspend fun call(path: String, budget: Budget, vararg query: Pair<String, String?>): Answer {
        if (!configured) throw VideoException(VideoProblem.NOT_CONFIGURED)
        // Asking on would only prolong the lockout.
        if (clock() < (usedUpUntil[budget] ?: 0)) throw VideoException(VideoProblem.QUOTA)
        val url = (baseUrl + path).toHttpUrl().newBuilder().apply { query.forEach { (k, v) -> if (!v.isNullOrEmpty()) addQueryParameter(k, v) } }.build()
        // The key goes into a header, so that it never appears in an address.
        val request = Request.Builder().url(url).header("X-Goog-Api-Key", key.key).header("Accept", "application/json").header("User-Agent", SecureHttp.USER_AGENT).apply {
            if (key.packageName.isNotEmpty()) header("X-Android-Package", key.packageName)
            if (key.certificateSha1.isNotEmpty()) header("X-Android-Cert", key.certificateSha1)
        }.build()
        repeat(2) { attempt ->
            val (code, body) = try { client.ask(request) } catch (e: IOException) { throw VideoException(VideoProblem.NETWORK, e) }
            if (code in 200..299) return read(body)
            when (val problem = problem(code, body)) {
                VideoProblem.BUSY -> if (attempt == 0) delay(pauseMs) else throw VideoException(problem)
                VideoProblem.QUOTA -> { usedUpUntil[budget] = nextReset(clock()); throw VideoException(problem) }
                else -> throw VideoException(problem)
            }
        }
        throw VideoException(VideoProblem.BUSY)
    }

    private fun read(body: String): Answer = try { json.decodeFromString<Answer>(body) } catch (e: SerializationException) { throw VideoException(VideoProblem.UNEXPECTED, e) } catch (e: IllegalArgumentException) { throw VideoException(VideoProblem.UNEXPECTED, e) }

    companion object {
        private const val VIDEO_PARTS = "snippet,contentDetails,status"
        private const val MAX_IDS = 50

        /** Google renews the budgets at midnight Pacific Time. */
        fun nextReset(now: Long): Long = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("America/Los_Angeles")).toLocalDate().plusDays(1).atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant().toEpochMilli()

        internal fun problem(code: Int, body: String): VideoProblem {
            val e = try { json.decodeFromString<ErrorAnswer>(body).error } catch (_: IllegalArgumentException) { null }
            val reasons = (e?.errors.orEmpty() + e?.details.orEmpty()).map { it.reason }
            return when {
                // A limit per minute passes by itself, one per day doesn't. Locking Sonivo out for a day needs clear evidence.
                reasons.any { it == "quotaExceeded" || it == "dailyLimitExceeded" } || (code == 429 || e?.status == "RESOURCE_EXHAUSTED") && body.contains("PerDay", ignoreCase = true) -> VideoProblem.QUOTA
                code == 429 || e?.status == "RESOURCE_EXHAUSTED" || reasons.any { it == "rateLimitExceeded" || it == "userRateLimitExceeded" } -> VideoProblem.BUSY
                reasons.any { it.startsWith("API_KEY") || it.startsWith("key") || it == "accessNotConfigured" || it == "SERVICE_DISABLED" || it == "ipRefererBlocked" || it == "badRequest" && "API key" in body } || code == 401 -> VideoProblem.KEY_REJECTED
                code == 404 || reasons.any { it.endsWith("NotFound") || it.endsWith("Forbidden") } -> VideoProblem.NOT_FOUND
                code == 403 -> VideoProblem.KEY_REJECTED
                code >= 500 -> VideoProblem.BUSY
                else -> VideoProblem.UNEXPECTED
            }
        }
    }
}
