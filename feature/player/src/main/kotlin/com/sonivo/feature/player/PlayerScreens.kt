package com.sonivo.feature.player

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(val player: PlayerController, private val library: LibraryRepository, private val catalog: CatalogRepository, private val settings: SettingsRepository) : ViewModel() {
    private fun <T> Flow<T>.state(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
    private val track = player.state.map { it.current?.id }.distinctUntilChanged()
    val state = player.state
    val position = player.position.state(0L)
    val liked = track.flatMapLatest { it?.let(library::isLiked) ?: flowOf(false) }.state(false)
    val output = player.outputs.map { l -> l.firstOrNull { it.active } }.state(null)
    val outputs = player.outputs.state(emptyList())
    val timer = player.sleepTimer
    val userSettings = settings.settings.state(UserSettings())
    val transcript = track.mapLatest { it?.let { id -> catalog.transcript(id) }.orEmpty() }.state(null)
    fun toggleLike() { val t = state.value.current ?: return; lasting.launch { library.setLiked(t.id, !liked.value) } }
    fun skipSilence(on: Boolean) { lasting.launch { settings.update { it.copy(skipSilence = on) } } }
}

private fun outputIcon(o: OutputDevice?) = when (o?.kind) { OutputKind.BLUETOOTH -> R.drawable.ic_headphones; OutputKind.WIRED, OutputKind.USB -> R.drawable.ic_headphones; else -> R.drawable.ic_smartphone }

@Composable
fun MiniPlayer(vm: PlayerViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val position by vm.position.collectAsStateWithLifecycle()
    val output by vm.output.collectAsStateWithLifecycle()
    val t = s.current ?: return
    val nav = LocalNavigator.current
    MiniPlayerBar(s, t, position, output, { nav.go(Route.NowPlaying) }, vm.player::togglePlay, nav::audioOutput, vm.player::previousTrack, vm.player::next)
}

@Composable
fun MiniPlayerBar(s: PlayerState, t: AudioTrack, position: Long, output: OutputDevice?, onOpen: () -> Unit, onToggle: () -> Unit, onOutput: () -> Unit, onPrevious: () -> Unit = {}, onNext: () -> Unit = {}) {
    val c = Sonivo.colors
    val external = output != null && output.kind != OutputKind.PHONE
    val swipe = rememberSwipe(t.id to s.index)
    Column(Modifier.fillMaxWidth().background(c.deepBg).testTag("mini_player").pullUp(onOpen).swipeSideways(swipe, s.previous != null, s.next != null, onPrevious, onNext)) {
        ProgressLine(if (s.isLive) 1f else if (s.durationMs > 0) position.toFloat() / s.durationMs else 0f, height = 2.dp, color = c.highlight, track = c.divider)
        Row(Modifier.clickable(onClickLabel = stringResource(R.string.open_player), onClick = onOpen).padding(start = Space.page, end = Space.sm, top = Space.sm, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            // Only the title moves with the finger; the buttons stay where they are.
            Box(Modifier.weight(1f).clipToBounds()) {
                MiniTitle(t, if (s.error != null) stringResource(R.string.couldnt_play_this_track) else if (external) "${t.artistName} · ${output.name}" else t.artistName, s.error != null, Modifier.graphicsLayer { translationX = swipe.place(0) })
                Neighbour(swipe, s) { x, m -> MiniTitle(x, x.artistName, false, m) }
            }
            if (external) IconBtn(R.drawable.ic_headphones, stringResource(R.string.audio_output), onOutput, size = Sizing.icon, tint = c.primary)
            if (s.isBuffering) Box(Modifier.size(Space.touch).clip(CircleShape).clickable(onClickLabel = stringResource(R.string.pause), role = Role.Button, onClick = onToggle).described(stringResource(R.string.buffering)), Alignment.Center) { CircularProgressIndicator(Modifier.size(Sizing.icon).clearAndSetSemantics { }, c.primary, 2.dp) }
            else IconBtn(if (s.isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (s.isPlaying) stringResource(R.string.pause) else stringResource(R.string.play), onToggle, size = Sizing.iconHead)
        }
    }
}

@Composable
private fun MiniTitle(t: AudioTrack, line: String, failed: Boolean, modifier: Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Artwork(t.artworkUrl, Modifier.size(Sizing.mini), if (t.kind == TrackKind.DISCOURSE) PodcastShape else AlbumShape, name = t.title, tone = t.tone())
    Column(Modifier.weight(1f).padding(start = Space.gap, end = Space.sm)) { SText(t.title, weight = FontWeight.Medium, maxLines = 1); SText(line, Modifier.padding(top = Space.line), Type.label, if (failed) Sonivo.colors.error else Sonivo.colors.textSecondary, maxLines = 1) }
}

/** The track the finger is pulling in. It exists only while something moves, and nobody reads it aloud before it plays. */
@Composable
private fun Neighbour(swipe: SwipeState, s: PlayerState, content: @Composable (AudioTrack, Modifier) -> Unit) {
    val side by remember(swipe) { derivedStateOf { swipe.side } }
    val t = (if (side < 0) s.previous else if (side > 0) s.next else null) ?: return
    content(t, Modifier.graphicsLayer { translationX = swipe.place(side) }.clearAndSetSemantics { })
}

@Composable
fun NowPlayingScreen(vm: PlayerViewModel = hiltViewModel(), onSpeed: () -> Unit, onTimer: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val liked by vm.liked.collectAsStateWithLifecycle()
    val output by vm.output.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val t = s.current
    if (t == null && !s.known) { Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) { TopBar("", nav::back); ListSkeleton() }; return }
    if (t == null) { Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) { TopBar("", nav::back); MessageState(stringResource(R.string.nothing_is_playing), stringResource(R.string.pick_a_series_or_some_music_to), action = stringResource(R.string.explore_sonivo), onAction = { nav.go(Route.Home) }) }; return }
    val field = t.tone().field(c)
    val landscape = LocalConfiguration.current.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.screenHeightDp < 600 }
    val swipe = rememberSwipe(t.id to s.index)
    val art: @Composable (Modifier) -> Unit = { m ->
        Box(m.swipeSideways(swipe, s.previous != null, s.next != null, vm.player::previousTrack, vm.player::next).testTag("player_cover")) {
            PlayerArtwork(s, t, Modifier.fillMaxSize().graphicsLayer { translationX = swipe.place(0); (1f - swipe.part * .06f).let { scaleX = it; scaleY = it } }, vm.player::retry)
            Neighbour(swipe, s) { x, m -> Artwork(x.artworkUrl, m.fillMaxSize(), if (x.kind == TrackKind.DISCOURSE) PlayerCoverShape else AlbumShape, name = x.seriesTitle, tone = Tone.PLAIN) }
        }
    }
    val controls: @Composable () -> Unit = {
        TitleRow(t, liked, vm::toggleLike) { nav.go(Route.Artist(t.artistId)) }
        Scrubber(vm, s, t)
        Controls(s, vm.player)
        if (s.error != null) SText(stringResource(R.string.try_again_or_skip_to_the_next), Modifier.padding(top = Space.sm), Type.label, c.textSecondary)
        // Four quiet choices in one row, evenly spread; what is active is lit.
        val external = output != null && output?.kind != OutputKind.PHONE
        FlowRow(Modifier.fillMaxWidth().padding(top = Space.xs), Arrangement.SpaceBetween, maxItemsInEachRow = if (largeText()) 3 else 5) {
            if (s.isDiscourse) Extra(null, PlaybackRules.speedLabel(s.speed), stringResource(R.string.playback_speed), s.speed != 1f, onSpeed) else Extra(R.drawable.ic_auto_awesome, stringResource(R.string.similar), stringResource(R.string.similar), false) { nav.go(Route.Related(t.id)) }
            Extra(R.drawable.ic_bedtime, if (timer == SleepTimerState.Off) stringResource(R.string.sleep) else stringResource(R.string.on), if (timer == SleepTimerState.Off) stringResource(R.string.sleep_timer) else stringResource(R.string.sleep_timer_on), timer != SleepTimerState.Off, onTimer)
            Extra(if (external) R.drawable.ic_headphones else R.drawable.ic_smartphone, output?.name?.takeIf { external } ?: stringResource(R.string.this_phone), stringResource(R.string.audio_output), external, nav::audioOutput)
            if (s.isDiscourse) Extra(R.drawable.ic_subtitles, stringResource(R.string.transcript), stringResource(R.string.transcript), false) { nav.go(Route.Transcript) }
            Extra(R.drawable.ic_queue_music, stringResource(R.string.queue), stringResource(R.string.queue), false) { nav.go(Route.Queue) }
        }
    }
    if (landscape) Row(Modifier.fillMaxSize().background(c.deepBg)) {
        Box(Modifier.fillMaxHeight().background(field).pullToClose(nav::back).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)).padding(Space.page), Alignment.Center) { art(Modifier.fillMaxHeight().aspectRatio(1f, true)) }
        Column(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.End + WindowInsetsSides.Vertical)).verticalScroll(rememberScrollState()).padding(horizontal = Space.page), Arrangement.spacedBy(Space.xs)) { Header(s, t); controls() }
    } else BoxWithConstraints(Modifier.fillMaxSize().background(c.deepBg)) {
        // The cover gives way on short screens so the controls always fit.
        val side = minOf(maxWidth - Space.page * 2, maxHeight - 448.dp, 460.dp).coerceAtLeast(120.dp)
        Column(Modifier.fillMaxSize()) {
            // Two flat grounds with a hard edge: the tone of the content above, the controls below.
            Column(Modifier.fillMaxWidth().background(field).pullToClose(nav::back).statusBarsPadding().padding(horizontal = Space.page).padding(bottom = Space.lg)) { Header(s, t); art(Modifier.padding(top = Space.sm).size(side)) }
            BoxWithConstraints(Modifier.widthIn(max = 600.dp).weight(1f).navigationBarsPadding()) {
                // Spread over the whole space; with large text it scrolls instead.
                val space = maxHeight
                Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = space).padding(horizontal = Space.page, vertical = Space.md), Arrangement.SpaceBetween) { controls() }
            }
        }
    }
}

