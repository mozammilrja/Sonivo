package com.sonivo.service.playback

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Overlapping crossfade. ExoPlayer plays one item at a time, so a second, silent player gets the end of the current track ready.
 * When the overlap starts, it plays that end while the main player already moves on. Queue, session and notification stay with the
 * main player. If the second player isn't ready in time, nothing overlaps and the caller fades out and in instead.
 */
@OptIn(UnstableApi::class)
class Crossfader(private val state: MutableStateFlow<Boolean>, private val create: () -> ExoPlayer) {
    private var tail: ExoPlayer? = null
    private var item: String? = null
    /** True while [tick] itself moves the main player to the next track. */
    var handingOver = false; private set
    val active get() = state.value

    /** Called ten times a second. Returns true while it controls the volume of [main]. */
    fun tick(main: ExoPlayer, fadeMs: Long, wanted: Boolean, gain: Float, onHandOver: () -> Unit): Boolean {
        val t = tail
        if (active && t != null) {
            val left = (t.duration - t.currentPosition).coerceAtLeast(0)
            if (t.playbackState == Player.STATE_ENDED || t.playbackState == Player.STATE_IDLE || left < 60 || fadeMs <= 0) { stop(); return false }
            val out = (left.toFloat() / fadeMs).coerceIn(0f, 1f)
            // Equal power: the sum keeps the same loudness in the middle.
            t.volume = kotlin.math.sqrt(out) * gain
            main.volume = kotlin.math.sqrt(1 - out).coerceAtLeast(.02f) * gain
            return true
        }
        val left = main.duration - main.currentPosition
        val id = main.currentMediaItem?.mediaId
        if (!wanted || left > fadeMs + LEAD_MS || id == null) { if (t != null) stop(); return false }
        if (t == null || item != id) {
            if (left < fadeMs + 500) return false
            stop(); item = id
            tail = create().apply { volume = 0f; setMediaItem(main.currentMediaItem!!, main.duration - fadeMs); prepare() }
            return false
        }
        if (left > fadeMs || t.playbackState != Player.STATE_READY) return false
        // Start silently and hand over once sound really flows, so there is no hole between the two.
        if (!t.playWhenReady) { t.play(); return false }
        if (!t.isPlaying || t.currentPosition <= t.duration - fadeMs) return false
        onHandOver()
        state.value = true
        t.volume = gain
        handingOver = true
        try { main.seekToNextMediaItem(); main.volume = .02f } finally { handingOver = false }
        return true
    }

    fun stop() { tail?.release(); tail = null; item = null; state.value = false }

    private companion object { const val LEAD_MS = 8_000L }
}
