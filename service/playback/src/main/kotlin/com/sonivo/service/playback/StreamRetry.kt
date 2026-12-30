package com.sonivo.service.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import com.sonivo.core.network.UnexpectedContentException
import com.sonivo.core.network.UnsafeUrlException
import com.sonivo.data.download.AudioSource
import com.sonivo.data.download.TrackUnavailableException
import java.io.IOException

/**
 * Repeats failed network requests while the player keeps buffering. That way pause and next keep working during a gap, and the
 * phone stays awake until the stream is back. [onFailure] gets the track whose address should be
 * asked for again, or null when only a part of a stream failed.
 */
@OptIn(UnstableApi::class)
class StreamRetry(private val onFailure: (String?) -> Unit) : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorInfo): Long {
        val d = delay(info.exception, info.errorCount)
        if (d != C.TIME_UNSET) onFailure(AudioSource.trackId(info.loadEventInfo.dataSpec.uri))
        return d
    }

    override fun getMinimumLoadableRetryCount(dataType: Int) = RETRIES

    companion object {
        const val RETRIES = 6

        /** What a repetition can't change is reported at once: unavailable tracks, unsafe addresses, web pages instead of audio. */
        fun delay(error: IOException, count: Int): Long {
            val causes = generateSequence<Throwable>(error) { it.cause }.toList()
            if (causes.any { it is TrackUnavailableException || it is UnsafeUrlException || it is UnexpectedContentException } || causes.none { it is HttpDataSource.HttpDataSourceException || it is IOException && it.javaClass == IOException::class.java }) return C.TIME_UNSET
            val status = causes.firstNotNullOfOrNull { (it as? HttpDataSource.InvalidResponseCodeException)?.responseCode } ?: 0
            // A refused address may have expired, so it gets one fresh try. 416 means that the end was already reached.
            if (status == 416 || status in 400..499 && status != 408 && status != 429 && count > 1) return C.TIME_UNSET
            return if (count > RETRIES) C.TIME_UNSET else minOf(1_000L shl (count - 1), 5_000L)
        }
    }
}
