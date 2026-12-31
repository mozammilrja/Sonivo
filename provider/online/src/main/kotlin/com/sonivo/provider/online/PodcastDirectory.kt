package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Finds podcasts by name in Podcast Index. Its search is open to apps without a key, for single questions and under the app's own name.
 * It is a source of its own, because it receives what the listener searches for, which [PodcastProvider] never does. Reading and playing
 * the feeds is left to that one.
 */
class PodcastDirectory(private val http: ProviderHttp, private val policy: UrlPolicy, private val podcasts: PodcastProvider, private val store: FeedStore, private val address: String = "https://api.podcastindex.org/") : AudioProvider {
    override val info = ProviderInfo("directory", "Podcast directory", "Finds podcasts by name", "Search: Podcast Index (podcastindex.org). Episodes stream directly from their publishers.", "https://podcastindex.org",
        licensing = "The directory is free to use. Each publisher's terms apply.")

    /** A directory has no home page: nobody ranks its podcasts for apps without a key. */
    override suspend fun home() = ProviderHome(emptyList())
    override suspend fun categories() = emptyList<AudioCategory>()

    override suspend fun search(request: SearchRequest): ProviderPage {
        val words = request.query.trim().take(100)
        // It doesn't state languages, so it can't promise one.
        if (words.isEmpty() || request.page > 0 || request.language != null || request.type == AudioType.MUSIC || request.type == AudioType.RADIO) return ProviderPage()
        val found = parse(http.get(address.toHttpUrl().newBuilder().addPathSegment("search").addQueryParameter("term", words).build())).obj()?.get("results").list()
        val mine = store.feeds().first().map { it.url }.toSet() // found on the phone already
        return ProviderPage(found.mapNotNull { x ->
            val url = policy.secured(x["feedUrl"].text())?.takeIf { it.length < 1_000 && it !in mine } ?: return@mapNotNull null
            val title = plain(x["collectionName"].text()).ifEmpty { return@mapNotNull null }; val by = plain(x["artistName"].text()).ifEmpty { title }
            AudioSeries(podcasts.publicId(url), title, artistId = "by/" + by.lowercase(), artistName = by, artworkUrl = policy.secured(x["artworkUrl600"].text()), kind = SeriesKind.PODCAST, rights = Rights(attribution = "$by, streamed from the publisher"))
        }.distinctBy { it.id }.take(30))
    }

    override suspend fun series(id: String) = podcasts.series(id)
    override suspend fun tracks(seriesId: String) = podcasts.tracks(seriesId)
    override suspend fun resolveStream(trackId: String) = podcasts.resolveStream(trackId)
}