@Composable
private fun Extra(icon: Int?, label: String, description: String, active: Boolean, onClick: () -> Unit) {
    val c = Sonivo.colors
    val color = if (active) c.primary else c.textSecondary
    Column(Modifier.widthIn(min = 56.dp, max = if (largeText()) 124.dp else 84.dp).heightIn(min = 56.dp).clip(AlbumShape).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = description; if (label != description) stateDescription = label }, Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.height(24.dp), Alignment.Center) { if (icon != null) SIcon(icon, null, size = Sizing.icon, tint = color) else SText(label, style = Type.time, color = color, maxLines = 1) }
        SText(if (icon == null) stringResource(R.string.speed) else label, Modifier.padding(top = Space.xs), Type.small, color, maxLines = 1)
    }
}

@Composable
private fun Header(s: PlayerState, t: AudioTrack) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(R.drawable.ic_keyboard_arrow_down, stringResource(R.string.close_player), nav::back, Modifier.offset(x = (-12).dp), size = Sizing.iconHead)
        Column(Modifier.weight(1f)) {
            SText(when { s.isBuffering -> stringResource(R.string.buffering); t.kind == TrackKind.RADIO -> stringResource(R.string.live_radio); t.kind == TrackKind.DISCOURSE -> stringResource(R.string.playing_from_series); else -> stringResource(R.string.playing_from_album) }, style = Type.small, color = c.textSecondary)
            SText(s.contextTitle, style = Type.label, weight = FontWeight.SemiBold, maxLines = 1)
        }
        IconBtn(R.drawable.ic_more_vert, stringResource(R.string.track_options), { nav.trackOptions(t) }, Modifier.offset(x = 12.dp))
    }
}

