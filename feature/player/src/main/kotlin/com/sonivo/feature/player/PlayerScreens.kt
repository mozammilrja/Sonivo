package com.sonivo.feature.player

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
    MiniPlayerBar(s, t, position, output, { nav.go(Route.NowPlaying) }, vm.player::togglePlay, nav::audioOutput)
}

@Composable
fun MiniPlayerBar(s: PlayerState, t: AudioTrack, position: Long, output: OutputDevice?, onOpen: () -> Unit, onToggle: () -> Unit, onOutput: () -> Unit) {
    val c = Sonivo.colors
    val external = output != null && output.kind != OutputKind.PHONE
    Column(Modifier.fillMaxWidth().background(c.deepBg).testTag("mini_player")) {
        ProgressLine(if (s.isLive) 1f else if (s.durationMs > 0) position.toFloat() / s.durationMs else 0f, height = 2.dp, color = c.highlight, track = c.divider)
        Row(Modifier.clickable(onClickLabel = "Open player", onClick = onOpen).padding(start = Space.page, end = Space.sm, top = Space.sm, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            Artwork(t.artworkUrl, Modifier.size(42.dp), if (t.kind == TrackKind.DISCOURSE) PodcastShape else AlbumShape, name = t.title, tone = t.tone())
            Column(Modifier.weight(1f).padding(start = 14.dp, end = Space.sm)) {
                SText(t.title, weight = FontWeight.Medium, maxLines = 1)
                SText(if (s.error != null) "Couldn't play this track" else if (external) "${t.artistName} · ${output.name}" else t.artistName, Modifier.padding(top = 1.dp), Type.label, if (s.error != null) c.error else c.textSecondary, maxLines = 1)
            }
            if (external) IconBtn(R.drawable.ic_headphones, "Audio output", onOutput, size = 20.dp, tint = c.primary)
            if (s.isBuffering) Box(Modifier.size(Space.touch).clip(CircleShape).clickable(onClickLabel = "Pause", role = Role.Button, onClick = onToggle), Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp).semantics { contentDescription = "Buffering" }, c.primary, 2.dp) }
            else IconBtn(if (s.isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (s.isPlaying) "Pause" else "Play", onToggle, size = 28.dp)
        }
    }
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
    if (t == null) { Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) { TopBar("", nav::back); MessageState("Nothing is playing", "Pick a series or some music to start listening.", action = "Explore Sonivo", onAction = { nav.go(Route.Home) }) }; return }
    val field = t.tone().field(c)
    val landscape = LocalConfiguration.current.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.screenHeightDp < 600 }
    val art: @Composable (Modifier) -> Unit = { m -> PlayerArtwork(s, t, m, vm.player::retry) }
    val controls: @Composable () -> Unit = {
        TitleRow(t, liked, vm::toggleLike) { nav.go(Route.Artist(t.artistId)) }
        Scrubber(vm, s, t)
        Controls(s, vm.player)
        if (s.error != null) SText("Tap retry or skip to the next one.", Modifier.padding(top = Space.sm), Type.label, c.textSecondary)
        // Four quiet choices in one row, evenly spread; what is active is lit.
        val external = output != null && output?.kind != OutputKind.PHONE
        Row(Modifier.fillMaxWidth().padding(top = Space.xs), Arrangement.SpaceBetween) {
            if (s.isDiscourse) Extra(null, PlaybackRules.speedLabel(s.speed), "Playback speed", s.speed != 1f, onSpeed) else Extra(R.drawable.ic_auto_awesome, "Similar", "More like this", false) { nav.go(Route.Related(t.id)) }
            Extra(R.drawable.ic_bedtime, if (timer == SleepTimerState.Off) "Sleep" else "On", if (timer == SleepTimerState.Off) "Sleep timer" else "Sleep timer on", timer != SleepTimerState.Off, onTimer)
            Extra(if (external) R.drawable.ic_headphones else R.drawable.ic_smartphone, output?.name?.takeIf { external } ?: "Phone", "Audio output", external, nav::audioOutput)
            if (s.isDiscourse) Extra(R.drawable.ic_subtitles, "Text", "Transcript", false) { nav.go(Route.Transcript) }
            Extra(R.drawable.ic_queue_music, "Queue", "Queue", false) { nav.go(Route.Queue) }
        }
    }
    if (landscape) Row(Modifier.fillMaxSize().background(c.deepBg)) {
        Box(Modifier.fillMaxHeight().background(field).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)).padding(Space.page), Alignment.Center) { art(Modifier.fillMaxHeight().aspectRatio(1f, true)) }
        Column(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.End + WindowInsetsSides.Vertical)).verticalScroll(rememberScrollState()).padding(horizontal = Space.page), Arrangement.spacedBy(Space.xs)) { Header(s, t); controls() }
    } else BoxWithConstraints(Modifier.fillMaxSize().background(c.deepBg)) {
        // The cover gives way on short screens so the controls always fit.
        val side = minOf(maxWidth - 40.dp, maxHeight * .5f - 64.dp, 460.dp).coerceAtLeast(120.dp)
        Column(Modifier.fillMaxSize()) {
            // Two flat grounds with a hard edge: the tone of the content above, the controls below.
            Column(Modifier.fillMaxWidth().background(field).statusBarsPadding().padding(horizontal = Space.page).padding(bottom = Space.lg)) { Header(s, t); art(Modifier.padding(top = Space.sm).size(side)) }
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
    Column(Modifier.widthIn(min = 56.dp, max = 84.dp).heightIn(min = 56.dp).clip(AlbumShape).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = description; if (label != description) stateDescription = label }, Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.height(24.dp), Alignment.Center) { if (icon != null) SIcon(icon, null, size = 21.dp, tint = color) else SText(label, style = Type.time, color = color, maxLines = 1) }
        SText(if (icon == null) "Speed" else label, Modifier.padding(top = 3.dp), Type.small, color, maxLines = 1)
    }
}

