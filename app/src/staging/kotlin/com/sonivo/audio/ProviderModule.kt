package com.sonivo.audio

import android.content.Context
import androidx.compose.runtime.Composable
import com.sonivo.core.model.FeedStore
import com.sonivo.core.model.PodcastSubscriptions
import com.sonivo.core.model.ProviderRegistry
import com.sonivo.core.model.VideoSource
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import com.sonivo.provider.online.PodcastProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object ProviderModule {
    @Provides @Singleton fun policy() = UrlPolicy("127.0.0.1")
    @Provides @Singleton fun podcasts(client: OkHttpClient, policy: UrlPolicy, feeds: FeedStore) = PodcastProvider(ProviderHttp(client, policy, pauseMs = 50, parallel = 4, timeoutMs = 30_000), policy, feeds)
    @Provides fun subscriptions(p: PodcastProvider): PodcastSubscriptions = p
    @Provides @Singleton fun registry(client: OkHttpClient, policy: UrlPolicy, podcasts: PodcastProvider, feeds: FeedStore) = onlineProviders(client, policy, podcasts, feeds).let { l -> ProviderRegistry(BuildConfig.RELEASE_SOURCES.split(',').toSet()) { l } }
    @Provides @Singleton fun videos(client: OkHttpClient, @ApplicationContext context: Context): VideoSource = youTube(client, context)
}

/** Developer tools exist only in debug builds. */
object DeveloperTools { const val available = false; fun install() = Unit; @Composable fun Screen() = Unit }
