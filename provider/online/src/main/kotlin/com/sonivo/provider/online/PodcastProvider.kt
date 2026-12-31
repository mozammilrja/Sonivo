package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Podcasts the listener adds by address. Nothing is preset: publishers offer feeds for listening, not for redistribution. [PodcastDirectory] finds others by name. */
class PodcastProvider(private val http: ProviderHttp, private val policy: UrlPolicy, private val store: FeedStore, private val now: () -> Long = System::currentTimeMillis) : AudioProvider, PodcastSubscriptions {
    override val info = ProviderInfo("podcast", "Podcasts", "Podcasts you add with their RSS address", "Episodes stream directly from their publishers.", null, licensing = "Feeds the listener adds. Each publisher's terms apply.")
    private class Cached(val at: Long, val feed: ParsedFeed, val complete: Boolean)
    private val cache = ConcurrentHashMap<String, Cached>()
    private fun ticks() = System.nanoTime() / 1_000_000 // unlike the wall clock, never set back

    override suspend fun categories() = if (store.feeds().first().isEmpty()) emptyList() else listOf(AudioCategory(CategoryIds.PODCASTS, "Podcasts", "Feeds you added", 0xFF27856A))

    /** Feeds are independent: a dead host costs at most its own time and keeps its stored episodes. */
    override suspend fun home(): ProviderHome = coroutineScope {
        val turns = Semaphore(PARALLEL)
        val end = ticks() + HOME_MS
        val answers = store.feeds().first().map { f ->
            // The time only counts once it is a feed's turn, so dead hosts don't use up the time of the others.
            async { f to try { turns.withPermit { withTimeoutOrNull((end - ticks()).coerceIn(0, FEED_MS)) { load(f.url, pages = 1).series(f.url) } } } catch (_: IOException) { null } catch (_: CatalogException) { null } }
        }.awaitAll()
        ProviderHome(answers.mapNotNull { it.second }, keepSeries = answers.filter { it.second == null }.map { id(it.first.url) }.toSet())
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

    override suspend fun remove(url: String): String { store.remove(url); cache.remove(url); return ProviderIds.global(info.id, id(url)) }

    private fun normalise(address: String): String {
        val a = address.trim().replace(Regex("^(feed|itpc|pcast|podcast)://", RegexOption.IGNORE_CASE), "https://").let { if ("://" in it) it else "https://$it" }
        return policy.secured(a)?.let { policy.check(it).toString() } ?: throw CatalogException("Please enter a secure web address (https://…)")
    }

    /** Long archives are split into pages (RFC 5005); [until] stops as soon as the wanted episode is there. */
    private suspend fun load(url: String, fresh: Boolean = false, pages: Int = MAX_PAGES, until: ((ParsedFeed) -> Boolean)? = null): ParsedFeed {
        cache[url]?.let { c ->
            // Addresses of episodes can expire, so they are only taken from a recent answer.
            if (!fresh && ticks() - c.at < FRESH_MS && (c.complete || pages == 1 || until?.invoke(c.feed) == true)) return c.feed
        }
        val old = cache[url]?.feed
        fun stored(e: Exception) = old?.takeIf { until?.invoke(it) == true } ?: throw e
        var feed = try { read(url) } catch (e: IOException) { return stored(e) } catch (e: CatalogException) { return stored(e) }
        val seen = mutableSetOf(url)
        cache[url] = Cached(ticks(), feed, feed.next == null)
        while (feed.next != null && seen.size < pages && feed.episodes.size < 2_000 && until?.invoke(feed) != true && seen.add(feed.next!!)) {
            // Without the wanted episode a gap is a passing failure; it must not look as if the episode was withdrawn.
            val more = try { read(feed.next!!) } catch (e: IOException) { if (until != null) return stored(e) else break } catch (e: CatalogException) { if (until != null) return stored(e) else break }
            feed = feed.copy(episodes = (feed.episodes + more.episodes).distinctBy { it.id }, next = more.next)
            cache[url] = Cached(ticks(), feed, feed.next == null || seen.size >= pages)
        }
        return feed
    }

    private suspend fun read(url: String): ParsedFeed = http.fetch(policy.check(url), ACCEPT, MAX_BYTES).let { a -> withContext(Dispatchers.Default) { FeedParser.parse(a.bytes, a.charset, policy) } }

    /** Private feeds carry a personal key in their address, so ids, which other apps may see, are one-way. */
    private fun id(url: String) = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    private suspend fun url(id: String) = if (id.startsWith(FOUND)) found(id) else store.feeds().first().firstOrNull { id(it.url) == id }?.url ?: throw CatalogException("This podcast was removed")
    /** Addresses from the public directory hold no personal key. They are part of the id, so what was saved or liked can still be opened next year. */
    internal fun publicId(url: String) = FOUND + Base64.getUrlEncoder().withoutPadding().encodeToString(url.toByteArray())
    private fun found(id: String) = try { policy.check(String(Base64.getUrlDecoder().decode(id.removePrefix(FOUND)))).toString() } catch (e: IllegalArgumentException) { throw CatalogException("Unknown podcast", e) }

    private fun ParsedFeed.rights() = Rights(copyright, null, listOf(author, "streamed from the publisher").filter { it.isNotBlank() }.joinToString(", "))
    private fun ParsedFeed.series(url: String, id: String = id(url)) = AudioSeries(
        id, title, description = description, artistId = "by/" + author.ifEmpty { title }.lowercase(), artistName = author.ifEmpty { title }, artworkUrl = artwork, kind = SeriesKind.PODCAST, language = contentLanguage(),
        trackCount = episodes.size, durationMs = episodes.sumOf { it.durationMs }, categoryIds = listOf(CategoryIds.PODCASTS) + listOfNotNull(when (contentLanguage()) { ContentLanguage.HINDI -> CategoryIds.HINDI; ContentLanguage.ENGLISH -> CategoryIds.ENGLISH; else -> null }), sourceUrl = website, rights = rights(), publishedAt = episodes.maxOfOrNull { it.publishedAt } ?: 0,
    )
    private fun ParsedFeed.contentLanguage() = ContentLanguage.of(language.substringBefore('-').substringBefore('_'))

    override suspend fun series(id: String) = url(id).let { load(it).series(it, id) }

    override suspend fun tracks(seriesId: String): List<AudioTrack> {
        val feed = load(url(seriesId))
        return feed.episodes.mapIndexed { i, e ->
            AudioTrack("$seriesId/${e.id}", seriesId, feed.title, i + 1, e.title, "", "by/" + feed.author.ifEmpty { feed.title }.lowercase(), feed.author.ifEmpty { feed.title }, e.durationMs, e.artwork ?: feed.artwork, TrackKind.DISCOURSE, feed.contentLanguage(),
                available = e.url != null, rights = feed.rights(), streamType = e.streamType, publishedAt = e.publishedAt.coerceAtLeast(1))
        }
    }

    /** Subscribed feeds are stored locally, where the repository searches them. */
    override suspend fun search(request: SearchRequest) = ProviderPage()

    override suspend fun resolveStream(trackId: String): StreamResult {
        val wanted = trackId.substringAfter('/')
        val url = load(url(trackId.substringBefore('/')), until = { f -> f.episodes.any { it.id == wanted } }).episodes.firstOrNull { it.id == wanted }?.url
        return if (url == null) StreamResult.Unavailable("The publisher no longer offers this episode over a secure connection") else StreamResult.Available(url)
    }

    private companion object { const val FOUND = "d."; const val FRESH_MS = 10 * 60_000L; const val FEED_MS = 12_000L; const val HOME_MS = 60_000L; const val PARALLEL = 4; const val MAX_PAGES = 10; const val MAX_BYTES = 15_000_000L; const val ACCEPT = "application/rss+xml, application/atom+xml, application/xml;q=0.9, text/xml;q=0.8, */*;q=0.1" }
}