@Composable
private fun Header(s: PlayerState, t: AudioTrack) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(R.drawable.ic_keyboard_arrow_down, "Collapse player", nav::back, Modifier.offset(x = (-12).dp), size = 30.dp)
        Column(Modifier.weight(1f)) {
            SText(when { s.isBuffering -> "Buffering"; t.kind == TrackKind.RADIO -> "Live radio"; t.kind == TrackKind.DISCOURSE -> "Playing from series"; else -> "Playing from album" }, style = Type.small, color = c.textSecondary)
            SText(s.contextTitle, style = Type.label, weight = FontWeight.SemiBold, maxLines = 1)
        }
        IconBtn(R.drawable.ic_more_vert, "Track options", { nav.trackOptions(t) }, Modifier.offset(x = 12.dp))
    }
}

@Composable
private fun PlayerArtwork(s: PlayerState, t: AudioTrack, modifier: Modifier, onRetry: () -> Unit) {
    val shape = if (t.kind == TrackKind.DISCOURSE) RoundedCornerShape(20.dp) else AlbumShape
    Box(modifier.clip(shape), Alignment.Center) {
        Artwork(t.artworkUrl, Modifier.fillMaxSize(), shape, "Artwork of ${t.seriesTitle}", name = t.seriesTitle, tone = Tone.PLAIN)
        if (s.isBuffering) Box(Modifier.size(64.dp).background(Color(0xD90E0912), CircleShape), Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp).semantics { contentDescription = "Buffering" }, DarkColors.primary, 3.dp) }
        s.error?.let { e ->
            Column(Modifier.fillMaxSize().background(Color(0xEB0E0912)).padding(Space.page), Arrangement.Center) {
                SText("Couldn't play this track", style = Type.section, color = DarkColors.textPrimary)
                SText(e, Modifier.padding(top = Space.xs), Type.label, DarkColors.textSecondary)
                Box(Modifier.padding(top = Space.md).heightIn(min = 44.dp).clip(CircleShape).background(DarkColors.primary).clickable(role = Role.Button, onClick = onRetry).padding(horizontal = Space.page), Alignment.Center) { SText("Retry Playback", weight = FontWeight.SemiBold, color = DarkColors.onPrimary) }
            }
        }
    }
}