@Composable
private fun PlayerArtwork(s: PlayerState, t: AudioTrack, modifier: Modifier, onRetry: () -> Unit) {
    val res = LocalResources.current
    val shape = if (t.kind == TrackKind.DISCOURSE) PlayerCoverShape else AlbumShape
    Box(modifier.clip(shape), Alignment.Center) {
        Artwork(t.artworkUrl, Modifier.fillMaxSize(), shape, stringResource(R.string.artwork_of, t.seriesTitle), name = t.seriesTitle, tone = Tone.PLAIN)
        s.error?.let { e ->
            // On a small cover there is no room for a second button: the large one says "Try again" too.
            BoxWithConstraints(Modifier.fillMaxSize().background(Shade.cover).padding(Space.md), Alignment.CenterStart) { val roomy = maxHeight >= 240.dp && !largeText(); Column(Modifier.verticalScroll(rememberScrollState())) {
                SText(stringResource(R.string.couldnt_play_this_track), style = Type.section, color = DarkColors.textPrimary)
                SText(e, Modifier.padding(top = Space.xs), Type.label, DarkColors.textSecondary)
                if (roomy) CompositionLocalProvider(LocalColors provides DarkColors) { Pill(stringResource(R.string.try_again), onRetry, Modifier.padding(top = Space.md)) }
            } }
        }
    }
}

