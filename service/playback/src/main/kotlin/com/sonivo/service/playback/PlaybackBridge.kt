package com.sonivo.service.playback

import com.sonivo.core.model.AudioTrack
import com.sonivo.core.model.SleepTimerState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlaying(val track: AudioTrack, val isPlaying: Boolean, val progress: Float)

/** State shared between the service and the UI, which run in the same process. Everything else goes through the media session. */
@Singleton
class PlaybackBridge @Inject constructor() {
    val sleepTimer = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    /** Device the user picked, or null for Android's own choice. */
    val preferredDevice = MutableStateFlow<Int?>(null)
    /** The service is retrying after a network failure. */
    val recovering = MutableStateFlow(false)
    /** The last error can't be repaired by trying again. The media session only carries the first cause of an error, so the reason travels here. */
    @Volatile var unavailable = false
    /** Two tracks are audible at once right now. */
    val crossfading = MutableStateFlow(false)
    internal val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()
    val serviceRunning = MutableStateFlow(false)
    /** Tracks in the queue that was saved last time, once it is loaded; null before that. */
    internal val restored = MutableStateFlow<Int?>(null)
    /** Set while the service runs, see [com.sonivo.core.model.PlayerController.forget]. */
    internal var onForget: (suspend () -> Unit)? = null
    /** Writes the queue down again, whatever was stored. */
    internal var queueSize: (() -> Int)? = null
    internal var onQueueChanged: (suspend () -> Unit)? = null
}