@Composable
private fun TitleRow(t: AudioTrack, liked: Boolean, onLike: () -> Unit, onArtist: () -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            SText(t.numbered(), Modifier.semantics { heading() }, Type.headline, maxLines = 2)
            SText(listOf(t.artistName, t.sourceName()).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.clickable(onClickLabel = "Open", onClick = onArtist).padding(vertical = Space.sm), color = c.textSecondary, maxLines = 1)
        }
        IconBtn(if (liked) R.drawable.ic_favorite_fill else R.drawable.ic_favorite, if (liked) "Remove from Liked Audio" else "Add to Liked Audio", onLike, Modifier.offset(x = 12.dp), size = 26.dp, tint = if (liked) c.primary else c.textSecondary)
    }
}

@Composable
private fun Scrubber(vm: PlayerViewModel, s: PlayerState, t: AudioTrack) {
    // Live streams have no position to move: the dial shows the station instead.
    if (s.isLive) return Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) { Dial(t.seriesId, Modifier.fillMaxWidth().height(44.dp)); SText("Live", Modifier.padding(top = Space.sm), Type.time, Sonivo.colors.primary) }
    val position by vm.position.collectAsStateWithLifecycle()
    ScrubberBar(position, s.durationMs, s.isDiscourse, vm.player::seekTo)
}

