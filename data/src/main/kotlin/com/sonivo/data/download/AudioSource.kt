package com.sonivo.data.download

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.sonivo.core.model.CatalogRepository
import com.sonivo.core.model.StreamResult
import com.sonivo.data.db.DownloadDao
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/** The provider says this track can't be played; retrying won't help. */
class TrackUnavailableException(reason: String) : IOException(reason)

/** Turns `sonivo://track/<id>` into the downloaded file or a fresh stream URL at the moment it is opened, so expired URLs are never reused. */
@Singleton
@OptIn(UnstableApi::class)
class AudioSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val catalog: CatalogRepository,
    private val downloads: DownloadDao,
    client: OkHttpClient,
) {
    private val network = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(client).setUserAgent("Sonivo Android"))
    private val cacheDelegate = lazy { SimpleCache(File(context.cacheDir, "stream"), LeastRecentlyUsedCacheEvictor(CACHE_BYTES), StandaloneDatabaseProvider(context)) }
    private val cache by cacheDelegate

    val playback: DataSource.Factory = ResolvingDataSource.Factory(
        DataSource.Factory { CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(network).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR).createDataSource() },
    ) { spec -> trackId(spec.uri)?.let { id -> spec.buildUpon().setUri(runBlocking { resolve(id) }).setKey(id).build() } ?: spec }

    /** Not cached: a download already ends up on disk. */
    val direct: DataSource.Factory get() = network

    private suspend fun resolve(trackId: String): Uri {
        downloads.get(trackId)?.path?.let(::File)?.takeIf { it.exists() }?.let { return Uri.fromFile(it) }
        return when (val r = catalog.stream(trackId)) {
            is StreamResult.Available -> Uri.parse(r.url)
            is StreamResult.Unavailable -> throw TrackUnavailableException(r.reason)
        }
    }

    suspend fun cacheBytes(): Long = withContext(Dispatchers.IO) { cache.cacheSpace }
    suspend fun clearCache() = withContext(Dispatchers.IO) { cache.keys.toList().forEach(cache::removeResource) }

    companion object {
        const val CACHE_BYTES = 256L * 1024 * 1024
        fun uri(trackId: String): Uri = Uri.Builder().scheme("sonivo").authority("track").appendPath(trackId).build()
        fun trackId(uri: Uri): String? = if (uri.scheme == "sonivo" && uri.authority == "track") uri.lastPathSegment else null
    }
}
