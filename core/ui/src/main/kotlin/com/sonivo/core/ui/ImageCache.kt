package com.sonivo.core.ui

import android.content.Context
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Covers that were loaded from the sources. */
object ImageCache {
    suspend fun bytes(context: Context): Long = withContext(Dispatchers.IO) { SingletonImageLoader.get(context).diskCache?.size ?: 0 }
    suspend fun clear(context: Context) = withContext(Dispatchers.IO) { SingletonImageLoader.get(context).run { diskCache?.clear(); memoryCache?.clear() }; Unit }
}