@Composable
fun ScrubberBar(position: Long, duration: Long, showRemaining: Boolean, onSeek: (Long) -> Unit) {
    val c = Sonivo.colors
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = (fraction * duration).toLong()
    val seek by rememberUpdatedState(onSeek)
    Column {
        Box(
            Modifier.fillMaxWidth().height(Space.touch).testTag("scrubber").semantics {
                contentDescription = "Position"; stateDescription = "${Durations.clock(shown)} of ${Durations.clock(duration)}"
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
private fun BigPlay(s: PlayerState, p: PlayerController, size: androidx.compose.ui.unit.Dp = 68.dp) {
    val c = Sonivo.colors
    val (icon, label) = when { s.error != null -> R.drawable.ic_refresh to "Retry"; s.isBuffering -> R.drawable.ic_hourglass_top to "Buffering"; s.isPlaying -> R.drawable.ic_pause_fill to "Pause"; else -> R.drawable.ic_play_arrow_fill to "Play" }
    Box(Modifier.size(size).clip(CircleShape).background(c.primary).clickable(role = Role.Button) { if (s.error != null) p.retry() else p.togglePlay() }.testTag("play_pause"), Alignment.Center) { SIcon(icon, label, size = size * .5f, tint = c.onPrimary) }
}

/** Five controls on one line for everything: spoken audio has its seconds where music has shuffle and repeat. */
@Composable
private fun Controls(s: PlayerState, p: PlayerController) {
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val live = s.isLive
        if (s.isDiscourse) SeekButton(false) { p.seekBy(-PlaybackRules.REWIND_MS) } else if (live) Spacer(Modifier.size(Space.touch)) else ShuffleButton(s, p)
        IconBtn(R.drawable.ic_skip_previous_fill, "Previous", p::previous, size = 32.dp, enabled = !live || s.queue.size > 1)
        BigPlay(s, p)
        IconBtn(R.drawable.ic_skip_next_fill, "Next", p::next, size = 32.dp, enabled = s.upNext.isNotEmpty() || s.shuffle || s.repeat != RepeatSetting.OFF)
        if (s.isDiscourse) SeekButton(true) { p.seekBy(PlaybackRules.FORWARD_MS) } else if (live) Spacer(Modifier.size(Space.touch)) else RepeatButton(s, p)
    }
}

@Composable private fun ShuffleButton(s: PlayerState, p: PlayerController) = IconBtn(R.drawable.ic_shuffle, if (s.shuffle) "Shuffle on" else "Shuffle off", p::toggleShuffle, tint = if (s.shuffle) Sonivo.colors.primary else Sonivo.colors.textSecondary)
@Composable private fun RepeatButton(s: PlayerState, p: PlayerController) = IconBtn(if (s.repeat == RepeatSetting.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, "Repeat ${s.repeat.name.lowercase()}", p::cycleRepeat, tint = if (s.repeat != RepeatSetting.OFF) Sonivo.colors.primary else Sonivo.colors.textSecondary)

/** Material Symbols has no "15" replay glyph, so the number is set inside the plain arrow, like its siblings. */
@Composable
private fun SeekButton(forward: Boolean, onClick: () -> Unit) = Box(Modifier.size(Space.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
    if (forward) SIcon(R.drawable.ic_forward_30, "Forward 30 seconds", size = 32.dp)
    else { SIcon(R.drawable.ic_replay, "Rewind 15 seconds", size = 32.dp); SText("15", Modifier.offset(y = 2.dp).clearAndSetSemantics { }, Type.small.copy(fontSize = 8.sp, letterSpacing = 0.sp), weight = FontWeight.SemiBold) }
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
        Row(Modifier.padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) { IconBtn(R.drawable.ic_keyboard_arrow_down, "Close queue", nav::back, size = 30.dp); Spacer(Modifier.weight(1f)); if (selected.isNotEmpty()) TextAction("Remove ${selected.size}", { selected.sortedDescending().forEach(vm.player::removeQueueItem); selected.clear() }, Modifier.padding(end = Space.sm), c.primary) }
        SText("Queue", Modifier.padding(horizontal = Space.page).padding(bottom = Space.s12).semantics { heading() }, Type.headline)
        LazyColumn(Modifier.weight(1f), list) {
            s.current?.let { t ->
                item(key = "head") { SText("Now playing", Modifier.padding(horizontal = Space.page).semantics { heading() }, Type.label, c.textSecondary) }
                item(key = "now") { TrackRow(t, { nav.go(Route.NowPlaying) }, active = true, title = t.numbered(), subtitle = "${t.artistName} · ${t.seriesTitle}") { } }
            }
            if (order.isNotEmpty()) item(key = "next") { SectionTitle("Next from ${s.contextTitle}", Modifier.padding(top = Space.lg, bottom = Space.xs), action = "Clear", onAction = vm.player::clearUpNext) }
            else item(key = "empty") { SText("Nothing else in the queue. Use \"Add to queue\" in any track menu.", Modifier.padding(Space.page), color = c.textSecondary) }
            itemsIndexed(order, { _, (i, t) -> "q-$i-${t.id}" }) { pos, (i, t) ->
                TrackRow(
                    t, { vm.player.skipToQueueIndex(i) }, drag.itemModifier("q-$i-${t.id}"), title = t.numbered(), artSize = 44.dp,
                    leading = { val on = i in selected; Box(Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Checkbox) { if (on) selected.remove(i) else selected.add(i) }, Alignment.Center) { SIcon(if (on) R.drawable.ic_check_circle else R.drawable.ic_radio_button_unchecked, "Select ${t.title}", size = 20.dp, tint = if (on) c.primary else c.textSecondary) } },
                ) { if (!s.shuffle) DragHandle(drag, "q-$i-${t.id}", pos, order.size) { to -> vm.player.moveQueueItem(i, s.index + 1 + to) } }
            }
        }
        Hairline()
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s12, vertical = Space.sm), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            ShuffleButton(s, vm.player); IconBtn(R.drawable.ic_skip_previous, "Previous", vm.player::previous, size = 30.dp); BigPlay(s, vm.player, 52.dp); IconBtn(R.drawable.ic_skip_next, "Next", vm.player::next, size = 30.dp); RepeatButton(s, vm.player)
        }
    }
}

@Composable
fun TranscriptScreen(vm: PlayerViewModel = hiltViewModel(), onSpeed: () -> Unit) {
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
    CompositionLocalProvider(LocalColors provides c, androidx.compose.material3.LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxSize().background((t?.tone() ?: Tone.HINDI).field(c)).systemBarsPadding()) {
            Row(Modifier.padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(R.drawable.ic_keyboard_arrow_down, "Close transcript", nav::back)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    if (searching) BasicTextField(query, { query = it }, Modifier.fillMaxWidth().padding(Space.sm).semantics { contentDescription = "Search transcript" }, singleLine = true, textStyle = Type.body.copy(color = Color.White), cursorBrush = SolidColor(Color.White))
                    else { SText(t?.numbered().orEmpty(), style = Type.titleMd, weight = FontWeight.SemiBold, maxLines = 1); SText(t?.let { "${it.artistName} · ${it.seriesTitle}" }.orEmpty(), style = Type.label, color = c.textSecondary, maxLines = 1) }
                }
                IconBtn(if (searching) R.drawable.ic_close else R.drawable.ic_search, if (searching) "Close search" else "Search transcript", { searching = !searching; query = "" }, enabled = all.isNotEmpty())
            }
            Box(Modifier.weight(1f)) {
                when {
                    lines == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), c.primary)
                    all.isEmpty() -> MessageState("No transcript yet", "The audio source doesn't provide a transcript for this track.")
                    else -> LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(horizontal = Space.page, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        items(shown, { it.startMs }) { l -> SText(l.text, Modifier.fillMaxWidth().clickable { vm.player.seekTo(l.startMs) }, Type.section, c.textPrimary.copy(alpha = if (all.indexOf(l) == current || query.isNotBlank()) 1f else .55f)) }
                    }
                }
            }
            Column(Modifier.background(c.deepBg).padding(horizontal = Space.page, vertical = Space.sm)) {
                ScrubberBar(position, s.durationMs, false, vm.player::seekTo)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    TextAction(PlaybackRules.speedLabel(s.speed), onSpeed, color = Color.White)
                    BigPlay(s, vm.player, 48.dp)
                    IconBtn(R.drawable.ic_share, "Share", { t?.let { share("${it.numbered()} · ${it.seriesTitle} · ${it.artistName}") } }, size = 20.dp)
                }
            }
        }
    }
}

