package com.sonivo.core.ui

import android.content.Context
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Covers that were loaded from the sources. */
object ImageCache {
    private val YOUTUBE = listOf("ytimg.com", "ggpht.com", "googleusercontent.com")
    /** YouTube's pictures may only be kept for a limited time, so they never reach the disk. */
    fun fromYouTube(url: String) = url.substringAfter("://").substringBefore('/').let { host -> YOUTUBE.any { host == it || host.endsWith(".$it") } }
    fun forgetShown(context: Context) { SingletonImageLoader.get(context).memoryCache?.clear() }

    suspend fun bytes(context: Context): Long = withContext(Dispatchers.IO) { SingletonImageLoader.get(context).diskCache?.size ?: 0 }
    /** The covers of a removed podcast. */
    suspend fun forget(context: Context, urls: List<String>) = withContext(Dispatchers.IO) { SingletonImageLoader.get(context).run { urls.forEach { diskCache?.remove(it) }; memoryCache?.clear() }; Unit }
    suspend fun clear(context: Context) = withContext(Dispatchers.IO) { SingletonImageLoader.get(context).run { diskCache?.clear(); memoryCache?.clear() }; Unit }
}
