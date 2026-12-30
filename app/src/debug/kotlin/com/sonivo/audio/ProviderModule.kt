package com.sonivo.audio

import android.content.Context
import com.sonivo.core.model.AudioProvider
import com.sonivo.core.model.FeedStore
import com.sonivo.core.model.PodcastSubscriptions
import com.sonivo.core.model.ProviderRegistry
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import com.sonivo.core.model.StreamResult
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

@Module
@InstallIn(SingletonComponent::class)
object ProviderModule {
    @Provides @Singleton fun policy() = UrlPolicy("127.0.0.1")
    @Provides @Singleton fun podcasts(client: OkHttpClient, policy: UrlPolicy, feeds: FeedStore) = PodcastProvider(ProviderHttp(client, policy, pauseMs = 50, parallel = 4), policy, feeds)
    @Provides fun subscriptions(p: PodcastProvider): PodcastSubscriptions = p
    /** Debug builds start with the sample catalog; the real sources can be switched on under Audio Sources. */
    @Provides @Singleton fun registry(client: OkHttpClient, policy: UrlPolicy, podcasts: PodcastProvider, sample: SampleProvider) =
        (listOf<AudioProvider>(sample) + onlineProviders(client, policy, podcasts, all = true).map(::OffByDefault)).let { l -> ProviderRegistry { l } }
}