@Composable
private fun TitleRow(t: AudioTrack, liked: Boolean, onLike: () -> Unit, onArtist: () -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            SText(t.numbered(), Modifier.semantics { heading() }, Type.headline, maxLines = 2)
            SText(listOf(t.artistName, t.sourceName()).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.clickable(onClickLabel = stringResource(R.string.open), onClick = onArtist).padding(vertical = Space.sm), color = c.textSecondary, maxLines = 1)
        }
        IconBtn(if (liked) R.drawable.ic_favorite_fill else R.drawable.ic_favorite, if (liked) stringResource(R.string.remove_from_liked_2) else stringResource(R.string.add_to_liked), onLike, Modifier.offset(x = 12.dp), size = Sizing.iconLarge, tint = if (liked) c.primary else c.textSecondary)
    }
}

@Composable
private fun Scrubber(vm: PlayerViewModel, s: PlayerState, t: AudioTrack) {
    // Live streams have no position to move: the dial shows the station instead.
    if (s.isLive) return Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) { Dial(t.seriesId, Modifier.fillMaxWidth().height(44.dp)); SText(stringResource(R.string.live), Modifier.padding(top = Space.sm), Type.time, Sonivo.colors.primary) }
    val position by vm.position.collectAsStateWithLifecycle()
    ScrubberBar(position, s.durationMs, s.isDiscourse, vm.player::seekTo)
}