@HiltViewModel
class RelatedViewModel @Inject constructor(private val catalog: CatalogRepository, private val player: PlayerController) : ViewModel() {
    val results = MutableStateFlow<SearchResults?>(null)
    fun load(trackId: String) { if (results.value == null) viewModelScope.launch { results.value = catalog.track(trackId)?.let { catalog.related(it) } ?: SearchResults(emptyList(), emptyList(), emptyList()) } }
    fun play(t: AudioTrack) { val l = results.value?.tracks ?: return; player.play(l, l.indexOf(t), "More like this") }
}

@Composable
fun RelatedScreen(trackId: String, vm: RelatedViewModel = hiltViewModel()) {
    LaunchedEffect(trackId) { vm.load(trackId) }
    val r by vm.results.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize()) {
        TopBar("More like this", nav::back)
        val x = r
        when {
            x == null -> ListSkeleton()
            x.isEmpty -> MessageState("Nothing similar yet", "Explore the categories to find more audio.", action = "Browse categories", style = PillStyle.PRIMARY, onAction = { nav.go(Route.BrowseAll) })
            else -> LazyColumn(contentPadding = PaddingValues(bottom = Space.lg)) {
                item {
                    SectionTitle("Similar albums & series", Modifier.padding(bottom = Space.s12))
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.s12)) { items(x.series, { it.id }) { s -> SeriesCard(s, { nav.go(Route.Series(s.id)) }) } }
                }
                if (x.tracks.isNotEmpty()) item { SectionTitle("Recommended tracks", Modifier.padding(top = Space.xl, bottom = Space.xs)) }
                items(x.tracks, { it.id }) { t -> TrackRow(t, { vm.play(t) }) }
            }
        }
    }
}
