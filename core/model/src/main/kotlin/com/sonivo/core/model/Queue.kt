package com.sonivo.core.model

/** Decides what the sleep timer does. Kept free of Android so it can be tested with a fake clock. */
sealed interface SleepTimerState {
    data object Off : SleepTimerState
    data class Until(val endsAt: Long, val minutes: Int) : SleepTimerState
    data object EndOfTrack : SleepTimerState
}

data class PlayerState(
    val current: AudioTrack? = null,
    val contextTitle: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val error: String? = null,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val shuffle: Boolean = false,
    val repeat: RepeatSetting = RepeatSetting.OFF,
    val queue: List<AudioTrack> = emptyList(),
    val index: Int = -1,
    /** Positions in [queue] in the order they will play. */
    val following: List<Int> = if (index < 0) emptyList() else (index + 1 until queue.size).toList(),
    /** Position in [queue] of the track played before this one; -1 at the beginning. */
    val before: Int = index - 1,
    /** Position in [queue] of the one after it, which with "repeat all" can be the first again; -1 at the end. */
    val after: Int = following.firstOrNull() ?: -1,
    /** False until the player is connected and has loaded its queue: before that, "nothing is playing" isn't known yet. */
    val known: Boolean = true,
) {
    val upNext: List<AudioTrack> get() = following.mapNotNull(queue::getOrNull)
    val previous: AudioTrack? get() = if (index < 0 || before == index) null else queue.getOrNull(before)
    val next: AudioTrack? get() = if (index < 0 || after == index) null else queue.getOrNull(after)
    val isLive: Boolean get() = current?.kind == TrackKind.RADIO
    val isDiscourse: Boolean get() = current?.kind == TrackKind.DISCOURSE
}

object PlaybackRules {
    const val REWIND_MS = 15_000L
    const val FORWARD_MS = 30_000L
    /** Pressing previous after this restarts the track instead. */
    const val RESTART_THRESHOLD_MS = 3_000L
    val SPEEDS = listOf(0.8f, 1.0f, 1.2f, 1.5f, 1.8f, 2.0f)
    val TIMER_MINUTES = listOf(5, 15, 30, 45, 60)

    /** A track counts as finished in its last 15 seconds (or last 2 %), so it doesn't resume into silence. */
    fun isCompleted(positionMs: Long, durationMs: Long) = durationMs > 0 && positionMs >= durationMs - maxOf(15_000L.coerceAtMost(durationMs / 10), durationMs / 50)

    fun speedFor(track: AudioTrack?, discourseSpeed: Float) = if (track?.kind == TrackKind.DISCOURSE) discourseSpeed else 1f

    /** Volume at the edges of a music track when no overlapping crossfade is running. A track the user started begins at full volume. */
    fun fadeVolume(positionMs: Long, durationMs: Long, fadeMs: Long, fadeIn: Boolean, fadeOut: Boolean): Float {
        if (fadeMs <= 0 || durationMs <= fadeMs * 2) return 1f
        val start = if (fadeIn) positionMs.toFloat() / fadeMs else 1f
        val end = if (fadeOut) (durationMs - positionMs).toFloat() / fadeMs else 1f
        return minOf(1f, start, end).coerceIn(0.02f, 1f)
    }

    fun speedLabel(speed: Float): String = if (speed == 1f) "1.0x" else "${speed}x"
}
