package com.sonivo.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class OutputKind { PHONE, BLUETOOTH, WIRED, USB, OTHER }
data class OutputDevice(val id: Int, val name: String, val kind: OutputKind, val active: Boolean)

/** What the screens use to control playback; the implementation talks to the media session. */
interface PlayerController {
    val state: StateFlow<PlayerState>
    val sleepTimer: StateFlow<SleepTimerState>
    val outputs: Flow<List<OutputDevice>>
    /** Position in milliseconds, updated twice a second while someone collects it. */
    val position: Flow<Long>
    fun play(tracks: List<AudioTrack>, index: Int = 0, contextTitle: String = "", shuffle: Boolean = false)
    fun togglePlay()
    fun next()
    /** Starts the track again when it has run for a while. */
    fun previous()
    /** Always the track before, as a swipe to its cover promises. */
    fun previousTrack() = previous()
    fun seekTo(ms: Long)
    fun seekBy(deltaMs: Long)
    fun setSpeed(speed: Float)
    fun toggleShuffle()
    fun cycleRepeat()
    fun retry()
    fun addToQueue(tracks: List<AudioTrack>)
    fun skipToQueueIndex(index: Int)
    fun moveQueueItem(from: Int, to: Int)
    fun removeQueueItem(index: Int)
    fun clearUpNext()
    fun setSleepTimer(minutes: Int)
    fun sleepAtEndOfTrack()
    fun cancelSleepTimer()
    fun selectOutput(id: Int)
    /** Forgets where the listener stopped: a paused queue is emptied, and what is playing now writes nothing down until something else starts. */
    suspend fun forget()
    /** Takes a removed series out of the queue; only the track that is playing stays. */
    suspend fun drop(seriesId: String)
}
