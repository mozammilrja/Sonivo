package com.sonivo.service.playback

import com.sonivo.core.ui.R as Ui
import android.app.PendingIntent
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.*
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.sonivo.core.model.*
import com.sonivo.core.network.UnexpectedContentException
import com.sonivo.core.network.UnsafeUrlException
import com.sonivo.data.download.AudioSource
import com.sonivo.data.download.TrackUnavailableException
import dagger.hilt.android.AndroidEntryPoint
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.guava.future

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {
    @Inject lateinit var source: AudioSource
    @Inject lateinit var catalog: CatalogRepository
    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var connectivity: Connectivity
    @Inject lateinit var bridge: PlaybackBridge
    @Inject lateinit var tree: BrowseTree

    private val scope = MainScope()
    private val effects = AudioEffects()
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private var settings = UserSettings()
    private var liked = false
    private var retry: Job? = null
    private var attempts = 0
    private var skipped = 0
    private var restored: Job? = null
    /** The current track followed another one by itself, so it may fade in. */
    private var advanced = false
    private lateinit var crossfader: Crossfader
    private var pausedAt = 0L
    private var output: android.media.AudioDeviceInfo? = null
    /** ExoPlayer lets the phone sleep once it has failed; waiting for the network needs its own lock. */
    private val awake by lazy { getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "sonivo:reconnect").apply { setReferenceCounted(false) } }
    private var networkSince = -FRESH_NETWORK_MS
    private var savedQueue: List<String>? = null
    /** Real length of the track that is or was playing; many sources state none. */
    private var playedLength = 0L
    /** The current track has really made a sound; others are only passed. */
    private var heard = false

    /** The listener has cleared the history: what plays now is not written down until something else starts. */
    private var unrecorded = false
    private var writing: Job? = null

    /** Playing, or about to: also while it buffers or waits for the network. */
    private fun wanted() = player.playWhenReady && player.mediaItemCount > 0 && player.playbackState != Player.STATE_ENDED && (player.playbackState != Player.STATE_IDLE || bridge.recovering.value || restarting)
    private var restarting = false

    override fun onCreate() {
        super.onCreate()
        bridge.restored.value = null
        bridge.onForget = {
            unrecorded = true; heard = false; savedQueue = null; playedLength = 0; restored?.cancelAndJoin()
            if (!wanted()) { player.stop(); player.clearMediaItems(); publish() }
            writing?.join() // so nothing written a moment ago arrives after the deletion
        }
        bridge.queueSize = { player.mediaItemCount }
        bridge.onQueueChanged = {
            savedQueue = null
            if (player.mediaItemCount > 0) save(progress = false) else { val before = writing; writing = appScope.launch { before?.join(); library.savePlayback(PlaybackSnapshot(emptyList(), 0, 0, "", false, RepeatSetting.OFF), true) } }
            writing?.join()
        }
        // Media3's warnings, and the causes of its errors, name the servers of audio and covers.
        androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_ERROR); androidx.media3.common.util.Log.setLogStackTraces(false)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sources())
            .setAudioAttributes(attributes(speech = false), true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(PlaybackRules.REWIND_MS).setSeekForwardIncrementMs(PlaybackRules.FORWARD_MS)
            .setMaxSeekToPreviousPositionMs(PlaybackRules.RESTART_THRESHOLD_MS).build()
        player.addListener(Events())
        crossfader = Crossfader(bridge.crossfading) { ExoPlayer.Builder(this).setMediaSourceFactory(sources()).setAudioAttributes(attributes(speech = false), false).build().also { it.audioSessionId = player.audioSessionId; it.setPreferredAudioDevice(output) } }
        val open = packageManager.getLaunchIntentForPackage(packageName)?.putExtra(EXTRA_OPEN_PLAYER, true)
            ?.let { PendingIntent.getActivity(this, 1, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        session = MediaLibrarySession.Builder(this, player, Callback()).setBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader.Builder(this).setDataSourceFactory(source.pictures).build())).apply { open?.let(::setSessionActivity) }.build()
        setMediaNotificationProvider(DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_stat_sonivo) })
        effects.attach(player.audioSessionId)
        bridge.serviceRunning.value = true

        restored = scope.launch {
            try {
                val saved = resumption() ?: return@launch
                if (player.mediaItemCount == 0) player.setMediaItems(saved.mediaItems, saved.startIndex, saved.startPositionMs)
            } finally { bridge.restored.value = player.mediaItemCount }
        }
        scope.launch { settingsRepository.settings.collect { settings = it; applySettings() } }
        scope.launch { bridge.sleepTimer.collectLatest { applySettings(); if (it is SleepTimerState.Until) runTimer(it) } }
        scope.launch { bridge.preferredDevice.collect { id -> output = getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id }; player.setPreferredAudioDevice(output) } }
        scope.launch { connectivity.network.drop(1).collectLatest { if (it != null) { networkSince = SystemClock.elapsedRealtime(); rejoin() } } }
        scope.launch { while (true) { delay(SAVE_EVERY_MS); if (player.isPlaying) { attempts = 0; save() } } }
        scope.launch { while (true) { delay(100); if (player.isPlaying) playedLength = player.duration; if (player.isPlaying || crossfader.active) fade() } }
    }

    private fun sources() = DefaultMediaSourceFactory(source.playback).setLoadErrorHandlingPolicy(StreamRetry { id -> if (id != null) source.forget(id) else scope.launch { current?.let { source.forget(it.id) } } })
    private fun attributes(speech: Boolean) = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(if (speech) C.AUDIO_CONTENT_TYPE_SPEECH else C.AUDIO_CONTENT_TYPE_MUSIC).build()
    private val current get() = MediaItems.track(player.currentMediaItem)

    private fun applySettings() {
        val discourse = current?.kind == TrackKind.DISCOURSE
        val speed = PlaybackRules.speedFor(current, settings.discourseSpeed)
        if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
        player.skipSilenceEnabled = settings.skipSilence && discourse
        // Pausing at the end of an item is how "end of track", "no autoplay" and "no gapless" get their moment to act.
        // A live stream never ends: when its server hangs up, it is reconnected instead of moving on to the next station.
        player.pauseAtEndOfMediaItems = current?.kind == TrackKind.RADIO || bridge.sleepTimer.value == SleepTimerState.EndOfTrack || !settings.autoplayNext || !settings.gapless
        effects.apply(settings)
        if (settings.crossfadeSec == 0 && !crossfader.active && bridge.sleepTimer.value !is SleepTimerState.Until) player.volume = 1f
    }

    private fun fade() {
        val timer = (bridge.sleepTimer.value as? SleepTimerState.Until)?.let { ((it.endsAt - System.currentTimeMillis()) / TIMER_FADE_MS.toFloat()).coerceIn(0.02f, 1f) } ?: 1f
        val fadeMs = settings.crossfadeSec * 1000L
        val next = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }?.let { MediaItems.track(player.getMediaItemAt(it)) }
        val blend = fadeMs > 0 && current?.kind == TrackKind.MUSIC && next?.kind == TrackKind.MUSIC && player.repeatMode != Player.REPEAT_MODE_ONE && !player.pauseAtEndOfMediaItems && player.duration > fadeMs * 2 + 1_000
        if (crossfader.tick(player, fadeMs, blend, timer) { finished(current, player.duration) }) return
        val v = minOf(timer, PlaybackRules.fadeVolume(player.currentPosition, player.duration, if (current?.kind == TrackKind.MUSIC) fadeMs else 0, fadeIn = advanced, fadeOut = blend))
        if (player.volume != v) player.volume = v
    }

    private suspend fun runTimer(t: SleepTimerState.Until) {
        delay((t.endsAt - System.currentTimeMillis()).coerceAtLeast(0))
        player.pause()
        bridge.sleepTimer.value = SleepTimerState.Off
        player.volume = 1f
    }

    private fun save(progress: Boolean = true) {
        val track = current ?: return
        if (unrecorded) { publish(); return }
        val position = player.currentPosition
        val duration = player.duration.takeIf { it > 0 } ?: track.durationMs
        val ids = (0 until player.mediaItemCount).map { MediaItems.track(player.getMediaItemAt(it))?.id ?: player.getMediaItemAt(it).mediaId }
        // The queue itself is only written when it changed; the position is one small row.
        val queueChanged = ids != savedQueue
        savedQueue = ids
        val snapshot = PlaybackSnapshot(ids, player.currentMediaItemIndex, position, MediaItems.context(player.currentMediaItem), player.shuffleModeEnabled, repeatOf(player.repeatMode))
        val started = progress && heard && player.playbackState != Player.STATE_IDLE
        val before = writing
        writing = appScope.launch {
            before?.join()
            if (started) library.recordProgress(track.id, position, duration)
            library.savePlayback(snapshot, queueChanged)
        }
        publish()
    }

    private fun publish() {
        val t = current
        val d = player.duration.takeIf { it > 0 } ?: t?.durationMs ?: 0
        bridge._nowPlaying.value = t?.let { NowPlaying(it, player.isPlaying, if (d > 0) (player.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f) }
    }

    private suspend fun resumption(): MediaSession.MediaItemsWithStartPosition? {
        val s = library.loadPlayback() ?: return null
        val tracks = catalog.tracksByIds(s.trackIds)
        if (tracks.isEmpty()) return null
        // Tracks may have left the catalog meanwhile; find the current one again.
        val index = tracks.indexOfFirst { it.id == s.trackIds[s.index] }
        player.shuffleModeEnabled = s.shuffle
        player.repeatMode = repeatMode(s.repeat)
        return MediaSession.MediaItemsWithStartPosition(tracks.map { MediaItems.of(this, it, s.contextTitle) }, index.coerceAtLeast(0), if (index >= 0 && tracks[index].kind != TrackKind.RADIO) s.positionMs else 0)
    }

    private inner class Events : Player.Listener {
        private var likeJob: Job? = null
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            stopRetry(); attempts = 0
            // Only another track, or one started anew, is written down again: a stall or a pause is still the same listening.
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) unrecorded = false
            val t = current
            player.setAudioAttributes(attributes(t?.kind == TrackKind.DISCOURSE), true)
            advanced = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || crossfader.handingOver
            if (!crossfader.handingOver) { crossfader.stop(); player.volume = 1f }
            applySettings()
            likeJob?.cancel()
            likeJob = scope.launch { if (t != null) library.isLiked(t.id).collect { liked = it; updateButtons() } }
            save(progress = false)
            // Half-heard episodes continue where they stopped, however the listener got to them.
            if (t?.kind == TrackKind.DISCOURSE && (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)) scope.launch {
                val at = library.resumePosition(t.id)
                if (at > 0 && current?.id == t.id && player.currentPosition < 3_000) player.seekTo(at)
            }
            // After an error the player stands still until it is prepared again.
            if (player.playbackState == Player.STATE_IDLE && player.playWhenReady && player.mediaItemCount > 0) player.prepare()
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) { skipped = 0; heard = true; stopRetry() }; save() }
        /** A call or a navigation prompt silences the main player only. */
        override fun onPlaybackSuppressionReasonChanged(reason: Int) { if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) crossfader.stop() }
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            // The track that is left keeps the position it was left at.
            val left = MediaItems.track(old.mediaItem)
            if (left != null && heard && !unrecorded && reason != Player.DISCONTINUITY_REASON_AUTO_TRANSITION && left.id != MediaItems.track(new.mediaItem)?.id && !crossfader.handingOver) { val d = playedLength.takeIf { it > 0 } ?: left.durationMs; appScope.launch { library.recordProgress(left.id, old.positionMs, d) } }
            if (old.mediaItemIndex != new.mediaItemIndex || left?.id != MediaItems.track(new.mediaItem)?.id) { playedLength = 0; heard = false }
            // The finished track is marked complete before the next one takes over.
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) finished(MediaItems.track(old.mediaItem), old.positionMs) else { if (reason == Player.DISCONTINUITY_REASON_SEEK && !crossfader.handingOver) crossfader.stop(); publish() }
        }
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED && current?.kind != TrackKind.RADIO) { finished(current, player.duration); publish() }
        }
        private var known = emptySet<Any>()
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (timeline.isEmpty && bridge.restored.value != null) bridge.restored.value = 0
            val ids = (0 until timeline.windowCount).map { timeline.getWindow(it, Timeline.Window()).uid }
            val added = ids.indices.filter { ids[it] !in known }
            known = ids.toSet()
            if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED || !player.shuffleModeEnabled || added.isEmpty()) return
            if (added.size == ids.size) shuffle() else reorder(added)
        }
        override fun onShuffleModeEnabledChanged(enabled: Boolean) { if (enabled) shuffle() }
        override fun onAudioSessionIdChanged(id: Int) = effects.attach(id)
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) { crossfader.stop(); pausedAt = System.currentTimeMillis(); stopRetry() }
            // A live stream moved on while it was paused: join it again instead of playing old buffer.
            else if (current?.kind == TrackKind.RADIO && pausedAt > 0 && System.currentTimeMillis() - pausedAt > 5_000 && player.playbackState != Player.STATE_IDLE) { player.stop(); player.seekToDefaultPosition(); player.prepare() }
            if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) return
            when {
                // The server closed the connection of a live stream.
                current?.kind == TrackKind.RADIO -> { player.stop(); player.seekToDefaultPosition(); player.play(); retryLater() }
                bridge.sleepTimer.value == SleepTimerState.EndOfTrack -> bridge.sleepTimer.value = SleepTimerState.Off
                !settings.autoplayNext -> Unit
                else -> scope.launch { delay(1_200); player.play() } // gapless is off: a short pause between tracks
            }
        }
        override fun onPlayerError(error: PlaybackException) = recover(error)
    }

    /** The current track comes first, so that a shuffled series plays every track instead of starting somewhere in the middle of the order. */
    private fun shuffle() {
        if (player.mediaItemCount == 0) return
        val now = player.currentMediaItemIndex
        order(listOf(now) + (0 until player.mediaItemCount).filter { it != now }.shuffled())
    }

    /** Tracks added with "play next" come next in shuffle order too. */
    private fun reorder(added: List<Int>) {
        val t = player.currentTimeline
        val before = generateSequence(t.getFirstWindowIndex(true)) { t.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true) }.takeWhile { it != C.INDEX_UNSET }.filter { it !in added }.toMutableList()
        before.addAll(before.indexOf(player.currentMediaItemIndex) + 1, added)
        order(before)
    }

    private fun order(indices: List<Int>) = player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(indices.toIntArray(), System.nanoTime()))

    /** [length] is what was really played; many sources don't state a duration. */
    private fun finished(t: AudioTrack?, length: Long) { if (t != null && !unrecorded) { val d = maxOf(length, t.durationMs); appScope.launch { library.recordProgress(t.id, d, d) } } }

    /** [StreamRetry] has already repeated the request for a while when an error arrives here. */
    private fun recover(error: PlaybackException) {
        val causes = generateSequence<Throwable>(error) { it.cause }.toList()
        bridge.unavailable = causes.any { it is TrackUnavailableException || it is UnexpectedContentException || it is UnsafeUrlException }
        if (causes.any { it is TrackUnavailableException }) {
            stopRetry()
            if (player.hasNextMediaItem() && skipped++ < 5) { player.seekToNextMediaItem(); player.prepare() }
            return
        }
        current?.let { source.forget(it.id) }
        val lost = causes.any { it is IOException } && causes.none { it is UnsafeUrlException || it is UnexpectedContentException || it is HttpDataSource.InvalidResponseCodeException }
        // Right after the network has returned, the first connections often fail.
        val fresh = SystemClock.elapsedRealtime() - networkSince < FRESH_NETWORK_MS
        if (lost && player.playWhenReady && (!connectivity.online.value || fresh)) retryLater() else stopRetry()
    }

    /** A new network: requests that still hang on the old one are given up at once, so the sound returns within seconds. */
    private suspend fun rejoin() {
        delay(1_000)
        // Networks often change twice in a row. Once stopped, the player has to be started again in any case.
        withContext(NonCancellable) { restart() }
    }

    private suspend fun restart() {
        val waiting = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING && !bridge.recovering.value
        restarting = waiting
        if (waiting) player.stop()
        delay(300) // closing happens on the player's own threads
        withContext(Dispatchers.IO) { source.dropConnections() }
        if (waiting && player.playbackState == Player.STATE_IDLE) { if (current?.kind == TrackKind.RADIO) player.seekToDefaultPosition(); player.prepare() }
        restarting = false
    }

    private fun stopRetry() { retry?.cancel(); retry = null; bridge.recovering.value = false; if (awake.isHeld) awake.release() }

    private fun retryLater() {
        if (attempts >= MAX_ATTEMPTS) { attempts = 0; stopRetry(); player.pause(); return }
        val n = attempts++
        retry?.cancel()
        bridge.recovering.value = true
        awake.acquire(OFFLINE_WAIT_MS + 15_000)
        retry = scope.launch {
            // Wait for the connection to come back, but give up showing "buffering" after a while.
            if (withTimeoutOrNull(OFFLINE_WAIT_MS) { connectivity.online.first { it } } == null) { stopRetry(); return@launch }
            delay(1_000L shl n)
            player.prepare()
        }
    }

    private fun updateButtons() {
        val heart = CommandButton.Builder(if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(if (liked) getString(Ui.string.remove_from_liked_2) else getString(Ui.string.add_to_liked)).setSessionCommand(LIKE).setSlots(CommandButton.SLOT_OVERFLOW).build()
        val skips = if (current?.kind != TrackKind.DISCOURSE) emptyList() else listOf(
            CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15).setDisplayName(getString(Ui.string.back_15_seconds)).setPlayerCommand(Player.COMMAND_SEEK_BACK).setSlots(CommandButton.SLOT_OVERFLOW).build(),
            CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30).setDisplayName(getString(Ui.string.forward_30_seconds)).setPlayerCommand(Player.COMMAND_SEEK_FORWARD).setSlots(CommandButton.SLOT_OVERFLOW).build(),
        )
        session.setMediaButtonPreferences(listOf(heart) + skips)
    }

    private inner class Callback : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            // Whoever connects sees the current track and the queue, and the catalog tree holds history and likes. Unknown apps get nothing;
            // headsets, the notification and the lock screen reach the session through the system.
            if (!Callers.mayConnect(this@PlaybackService, controller)) MediaSession.ConnectionResult.reject()
            else MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                // Apps with notification access may control the player, but not browse history, likes and playlists.
                .setAvailableSessionCommands((if (Callers.mayBrowse(this@PlaybackService, controller)) MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS else MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS).buildUpon().add(LIKE).build())
                // Otherwise they could learn the lists by asking to play them. Before Android 9 nobody has a name, not even the car.
                .setAvailablePlayerCommands(if (controller.uid < 0 || Callers.mayBrowse(this@PlaybackService, controller)) MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS else MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon().removeAll(Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS).build()).build()

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, command: SessionCommand, args: Bundle): ListenableFuture<SessionResult> = scope.future {
            val t = current
            if (command == LIKE && t != null) { library.setLiked(t.id, !liked); SessionResult(SessionResult.RESULT_SUCCESS) } else SessionResult(SessionError.ERROR_NOT_SUPPORTED)
        }

        override fun onPlaybackResumption(session: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean) = scope.future {
            resumption() ?: throw UnsupportedOperationException("Nothing to resume")
        }

        override fun onAddMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo, items: List<MediaItem>): ListenableFuture<List<MediaItem>> = scope.future { items.flatMap { tree.resolve(it).first } }

        override fun onSetMediaItems(session: MediaSession, controller: MediaSession.ControllerInfo, items: List<MediaItem>, startIndex: Int, startPositionMs: Long) = scope.future {
            restored?.cancel()
            // A single item from Android Auto or the Assistant becomes the whole series it belongs to.
            if (items.size == 1 && MediaItems.track(items[0])?.id != items[0].mediaId) tree.resolve(items[0]).let { (list, index) ->
                val resume = MediaItems.track(list.getOrNull(index))?.takeIf { it.kind == TrackKind.DISCOURSE }?.let { library.resumePosition(it.id) } ?: 0
                MediaSession.MediaItemsWithStartPosition(list, index, resume)
            } else MediaSession.MediaItemsWithStartPosition(items.flatMap { tree.resolve(it).first }, startIndex, startPositionMs)
        }

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?) = scope.future { LibraryResult.ofItem(tree.root(), LibraryParams.Builder().setExtras(tree.gridHints()).build()) }
        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) = scope.future { tree.item(mediaId)?.let { LibraryResult.ofItem(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE) }
        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val all = tree.children(parentId) ?: return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            LibraryResult.ofItemList(all.drop(page.coerceAtLeast(0) * pageSize.coerceAtMost(10_000)).take(pageSize), params)
        }
        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?) = scope.future {
            session.notifySearchResultChanged(browser, query, tree.search(query).size, params); LibraryResult.ofVoid()
        }
        override fun onGetSearchResult(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?) = scope.future {
            LibraryResult.ofItemList(tree.search(query).drop(page * pageSize).take(pageSize), params)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    /** Swiping the app away stops a paused player but never one that is playing. */
    override fun onTaskRemoved(rootIntent: android.content.Intent?) { save(); if (!player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE && !bridge.recovering.value) pauseAllPlayersAndStopSelf() }

    override fun onDestroy() {
        save()
        bridge.serviceRunning.value = false; bridge.onForget = null; bridge.onQueueChanged = null; bridge.queueSize = null; bridge.restored.value = null
        bridge._nowPlaying.value = bridge._nowPlaying.value?.copy(isPlaying = false)
        stopRetry()
        scope.cancel()
        crossfader.stop()
        effects.release()
        session.release()
        player.release()
        super.onDestroy()
    }

    companion object {
        val LIKE = SessionCommand("com.sonivo.audio.LIKE", Bundle.EMPTY)
        const val EXTRA_OPEN_PLAYER = "open_player"
        private const val SAVE_EVERY_MS = 10_000L
        private const val TIMER_FADE_MS = 10_000L
        private const val OFFLINE_WAIT_MS = 45_000L
        private const val FRESH_NETWORK_MS = 15_000L
        private const val MAX_ATTEMPTS = 4
        /** Outlives the service, so the last position is still written while it shuts down. */
        private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun repeatMode(r: RepeatSetting) = when (r) { RepeatSetting.OFF -> Player.REPEAT_MODE_OFF; RepeatSetting.ALL -> Player.REPEAT_MODE_ALL; RepeatSetting.ONE -> Player.REPEAT_MODE_ONE }
        fun repeatOf(mode: Int) = when (mode) { Player.REPEAT_MODE_ALL -> RepeatSetting.ALL; Player.REPEAT_MODE_ONE -> RepeatSetting.ONE; else -> RepeatSetting.OFF }
    }
}