@Composable
fun ScrubberBar(position: Long, duration: Long, showRemaining: Boolean, onSeek: (Long) -> Unit) {
    val res = LocalResources.current
    val c = Sonivo.colors
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = (fraction * duration).toLong()
    val seek by rememberUpdatedState(onSeek)
    Column {
        Box(
            Modifier.fillMaxWidth().height(Space.touch).testTag("scrubber").semantics {
                contentDescription = res.getString(R.string.position); stateDescription = res.getString(R.string.time_of, Durations.clock(shown), Durations.clock(duration))
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { f -> seek((f.coerceIn(0f, 1f) * duration).toLong()); true }
            }.pointerInput(duration) { detectTapGestures { o -> seek((o.x / size.width * duration).toLong()) } }
                .pointerInput(duration) {
                    detectHorizontalDragGestures({ drag = (it.x / size.width).coerceIn(0f, 1f) }, { drag?.let { seek((it * duration).toLong()) }; drag = null }, { drag = null }) { change, _ -> change.consume(); drag = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
            Alignment.CenterStart,
        ) {
            SeekBars(fraction)
        }
        Row { SText(Durations.clock(shown), Modifier.weight(1f), Type.time, c.textSecondary); SText(if (showRemaining) "-" + Durations.clock(duration - shown) else Durations.clock(duration), style = Type.time, color = c.textSecondary) }
    }
}

@Composable
private fun BigPlay(s: PlayerState, p: PlayerController, size: androidx.compose.ui.unit.Dp = Sizing.playLarge) {
    val c = Sonivo.colors
    val (icon, label) = when { s.error != null -> R.drawable.ic_refresh to stringResource(R.string.try_again); s.isBuffering -> null to stringResource(R.string.buffering); s.isPlaying -> R.drawable.ic_pause_fill to stringResource(R.string.pause); else -> R.drawable.ic_play_arrow_fill to stringResource(R.string.play) }
    Box(Modifier.size(size).clip(CircleShape).background(c.primary).clickable(role = Role.Button) { if (s.error != null) p.retry() else p.togglePlay() }.testTag("play_pause").described(label), Alignment.Center) { if (icon != null) SIcon(icon, null, size = size * .5f, tint = c.onPrimary) else CircularProgressIndicator(Modifier.size(size * .5f).clearAndSetSemantics { }, c.onPrimary, 3.dp) }
}

/** Five controls on one line for everything: spoken audio has its seconds where music has shuffle and repeat. */
@Composable
private fun Controls(s: PlayerState, p: PlayerController) {
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val live = s.isLive
        if (s.isDiscourse) SeekButton(false) { p.seekBy(-PlaybackRules.REWIND_MS) } else if (live) Spacer(Modifier.size(Space.touch)) else ShuffleButton(s, p)
        IconBtn(R.drawable.ic_skip_previous_fill, stringResource(R.string.previous), p::previous, size = Sizing.iconSkip, enabled = !live || s.queue.size > 1)
        BigPlay(s, p)
        IconBtn(R.drawable.ic_skip_next_fill, stringResource(R.string.next), p::next, size = Sizing.iconSkip, enabled = s.upNext.isNotEmpty() || s.shuffle || s.repeat != RepeatSetting.OFF)
        if (s.isDiscourse) SeekButton(true) { p.seekBy(PlaybackRules.FORWARD_MS) } else if (live) Spacer(Modifier.size(Space.touch)) else RepeatButton(s, p)
    }
}

@Composable private fun ShuffleButton(s: PlayerState, p: PlayerController) = IconBtn(R.drawable.ic_shuffle, if (s.shuffle) stringResource(R.string.shuffle_on) else stringResource(R.string.shuffle_off), p::toggleShuffle, tint = if (s.shuffle) Sonivo.colors.primary else Sonivo.colors.textSecondary)
@Composable private fun RepeatButton(s: PlayerState, p: PlayerController) = IconBtn(if (s.repeat == RepeatSetting.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, stringResource(when (s.repeat) { RepeatSetting.OFF -> R.string.repeat_off; RepeatSetting.ALL -> R.string.repeat_all; RepeatSetting.ONE -> R.string.repeat_one }), p::cycleRepeat, tint = if (s.repeat != RepeatSetting.OFF) Sonivo.colors.primary else Sonivo.colors.textSecondary)

/** Material Symbols has no "15" replay glyph, so the number is set inside the plain arrow, like its siblings. */
@Composable
private fun SeekButton(forward: Boolean, onClick: () -> Unit) = Box(Modifier.size(Space.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
    if (forward) SIcon(R.drawable.ic_forward_30, stringResource(R.string.forward_30_seconds), size = Sizing.iconSkip)
    else { SIcon(R.drawable.ic_replay, stringResource(R.string.back_15_seconds), size = Sizing.iconSkip); SText("15", Modifier.offset(y = 2.dp).clearAndSetSemantics { }, Type.glyph) }
}

@Composable
fun QueueScreen(vm: PlayerViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val list = rememberLazyListState()
    // Reorder locally while dragging; the player only hears about the final move.
    var order by remember(s.queue, s.following) { mutableStateOf(s.following.mapNotNull { i -> s.queue.getOrNull(i)?.let { i to it } }) }
    val selected = remember(s.queue) { mutableStateListOf<Int>() }
    val drag = rememberReorder(list, { from, to -> order = order.toMutableList().apply { add(to, removeAt(from)) } }) { from, to -> vm.player.moveQueueItem(s.index + 1 + from, s.index + 1 + to) }
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) {
        Row(Modifier.padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) { IconBtn(R.drawable.ic_keyboard_arrow_down, stringResource(R.string.close_queue), nav::back, size = Sizing.iconHead); Spacer(Modifier.weight(1f)); if (selected.isNotEmpty()) TextAction(stringResource(R.string.remove_2, selected.size), { selected.sortedDescending().forEach(vm.player::removeQueueItem); selected.clear() }, Modifier.padding(end = Space.xs), c.primary) }
        SText(stringResource(R.string.queue), Modifier.padding(horizontal = Space.page).padding(bottom = Space.md).semantics { heading() }, Type.headline)
        LazyColumn(Modifier.weight(1f), list) {
            s.current?.let { t ->
                item(key = "head") { SText(stringResource(R.string.now_playing), Modifier.padding(horizontal = Space.page).semantics { heading() }, Type.section) }
                item(key = "now") { TrackRow(t, { nav.go(Route.NowPlaying) }, active = true, title = t.numbered(), subtitle = "${t.artistName} · ${t.seriesTitle}") { } }
            }
            if (order.isNotEmpty()) item(key = "next") { SectionTitle(stringResource(R.string.next_from, s.contextTitle), Modifier.padding(top = Space.xl, bottom = Space.xs), action = stringResource(R.string.clear), onAction = vm.player::clearUpNext) }
            else item(key = "empty") { SText(stringResource(R.string.nothing_else_in_the_queue_use_add), Modifier.padding(Space.page), color = c.textSecondary) }
            itemsIndexed(order, { _, (i, t) -> "q-$i-${t.id}" }) { pos, (i, t) ->
                TrackRow(
                    t, { vm.player.skipToQueueIndex(i) }, drag.itemModifier("q-$i-${t.id}"), title = t.numbered(), 
                    leading = { val on = i in selected; Box(Modifier.width(Space.xl).wrapContentWidth(unbounded = true).size(Space.touch).clip(CircleShape).toggleable(on, role = Role.Checkbox) { if (on) selected.remove(i) else selected.add(i) }, Alignment.Center) { SIcon(if (on) R.drawable.ic_check_circle else R.drawable.ic_radio_button_unchecked, stringResource(R.string.select, t.title), size = Sizing.icon, tint = if (on) c.primary else c.textSecondary) } },
                ) { if (!s.shuffle) DragHandle(drag, "q-$i-${t.id}", pos, order.size) { to -> vm.player.moveQueueItem(i, s.index + 1 + to) } }
            }
        }
        Hairline()
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s12, vertical = Space.sm), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            ShuffleButton(s, vm.player); IconBtn(R.drawable.ic_skip_previous_fill, stringResource(R.string.previous), vm.player::previous, size = Sizing.iconHead); BigPlay(s, vm.player, Sizing.play); IconBtn(R.drawable.ic_skip_next_fill, stringResource(R.string.next), vm.player::next, size = Sizing.iconHead); RepeatButton(s, vm.player)
        }
    }
}

