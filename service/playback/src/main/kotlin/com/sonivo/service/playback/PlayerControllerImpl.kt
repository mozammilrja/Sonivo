package com.sonivo.service.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.sonivo.core.model.*
import com.sonivo.core.ui.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.guava.await

@Singleton
class PlayerControllerImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val bridge: PlaybackBridge, private val library: LibraryRepository, private val settings: SettingsRepository,
) : PlayerController {
    private val scope = MainScope()
    private val mutable = MutableStateFlow(PlayerState(known = false))
    override val state: StateFlow<PlayerState> = mutable.asStateFlow()
    override val sleepTimer: StateFlow<SleepTimerState> = bridge.sleepTimer
    private var controller: Deferred<MediaController>? = null

    init { scope.launch { merge(bridge.recovering, bridge.restored).collect { ready()?.let(::publish) } } }

    /** Called when the UI becomes visible. */
    fun connect() { connection() }

    /** Lets the service stop by itself once nothing is playing and no screen is visible. */
    fun disconnect() {
        val c = controller ?: return
        controller = null
        // "Play" may still wait for the connection when the app is left at once; it is carried out first.
        val waiting = commands.toList()
        scope.launch { waiting.joinAll(); runCatching { c.await().release() } }
    }
    private val commands = mutableSetOf<Job>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun ready(): MediaController? = controller?.takeIf { it.isCompleted && !it.isCancelled && it.getCompletionExceptionOrNull() == null }?.getCompleted()

    private fun connection(): Deferred<MediaController> = controller ?: scope.async {
        val c = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java)))
            .setListener(object : MediaController.Listener { override fun onDisconnected(controller: MediaController) { if (ready() === controller) this@PlayerControllerImpl.controller = null } }).buildAsync().await()
        c.addListener(object : Player.Listener { override fun onEvents(player: Player, events: Player.Events) = publish(c) })
        publish(c)
        c
    }.also { controller = it }

    private fun run(block: suspend (MediaController) -> Unit) {
        val first = connection()
        val job = scope.launch {
            val c = await(first) ?: run { if (controller === first) controller = null; await(connection()) }
            if (c == null) { controller = null; mutable.update { it.copy(error = context.getString(R.string.playback_couldnt_be_started), known = true) } } else block(c)
        }
        commands += job
        job.invokeOnCompletion { commands -= job }
    }
    /** Null when Android refused the connection. A failed one must not be kept, or every later command would fail too. */
    private suspend fun await(c: Deferred<MediaController>): MediaController? = try { c.await() } catch (e: CancellationException) { currentCoroutineContext().ensureActive(); null } catch (_: Exception) { null }

    private var queueKey: Any? = null
    private var queue: List<AudioTrack> = emptyList()
    private var followingKey: Any? = null
    private var following: List<Int> = emptyList()

    /** What really comes next, also in shuffle order. */
    private fun following(c: MediaController): List<Int> {
        val key = Triple(c.currentTimeline, c.currentMediaItemIndex, c.shuffleModeEnabled)
        if (key == followingKey) return following
        followingKey = key
        var i = c.currentMediaItemIndex
        following = if (c.mediaItemCount == 0) emptyList() else buildList { while (size < c.mediaItemCount) { i = c.currentTimeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled); if (i == C.INDEX_UNSET) break; add(i) } }
        return following
    }

    private fun publish(c: MediaController) {
        val timeline = c.currentTimeline
        if (timeline != queueKey) { queueKey = timeline; queue = (0 until c.mediaItemCount).mapNotNull { MediaItems.track(c.getMediaItemAt(it)) } }
        val track = MediaItems.track(c.currentMediaItem)
        val recovering = bridge.recovering.value
        mutable.value = PlayerState(
            track, MediaItems.context(c.currentMediaItem).ifEmpty { track?.seriesTitle.orEmpty() }, c.isPlaying,
            isBuffering = c.playWhenReady && (recovering || c.playbackState == Player.STATE_BUFFERING),
            error = c.playerError?.takeIf { !recovering }?.let(::describe),
            durationMs = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: track?.durationMs ?: 0,
            speed = c.playbackParameters.speed, shuffle = c.shuffleModeEnabled, repeat = PlaybackService.repeatOf(c.repeatMode), queue = queue, index = c.currentMediaItemIndex.takeIf { track != null } ?: -1, following = following(c), before = c.previousMediaItemIndex, after = c.nextMediaItemIndex, known = track != null || bridge.restored.value != null,
        )
    }

    private fun describe(e: PlaybackException): String = when {
        bridge.unavailable -> context.getString(R.string.the_source_doesnt_offer_this_audio)
        e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED || e.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED -> context.getString(R.string.this_audio_format_cant_be_played)
        else -> context.getString(R.string.the_connection_was_interrupted)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val position: Flow<Long> = state.map { it.current?.id to it.isPlaying }.distinctUntilChanged().flatMapLatest {
        flow { while (true) { emit(ready()?.currentPosition ?: 0L); delay(500) } }
    }.flowOn(Dispatchers.Main.immediate) // the media controller only answers on the main thread, whoever collects

    override fun play(tracks: List<AudioTrack>, index: Int, contextTitle: String, shuffle: Boolean) {
        val wanted = tracks.getOrNull(index)
        val playable = tracks.filter { it.available }
        if (playable.isEmpty()) return
        run { c ->
            val start = if (shuffle) playable.indices.random() else playable.indexOfFirst { it.id == wanted?.id }.coerceAtLeast(0)
            val first = playable[start]
            val from = if (first.kind == TrackKind.DISCOURSE) library.resumePosition(first.id) else 0L
            c.shuffleModeEnabled = shuffle
            c.setMediaItems(playable.map { MediaItems.of(context, it, contextTitle) }, start, from)
            c.prepare(); c.play()
        }
    }
    override fun togglePlay() = run { c ->
        if (c.isPlaying || (c.playWhenReady && (c.playbackState == Player.STATE_BUFFERING || bridge.recovering.value))) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition(c.currentMediaItemIndex)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }
    /** By position: right after a new queue was set, the controller doesn't know yet that "next" is allowed and would ignore it. */
    override fun next() = run { if (it.hasNextMediaItem()) it.seekToDefaultPosition(it.nextMediaItemIndex) else it.seekToNext() }
    override fun previous() = run { it.seekToPrevious() }
    override fun previousTrack() = run { if (it.hasPreviousMediaItem()) it.seekToDefaultPosition(it.previousMediaItemIndex) else it.seekToPrevious() }
    override fun seekTo(ms: Long) = run { if (it.isCurrentMediaItemSeekable) it.seekTo(ms) }
    override fun seekBy(deltaMs: Long) = run { c -> if (c.isCurrentMediaItemSeekable) c.seekTo((c.currentPosition + deltaMs).coerceIn(0, c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)) }
    override fun setSpeed(speed: Float) { scope.launch { settings.update { it.copy(discourseSpeed = speed) } } }
    override fun toggleShuffle() = run { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    override fun cycleRepeat() = run { c -> c.repeatMode = PlaybackService.repeatMode(RepeatSetting.entries.let { e -> e[(PlaybackService.repeatOf(c.repeatMode).ordinal + 1) % e.size] }) }
    override fun retry() = run { it.prepare(); it.play() }
    override fun addToQueue(tracks: List<AudioTrack>) = run { c ->
        // Right after the start the saved queue is still being loaded; adding to an empty one would replace it.
        withTimeoutOrNull(3_000) { if ((bridge.restored.first { it != null } ?: 0) > 0) while (c.mediaItemCount == 0) delay(20) }
        val items = tracks.filter { it.available }.map { MediaItems.of(context, it, MediaItems.context(c.currentMediaItem)) }
        val empty = c.mediaItemCount == 0
        // Directly after the current track, in front of the rest of the series.
        c.addMediaItems(if (empty) 0 else c.currentMediaItemIndex + 1, items)
        if (empty) c.prepare()
    }
    override fun skipToQueueIndex(index: Int) = run { it.seekToDefaultPosition(index); if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.play() }
    override fun moveQueueItem(from: Int, to: Int) = run { it.moveMediaItem(from, to) }
    override fun removeQueueItem(index: Int) = run { it.removeMediaItem(index) }
    override fun clearUpNext() = run { c -> if (c.shuffleModeEnabled) following(c).sortedDescending().forEach(c::removeMediaItem) else if (c.currentMediaItemIndex + 1 < c.mediaItemCount) c.removeMediaItems(c.currentMediaItemIndex + 1, c.mediaItemCount) }
    override fun setSleepTimer(minutes: Int) { bridge.sleepTimer.value = SleepTimerState.Until(System.currentTimeMillis() + minutes * 60_000L, minutes) }
    override fun sleepAtEndOfTrack() { bridge.sleepTimer.value = SleepTimerState.EndOfTrack }
    override fun cancelSleepTimer() { bridge.sleepTimer.value = SleepTimerState.Off }
    override fun selectOutput(id: Int) { bridge.preferredDevice.value = id }
    override suspend fun forget() = withContext(Dispatchers.Main.immediate) { bridge.onForget?.invoke() ?: run { bridge._nowPlaying.value = null } }
    override suspend fun drop(seriesId: String) = withContext(Dispatchers.Main.immediate) {
        val c = await(connection()) ?: return@withContext
        withTimeoutOrNull(3_000) { if ((bridge.restored.first { it != null } ?: 0) > 0) while (c.mediaItemCount == 0) delay(20) }
        val playing = c.playWhenReady && c.playbackState != Player.STATE_ENDED && (c.playbackState != Player.STATE_IDLE || bridge.recovering.value)
        val gone = (0 until c.mediaItemCount).filter { MediaItems.track(c.getMediaItemAt(it))?.seriesId == seriesId && !(playing && it == c.currentMediaItemIndex) }
        if (gone.isEmpty()) return@withContext
        val left = c.mediaItemCount - gone.size
        gone.sortedDescending().forEach(c::removeMediaItem)
        // The controller is ahead of the player; the queue is written once the player has followed.
        withTimeoutOrNull(2_000) { while (bridge.queueSize?.invoke() != left) delay(20) }
        bridge.onQueueChanged?.invoke()
    }

    override val outputs: Flow<List<OutputDevice>> = callbackFlow {
        val audio = context.getSystemService(AudioManager::class.java)
        fun list() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val changes = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { trySend(list()) }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { trySend(list()) }
        }
        audio.registerAudioDeviceCallback(changes, null)
        trySend(list())
        awaitClose { audio.unregisterAudioDeviceCallback(changes) }
    }.combine(bridge.preferredDevice) { devices, preferred -> describeOutputs(devices, preferred) }

    private fun describeOutputs(devices: List<AudioDeviceInfo>, preferred: Int?): List<OutputDevice> {
        val known = devices.mapNotNull { d ->
            val kind = when (d.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputKind.PHONE
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_HEARING_AID -> OutputKind.BLUETOOTH
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG -> OutputKind.WIRED
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> OutputKind.USB
                AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_DOCK -> OutputKind.OTHER
                else -> return@mapNotNull null
            }
            val name = when (kind) { OutputKind.PHONE -> context.getString(R.string.this_phone); OutputKind.WIRED -> context.getString(R.string.wired_headphones); else -> d.productName?.toString()?.takeIf { it.isNotBlank() } ?: context.getString(R.string.audio_device) }
            OutputDevice(d.id, name, kind, false)
        }.distinctBy { it.kind to it.name }
        // Without a choice Android prefers external devices to the speaker.
        val active = known.firstOrNull { it.id == preferred } ?: known.firstOrNull { it.kind != OutputKind.PHONE } ?: known.firstOrNull()
        return known.map { it.copy(active = it.id == active?.id) }.sortedByDescending { it.active }
    }
}
