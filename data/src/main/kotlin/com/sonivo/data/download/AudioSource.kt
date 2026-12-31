package com.sonivo.data.download

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.sonivo.core.model.AudioStreamRepository
import com.sonivo.core.model.CatalogException
import com.sonivo.core.model.StreamResult
import com.sonivo.core.network.BusyException
import com.sonivo.core.network.SecureHttp
import com.sonivo.data.db.DownloadDao
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient

/** The source says this track can't be played; retrying won't help. */
class TrackUnavailableException(reason: String) : IOException(reason)

/**
 * Turns `sonivo://track/<id>` into the downloaded file or the source's stream address at the moment it is opened.
 * Streams are only buffered in memory: nothing of them is written to disk.
 */
@Singleton
@OptIn(UnstableApi::class)
class AudioSource @Inject constructor(@ApplicationContext context: Context, private val streams: AudioStreamRepository, private val downloads: DownloadDao, private val client: OkHttpClient) {
    private class Resolved(val uri: Uri, val at: Long)
    private val resolved = ConcurrentHashMap<String, Resolved>()
    /** The last address that a source gave, for the case that it is too busy to repeat it. */
    private val last = ConcurrentHashMap<String, Uri>()
    private val network = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(SecureHttp.audioClient(client)).setUserAgent(SecureHttp.USER_AGENT))

    val playback: DataSource.Factory = ResolvingDataSource.Factory(network) { spec -> trackId(spec.uri)?.let { spec.withUri(address(it)) } ?: spec }
    val direct: DataSource.Factory get() = network
    /** Covers for the notification. */
    val pictures: DataSource.Factory = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(SecureHttp.imageClient(client)).setUserAgent(SecureHttp.USER_AGENT))

    /** HLS asks for the same playlist every few seconds, and seeking opens the stream again: the source is not asked each time. */
    private fun address(trackId: String): Uri {
        // Never remembered: the listener may delete the file at any time.
        runBlocking { downloads.get(trackId) }?.path?.let(::File)?.takeIf { it.exists() }?.let { return Uri.fromFile(it) }
        val now = System.nanoTime() / 1_000_000
        resolved[trackId]?.takeIf { now - it.at < REUSE_MS }?.let { return it.uri }
        return runBlocking { resolve(trackId) }.also { resolved.keys.retainAll { k -> now - (resolved[k]?.at ?: 0) < REUSE_MS }; resolved[trackId] = Resolved(it, now); if (last.size > 200) last.clear(); last[trackId] = it }
    }

    /** Connections of a network that is gone would only run into their time limit. */
    fun dropConnections() = client.connectionPool.evictAll()

    /** After a failure the address may have expired, so the next attempt asks the source again. */
    fun forget(trackId: String) { resolved.remove(trackId) }

    private suspend fun resolve(trackId: String): Uri {
        val r = try { streams.stream(trackId) } catch (e: BusyException) { return last[trackId] ?: throw IOException("The source is busy") } catch (e: CatalogException) { return last[trackId] ?: throw TrackUnavailableException(e.message ?: "Unavailable") } catch (e: IOException) { throw IOException("The source couldn't be reached", e) }
        return when (r) {
            is StreamResult.Available -> Uri.parse(r.url)
            is StreamResult.Unavailable -> throw TrackUnavailableException(r.reason)
        }
    }

    companion object {
        private const val REUSE_MS = 10 * 60_000L
        fun uri(trackId: String): Uri = Uri.Builder().scheme("sonivo").authority("track").appendPath(trackId).build()
        fun trackId(uri: Uri): String? = if (uri.scheme == "sonivo" && uri.authority == "track") uri.lastPathSegment else null
    }
}