@Composable
fun TranscriptScreen(vm: PlayerViewModel = hiltViewModel(), onSpeed: () -> Unit) {
    val res = LocalResources.current
    val s by vm.state.collectAsStateWithLifecycle()
    val lines by vm.transcript.collectAsStateWithLifecycle()
    val position by vm.position.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val share = rememberShare()
    val list = rememberLazyListState()
    val t = s.current
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val c = DarkColors // the transcript stays dark in both themes, like its artwork colour
    val all = lines.orEmpty()
    val current = all.indexOfLast { it.startMs <= position }
    val shown = if (query.isBlank()) all else all.filter { SearchText.fold(query) in SearchText.key(it.text) }
    LaunchedEffect(current, query) { if (query.isBlank() && current >= 0) list.animateScrollToItem((current - 1).coerceAtLeast(0)) }
    CompositionLocalProvider(LocalColors provides c, androidx.compose.material3.LocalContentColor provides DarkColors.textPrimary) {
        Column(Modifier.fillMaxSize().background((t?.tone() ?: Tone.HINDI).field(c)).statusBarsPadding().windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))) {
            DarkPageBars()
            Row(Modifier.padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(R.drawable.ic_keyboard_arrow_down, stringResource(R.string.close_transcript), nav::back, size = Sizing.iconHead)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    if (searching) BasicTextField(query, { query = it }, Modifier.fillMaxWidth().padding(Space.sm).semantics { contentDescription = res.getString(R.string.search_transcript) }, singleLine = true, textStyle = Type.body.copy(color = DarkColors.textPrimary), cursorBrush = SolidColor(DarkColors.textPrimary))
                    else { SText(t?.numbered().orEmpty(), style = Type.titleMd, weight = FontWeight.SemiBold, maxLines = 1); SText(t?.let { "${it.artistName} · ${it.seriesTitle}" }.orEmpty(), style = Type.label, color = c.textSecondary, maxLines = 1) }
                }
                IconBtn(if (searching) R.drawable.ic_close else R.drawable.ic_search, if (searching) stringResource(R.string.close_search) else stringResource(R.string.search_transcript), { searching = !searching; query = "" }, enabled = all.isNotEmpty())
            }
            Box(Modifier.weight(1f)) {
                when {
                    lines == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), c.primary)
                    all.isEmpty() -> MessageState(stringResource(R.string.no_transcript_yet), stringResource(R.string.the_audio_source_doesnt_provide_a_transcript))
                    else -> LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(horizontal = Space.page, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        items(shown, { it.startMs }) { l -> SText(l.text, Modifier.fillMaxWidth().clickable { vm.player.seekTo(l.startMs) }, Type.section, c.textPrimary.copy(alpha = if (all.indexOf(l) == current || query.isNotBlank()) 1f else .55f)) }
                    }
                }
            }
            Column(Modifier.background(c.deepBg).navigationBarsPadding().padding(horizontal = Space.page, vertical = Space.sm)) {
                ScrubberBar(position, s.durationMs, false, vm.player::seekTo)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    TextAction(PlaybackRules.speedLabel(s.speed), onSpeed, Modifier.offset(x = -Space.sm), color = DarkColors.textPrimary)
                    BigPlay(s, vm.player, 48.dp)
                    IconBtn(R.drawable.ic_share, stringResource(R.string.share), { t?.let { share("${it.numbered()} · ${it.seriesTitle} · ${it.artistName}") } }, Modifier.offset(x = Space.gap), size = Sizing.icon)
                }
            }
        }
    }
}

