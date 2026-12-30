package com.sonivo.audio

import android.content.Context
import com.sonivo.core.model.*
import com.sonivo.provider.mock.MockProvider
import com.sonivo.provider.oshoworld.OshoWorldProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.OkHttpClient

/** Debug builds can switch between the sample catalog and the real provider, and simulate failures. */
@Singleton
class SwitchableProvider @Inject constructor(@ApplicationContext context: Context, client: OkHttpClient) : AudioCatalogProvider {
    private val prefs = context.getSharedPreferences("developer", Context.MODE_PRIVATE)
    val mock = MockProvider(context)
    val live = OshoWorldProvider(client, OshoWorldProvider.Config(BuildConfig.OSHOWORLD_FEED_URL, BuildConfig.OSHOWORLD_MEDIA_URL, downloadsPermitted = BuildConfig.OSHOWORLD_DOWNLOADS, accessToken = BuildConfig.OSHOWORLD_TOKEN))
    val liveConfigured = BuildConfig.OSHOWORLD_FEED_URL.isNotEmpty()
    var useLive: Boolean
        get() = prefs.getBoolean("live", false)
        set(v) = prefs.edit().putBoolean("live", v).apply()
    @Volatile var failStreams = false
    private val active: AudioCatalogProvider get() = if (useLive) live else mock

    override val info get() = active.info
    override suspend fun getCategories() = active.getCategories()
    override suspend fun getArtists() = active.getArtists()
    override suspend fun getSeriesPage(page: Int) = active.getSeriesPage(page)
    override suspend fun getSeries(id: String) = active.getSeries(id)
    override suspend fun getTracks(seriesId: String) = active.getTracks(seriesId)
    override suspend fun search(query: String) = active.search(query)
    override suspend fun getTranscript(trackId: String) = active.getTranscript(trackId)
    override suspend fun getStreamUrl(trackId: String): StreamResult = if (failStreams) StreamResult.Available("https://127.0.0.1:9/unreachable") else active.getStreamUrl(trackId)
}

@Module
@InstallIn(SingletonComponent::class)
object ProviderModule { @Provides fun provider(p: SwitchableProvider): AudioCatalogProvider = p }
