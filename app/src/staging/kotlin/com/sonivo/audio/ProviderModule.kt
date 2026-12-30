package com.sonivo.audio

import androidx.compose.runtime.Composable
import com.sonivo.core.model.AudioCatalogProvider
import com.sonivo.provider.oshoworld.OshoWorldProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object ProviderModule {
    @Provides @Singleton
    fun provider(client: OkHttpClient): AudioCatalogProvider =
        OshoWorldProvider(client, OshoWorldProvider.Config(BuildConfig.OSHOWORLD_FEED_URL, BuildConfig.OSHOWORLD_MEDIA_URL, downloadsPermitted = BuildConfig.OSHOWORLD_DOWNLOADS, accessToken = BuildConfig.OSHOWORLD_TOKEN))
}

/** Developer tools exist only in debug builds. */
object DeveloperTools { const val available = false; fun install() = Unit; @Composable fun Screen() = Unit }