@HiltViewModel
class RelatedViewModel @Inject constructor(private val catalog: CatalogRepository, private val player: PlayerController) : ViewModel() {
    val results = MutableStateFlow<SearchResults?>(null)
    fun load(trackId: String) { if (results.value == null) viewModelScope.launch { results.value = catalog.track(trackId)?.let { catalog.related(it) } ?: SearchResults(emptyList(), emptyList(), emptyList()) } }
    fun play(t: AudioTrack, context: String) { val l = results.value?.tracks ?: return; player.play(l, l.indexOf(t), context) }
}

@Composable
fun RelatedScreen(trackId: String, vm: RelatedViewModel = hiltViewModel()) {
    LaunchedEffect(trackId) { vm.load(trackId) }
    val r by vm.results.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.similar), nav::back)
        val x = r
        when {
            x == null -> ListSkeleton()
            x.isEmpty -> MessageState(stringResource(R.string.nothing_similar_yet), stringResource(R.string.explore_the_categories_to_find_more_audio), action = stringResource(R.string.browse_categories), style = PillStyle.PRIMARY, onAction = { nav.go(Route.BrowseAll) })
            else -> LazyColumn(contentPadding = PaddingValues(bottom = Space.xl)) {
                item {
                    SectionTitle(stringResource(R.string.albums_and_series), Modifier.padding(bottom = Space.s12))
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.gap)) { items(x.series, { it.id }) { s -> SeriesCard(s, { nav.go(Route.Series(s.id)) }) } }
                }
                if (x.tracks.isNotEmpty()) item { SectionTitle(stringResource(R.string.tracks), Modifier.padding(top = Space.xl, bottom = Space.xs)) }
                items(x.tracks, { it.id }) { t -> val context = stringResource(R.string.similar); TrackRow(t, { vm.play(t, context) }) }
            }
        }
    }
}
