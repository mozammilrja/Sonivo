package com.sonivo.audio

import android.content.Context
import com.sonivo.core.model.AudioProvider
import com.sonivo.core.model.FeedStore
import com.sonivo.core.model.PodcastSubscriptions
import com.sonivo.core.model.ProviderRegistry
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import com.sonivo.core.model.StreamResult
import com.sonivo.core.model.VideoSource
import com.sonivo.provider.mock.MockProvider
import com.sonivo.provider.online.PodcastProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.OkHttpClient

private class OffByDefault(p: AudioProvider) : AudioProvider by p { override val info = p.info.copy(onByDefault = false) }

/** The sample catalog, which can pretend that its streams are broken. */
@Singleton
class SampleProvider @Inject constructor(@ApplicationContext context: Context) : AudioProvider by MockProvider(context) {
    private val mock = MockProvider(context)
    @Volatile var failStreams = false
    /** Tests can put their own address behind a track. */
    val streams = java.util.concurrent.ConcurrentHashMap<String, () -> StreamResult>()
    @Volatile var failCatalog = false
    override suspend fun home() = if (failCatalog) throw java.io.IOException("Switched off by a test") else mock.home()
    override suspend fun search(request: com.sonivo.core.model.SearchRequest) = if (failCatalog) throw java.io.IOException("Switched off by a test") else mock.search(request)
    override suspend fun resolveStream(trackId: String): StreamResult = streams[trackId]?.invoke() ?: if (failStreams) StreamResult.Available("https://sonivo.invalid/unreachable") else mock.resolveStream(trackId)
}

/** YouTube as in every other build; tests can put their own answers in its place. */
class TestableVideos(private val real: VideoSource) : VideoSource {
    @Volatile var fake: VideoSource? = null
    private val now get() = fake ?: real
    override val access get() = now.access
    override val topics get() = now.topics
    override fun query(section: com.sonivo.core.model.HomeSectionType) = now.query(section)
    override suspend fun section(type: com.sonivo.core.model.HomeSectionType, region: String, page: String?) = now.section(type, region, page)
    override suspend fun artists() = now.artists()
    override suspend fun search(query: String, region: String, language: String?, page: String?) = now.search(query, region, language, page)
    override suspend fun videos(ids: List<String>) = now.videos(ids)
    override suspend fun channel(id: String) = now.channel(id)
    override suspend fun uploads(channel: com.sonivo.core.model.VideoChannel, page: String?) = now.uploads(channel, page)
    override suspend fun playlists(channelId: String) = now.playlists(channelId)
    override suspend fun playlist(id: String, page: String?) = now.playlist(id, page)
    override suspend fun labelPlaylists() = now.labelPlaylists()
    override suspend fun searchChannels(query: String) = now.searchChannels(query)
    override suspend fun searchPlaylists(query: String) = now.searchPlaylists(query)
}

@Module
@InstallIn(SingletonComponent::class)
object ProviderModule {
    @Provides @Singleton fun policy() = UrlPolicy("127.0.0.1")
    @Provides @Singleton fun podcasts(client: OkHttpClient, policy: UrlPolicy, feeds: FeedStore) = PodcastProvider(ProviderHttp(client, policy, pauseMs = 50, parallel = 4, timeoutMs = 30_000), policy, feeds)
    @Provides fun subscriptions(p: PodcastProvider): PodcastSubscriptions = p
    /** The same sources and defaults as in a staging build. The sample catalogue is for tests and stays off until it is switched on. */
    @Provides @Singleton fun registry(client: OkHttpClient, policy: UrlPolicy, podcasts: PodcastProvider, feeds: FeedStore, sample: SampleProvider) =
        (onlineProviders(client, policy, podcasts, feeds, all = true) + OffByDefault(sample)).let { l -> ProviderRegistry(BuildConfig.RELEASE_SOURCES.split(',').toSet()) { l } }
    @Provides @Singleton fun testableVideos(client: OkHttpClient, @ApplicationContext context: Context) = TestableVideos(youTube(client, context))
    @Provides fun videos(v: TestableVideos): VideoSource = v
}
