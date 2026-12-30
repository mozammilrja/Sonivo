package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import java.io.IOException
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first

/** Podcasts the listener adds by address. Nothing is preset: publishers offer feeds for listening, not for redistribution. */
class PodcastProvider(private val http: ProviderHttp, private val policy: UrlPolicy, private val store: FeedStore, private val now: () -> Long = System::currentTimeMillis) : AudioProvider, PodcastSubscriptions {
    override val info = ProviderInfo("podcast", "Podcasts", "Podcasts you add with their RSS address", "Episodes stream directly from their publishers.", null)
    private class Cached(val at: Long, val feed: ParsedFeed)
    private val cache = ConcurrentHashMap<String, Cached>()

    override suspend fun categories() = if (store.feeds().first().isEmpty()) emptyList() else listOf(AudioCategory(CategoryIds.PODCASTS, "Podcasts", "Feeds you added", 0xFF27856A))

    override suspend fun home(): List<AudioSeries> {
        val feeds = store.feeds().first()
        var failure: Exception? = null
        val loaded = feeds.mapNotNull { f -> try { load(f.url).series(f.url) } catch (e: IOException) { failure = e; null } catch (e: CatalogException) { failure = e; null } }
        if (loaded.isEmpty()) failure?.let { throw it }
        return loaded
    }

    override suspend fun browse(categoryId: String, page: Int) = ProviderPage()
    /** Checks the feed before it is stored, so a wrong address is noticed right away. Returns the id of the new series. */
    override suspend fun add(address: String): String {
        val url = normalise(address)
        val feed = load(url, fresh = true)
        if (feed.episodes.isEmpty()) throw CatalogException("This feed has no playable episodes")
        store.add(PodcastFeed(url, feed.title, now()))
        return ProviderIds.global(info.id, id(url))
    }

    override suspend fun remove(url: String) { store.remove(url); cache.remove(url) }

    private fun normalise(address: String): String {
        val a = address.trim().replace(Regex("^(feed|itpc|pcast|podcast)://", RegexOption.IGNORE_CASE), "https://").let { if ("://" in it) it else "https://$it" }
        return policy.secured(a)?.let { policy.check(it).toString() } ?: throw CatalogException("Please enter a secure web address (https://…)")
    }

    private suspend fun load(url: String, fresh: Boolean = false): ParsedFeed {
        cache[url]?.takeIf { !fresh && now() - it.at < FRESH_MS }?.let { return it.feed }
        var feed = FeedParser.parse(http.get(policy.check(url), ACCEPT, MAX_BYTES), policy)
        // Long archives are split into pages (RFC 5005).
        val seen = mutableSetOf(url)
        while (feed.next != null && seen.size < 10 && feed.episodes.size < 2_000 && seen.add(feed.next!!)) {
            val more = try { FeedParser.parse(http.get(policy.check(feed.next!!), ACCEPT, MAX_BYTES), policy) } catch (_: IOException) { break } catch (_: CatalogException) { break }
            feed = feed.copy(episodes = (feed.episodes + more.episodes).distinctBy { it.id }, next = more.next)
        }
        cache[url] = Cached(now(), feed)
        return feed
    }

    private fun id(url: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(url.toByteArray())
    private fun url(id: String) = try { String(Base64.getUrlDecoder().decode(id)) } catch (_: IllegalArgumentException) { throw CatalogException("Unknown podcast") }

    private fun ParsedFeed.rights() = Rights(copyright, null, listOf(author, "streamed from the publisher").filter { it.isNotBlank() }.joinToString(", "))
    private fun ParsedFeed.series(url: String) = AudioSeries(
        id(url), title, description = description, artistId = "by/" + author.lowercase(), artistName = author.ifEmpty { title }, artworkUrl = artwork, kind = SeriesKind.PODCAST, language = contentLanguage(),
        trackCount = episodes.size, durationMs = episodes.sumOf { it.durationMs }, categoryIds = listOf(CategoryIds.PODCASTS) + listOfNotNull(when (contentLanguage()) { ContentLanguage.HINDI -> CategoryIds.HINDI; ContentLanguage.ENGLISH -> CategoryIds.ENGLISH; else -> null }), sourceUrl = website, rights = rights(),
    )
    private fun ParsedFeed.contentLanguage() = when { language.startsWith("hi", true) -> ContentLanguage.HINDI; language.startsWith("en", true) -> ContentLanguage.ENGLISH; else -> ContentLanguage.NONE }

    override suspend fun series(id: String) = url(id).let { load(it).series(it) }

    override suspend fun tracks(seriesId: String): List<AudioTrack> {
        val feed = load(url(seriesId))
        return feed.episodes.mapIndexed { i, e ->
            AudioTrack("$seriesId/${e.id}", seriesId, feed.title, i + 1, e.title, "", "by/" + feed.author.lowercase(), feed.author.ifEmpty { feed.title }, e.durationMs, e.artwork ?: feed.artwork, TrackKind.DISCOURSE, feed.contentLanguage(),
                available = e.url != null, rights = feed.rights(), streamType = e.streamType, publishedAt = e.publishedAt.coerceAtLeast(1))
        }
    }

    /** Subscribed feeds are stored locally, where the repository searches them. */
    override suspend fun search(request: SearchRequest) = ProviderPage()

    override suspend fun resolveStream(trackId: String): StreamResult {
        val feed = load(url(trackId.substringBefore('/')))
        val url = feed.episodes.firstOrNull { it.id == trackId.substringAfter('/') }?.url
        return if (url == null) StreamResult.Unavailable("The publisher no longer offers this episode over a secure connection") else StreamResult.Available(url)
    }

    private companion object { const val FRESH_MS = 10 * 60_000L; const val MAX_BYTES = 15_000_000L; const val ACCEPT = "application/rss+xml, application/atom+xml, application/xml;q=0.9, text/xml;q=0.8, */*;q=0.1" }
}
