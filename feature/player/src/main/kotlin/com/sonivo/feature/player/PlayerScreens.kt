package com.sonivo.feature.player

import android.content.res.Configuration
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
    fun toggleLike() { val t = state.value.current ?: return; viewModelScope.launch { library.setLiked(t.id, !liked.value) } }
    fun skipSilence(on: Boolean) { viewModelScope.launch { settings.update { it.copy(skipSilence = on) } } }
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
    Column(Modifier.padding(horizontal = Space.sm).padding(bottom = Space.xs).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (c.isDark) t.tone().mini else c.surface).testTag("mini_player")) {
        Row(Modifier.clickable(onClickLabel = "Open player", onClick = onOpen).padding(start = Space.sm, top = Space.xs, bottom = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Artwork(t.artworkUrl, Modifier.size(40.dp))
            Column(Modifier.weight(1f).padding(horizontal = Space.s12)) {
                SText(t.numbered(), weight = FontWeight.Medium, maxLines = 1)
                if (external) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { SIcon(R.drawable.ic_speaker_group, null, size = 12.dp, tint = c.primary); SText(output.name, style = Type.label, color = c.primary, maxLines = 1) }
                else SText(if (s.error != null) "Couldn't play this track" else t.artistName, style = Type.label, color = c.textSecondary, maxLines = 1)
            }
            IconBtn(R.drawable.ic_speaker_group, "Audio output", onOutput, size = 20.dp, tint = if (external) c.primary else c.textSecondary)
            if (s.isBuffering) Box(Modifier.size(Space.touch).clip(CircleShape).clickable(onClickLabel = "Pause", role = Role.Button, onClick = onToggle), Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp).semantics { contentDescription = "Buffering" }, c.primary, 2.dp) }
            else IconBtn(if (s.isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (s.isPlaying) "Pause" else "Play", onToggle)
        }
        ProgressLine(if (s.durationMs > 0) position.toFloat() / s.durationMs else 0f, height = 2.dp, color = if (c.isDark) c.textPrimary else c.primary, track = c.textPrimary.copy(alpha = .15f))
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
    if (t == null) { Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) { TopBar("", nav::back); MessageState("Nothing is playing", "Pick a series or some music to start listening.", action = "Explore Sonivo", onAction = { nav.go(Route.Home) }) }; return }
    val tone = if (s.error != null) Tone.ERROR else t.tone()
    val landscape = LocalConfiguration.current.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.screenHeightDp < 600 }
    val art: @Composable (Modifier) -> Unit = { m -> PlayerArtwork(s, t, m, vm.player::retry) }
    val controls: @Composable () -> Unit = {
        TitleRow(t, liked, vm::toggleLike) { nav.go(Route.Artist(t.artistId)) }
        Scrubber(vm, s)
        if (s.isDiscourse) DiscourseControls(s, timer, vm.player, onSpeed, onTimer) else MusicControls(s, vm.player)
        if (s.error != null) Row(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) { SIcon(R.drawable.ic_wifi_off, null, size = 18.dp); SText("Tap retry or skip to next", style = Type.label) }
    }
    if (landscape) Row(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(if (c.isDark) Color(0xFF2E3B33) else tone.top(c), c.background, c.deepBg))).systemBarsPadding().padding(horizontal = Space.lg, vertical = Space.s12), Arrangement.spacedBy(Space.lg), Alignment.CenterVertically) {
        art(Modifier.fillMaxHeight().aspectRatio(1f, true))
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.xs)) { Header(s, t, true); controls() }
    } else BoxWithConstraints(Modifier.fillMaxSize().vertical(tone.player(c)).systemBarsPadding()) {
        // The artwork gives way on short screens so the controls always fit.
        val side = minOf(maxWidth - 48.dp, maxHeight - 400.dp, 480.dp).coerceAtLeast(120.dp)
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().align(Alignment.TopCenter).padding(horizontal = Space.lg, vertical = Space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Header(s, t, false)
            Spacer(Modifier.weight(1f)); art(Modifier.size(side)); Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                controls()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val external = output != null && output?.kind != OutputKind.PHONE
                    Row(Modifier.weight(1f).heightIn(min = Space.touch).clickable(onClick = nav::audioOutput).semantics(mergeDescendants = true) { contentDescription = "Audio output" }, Arrangement.spacedBy(Space.xs), Alignment.CenterVertically) {
                        SIcon(R.drawable.ic_speaker_group, null, size = 20.dp, tint = if (external) c.primary else c.textSecondary); SText(output?.name ?: "This phone", style = Type.label, color = if (external) c.primary else c.textSecondary, maxLines = 1)
                    }
                    if (!s.isDiscourse) IconBtn(R.drawable.ic_bedtime, if (timer == SleepTimerState.Off) "Sleep timer" else "Sleep timer on", onTimer, size = 20.dp, tint = if (timer == SleepTimerState.Off) c.textSecondary else c.primary)
                    if (s.isDiscourse) IconBtn(R.drawable.ic_subtitles, "Transcript", { nav.go(Route.Transcript) }, size = 20.dp, tint = c.textSecondary)
                    IconBtn(R.drawable.ic_auto_awesome, "More like this", { nav.go(Route.Related(t.id)) }, size = 20.dp, tint = c.textSecondary)
                    IconBtn(R.drawable.ic_queue_music, "Queue", { nav.go(Route.Queue) }, tint = c.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun Header(s: PlayerState, t: AudioTrack, landscape: Boolean) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(R.drawable.ic_keyboard_arrow_down, "Collapse player", nav::back, Modifier.offset(x = (-8).dp), size = 30.dp)
        Column(Modifier.weight(1f), horizontalAlignment = if (landscape) Alignment.Start else Alignment.CenterHorizontally) {
            SText(when { s.isBuffering -> "BUFFERING STREAM…"; t.kind == TrackKind.RADIO -> "LIVE RADIO"; t.kind == TrackKind.DISCOURSE -> "PLAYING FROM SERIES"; else -> "PLAYING FROM ALBUM" }, style = Type.overline, color = c.textSecondary)
            SText(s.contextTitle, style = Type.label, weight = FontWeight.SemiBold, maxLines = 1)
        }
        if (landscape) IconBtn(R.drawable.ic_queue_music, "Queue", { nav.go(Route.Queue) })
        IconBtn(R.drawable.ic_more_vert, "Track options", { nav.trackOptions(t) }, Modifier.offset(x = 8.dp))
    }
}

@Composable
private fun PlayerArtwork(s: PlayerState, t: AudioTrack, modifier: Modifier, onRetry: () -> Unit) {
    val c = Sonivo.colors
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.shadow(24.dp, shape).clip(shape), Alignment.Center) {
        Artwork(t.artworkUrl, Modifier.fillMaxSize(), shape, "Artwork of ${t.seriesTitle}")
        if (s.isBuffering) Box(Modifier.size(64.dp).background(Color.Black.copy(alpha = .7f), CircleShape), Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp).semantics { contentDescription = "Buffering" }, DarkColors.primary, 3.dp) }
        s.error?.let { e ->
            Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .78f)).padding(Space.md), Arrangement.Center, Alignment.CenterHorizontally) {
                SIcon(R.drawable.ic_error, null, size = 32.dp, tint = Color.White)
                SText("Couldn't play this track", Modifier.padding(top = Space.md), Type.titleMd, Color.White, FontWeight.Bold, align = TextAlign.Center)
                SText(e, Modifier.padding(top = Space.xs), Type.label, DarkColors.textSecondary, align = TextAlign.Center)
                Pill("Retry Playback", onRetry, Modifier.padding(top = Space.md), height = 40.dp)
            }
        }
    }
}

@Composable
private fun TitleRow(t: AudioTrack, liked: Boolean, onLike: () -> Unit, onArtist: () -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SText(t.numbered(), Modifier.semantics { heading() }, Type.headlineMd, maxLines = 2)
            SText(listOf(t.artistName, t.sourceName()).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.clickable(onClick = onArtist).padding(vertical = 2.dp), color = c.textSecondary, maxLines = 1)
        }
        IconBtn(if (liked) R.drawable.ic_check_circle else R.drawable.ic_add_circle, if (liked) "Remove from Liked Audio" else "Add to Liked Audio", onLike, size = 30.dp, tint = if (liked) c.primary else c.textPrimary)
    }
}

@Composable
private fun Scrubber(vm: PlayerViewModel, s: PlayerState) {
    if (s.isLive) { LiveLine(); return }
    val position by vm.position.collectAsStateWithLifecycle()
    ScrubberBar(position, s.durationMs, s.isDiscourse, vm.player::seekTo)
}

/** Live streams have no position to move. */
@Composable
private fun LiveLine() = Row(Modifier.fillMaxWidth().height(52.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).background(Sonivo.colors.error, CircleShape)); SText("LIVE", style = Type.label, weight = FontWeight.Bold)
    ProgressLine(1f, height = 6.dp, color = Sonivo.colors.textPrimary)
}

@Composable
fun ScrubberBar(position: Long, duration: Long, showRemaining: Boolean, onSeek: (Long) -> Unit) {
    val c = Sonivo.colors
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = (fraction * duration).toLong()
    val seek by rememberUpdatedState(onSeek)
    Column {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(32.dp).testTag("scrubber").semantics {
                contentDescription = "Position"; stateDescription = "${Durations.clock(shown)} of ${Durations.clock(duration)}"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { f -> seek((f.coerceIn(0f, 1f) * duration).toLong()); true }
            }.pointerInput(duration) { detectTapGestures { o -> seek((o.x / size.width * duration).toLong()) } }
                .pointerInput(duration) {
                    detectHorizontalDragGestures({ drag = (it.x / size.width).coerceIn(0f, 1f) }, { drag?.let { seek((it * duration).toLong()) }; drag = null }, { drag = null }) { change, _ -> change.consume(); drag = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
            Alignment.CenterStart,
        ) {
            ProgressLine(fraction, height = 6.dp, color = c.textPrimary, track = c.textPrimary.copy(alpha = .2f))
            Box(Modifier.offset(x = (maxWidth - 14.dp) * fraction).size(14.dp).background(c.textPrimary, CircleShape))
        }
        Row { SText(Durations.clock(shown), Modifier.weight(1f), Type.label, c.textSecondary); SText(if (showRemaining) "-" + Durations.clock(duration - shown) else Durations.clock(duration), style = Type.label, color = c.textSecondary) }
    }
}

@Composable
private fun BigPlay(s: PlayerState, p: PlayerController, size: androidx.compose.ui.unit.Dp = 64.dp) {
    val c = Sonivo.colors
    val (icon, label) = when { s.error != null -> R.drawable.ic_refresh to "Retry"; s.isBuffering -> R.drawable.ic_hourglass_top to "Buffering"; s.isPlaying -> R.drawable.ic_pause_fill to "Pause"; else -> R.drawable.ic_play_arrow_fill to "Play" }
    Box(Modifier.size(size).clip(CircleShape).background(if (s.isBuffering) c.textSecondary else c.textPrimary).clickable(role = Role.Button) { if (s.error != null) p.retry() else p.togglePlay() }.testTag("play_pause"), Alignment.Center) { SIcon(icon, label, size = size * .56f, tint = c.background) }
}

@Composable
private fun MusicControls(s: PlayerState, p: PlayerController) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        ShuffleButton(s, p)
        IconBtn(R.drawable.ic_skip_previous, "Previous", p::previous, size = 32.dp)
        BigPlay(s, p)
        IconBtn(R.drawable.ic_skip_next, "Next", p::next, size = 32.dp, enabled = s.upNext.isNotEmpty() || s.shuffle || s.repeat != RepeatSetting.OFF)
        RepeatButton(s, p)
    }
}

@Composable private fun ShuffleButton(s: PlayerState, p: PlayerController) = IconBtn(R.drawable.ic_shuffle, if (s.shuffle) "Shuffle on" else "Shuffle off", p::toggleShuffle, tint = if (s.shuffle) Sonivo.colors.primary else Sonivo.colors.textSecondary)
@Composable private fun RepeatButton(s: PlayerState, p: PlayerController) = IconBtn(if (s.repeat == RepeatSetting.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, "Repeat ${s.repeat.name.lowercase()}", p::cycleRepeat, tint = if (s.repeat != RepeatSetting.OFF) Sonivo.colors.primary else Sonivo.colors.textSecondary)

@Composable
private fun DiscourseControls(s: PlayerState, timer: SleepTimerState, p: PlayerController, onSpeed: () -> Unit, onTimer: () -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Box(Modifier.size(Space.touch).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Playback speed", onClick = onSpeed), Alignment.Center) { SText(PlaybackRules.speedLabel(s.speed), weight = FontWeight.Bold, color = if (s.speed != 1f) c.primary else c.textSecondary, maxLines = 1) }
        if (s.error != null) IconBtn(R.drawable.ic_skip_previous, "Previous", p::previous, size = 32.dp) else SeekButton(false) { p.seekBy(-PlaybackRules.REWIND_MS) }
        BigPlay(s, p)
        if (s.error != null) IconBtn(R.drawable.ic_skip_next, "Next", p::next, size = 32.dp) else SeekButton(true) { p.seekBy(PlaybackRules.FORWARD_MS) }
        IconBtn(R.drawable.ic_bedtime, if (timer == SleepTimerState.Off) "Sleep timer" else "Sleep timer on", onTimer, tint = if (timer == SleepTimerState.Off) c.textSecondary else c.primary)
    }
}

/** Material Symbols has no "15" replay glyph, so the number is set inside the plain arrow, like its siblings. */
@Composable
private fun SeekButton(forward: Boolean, onClick: () -> Unit) = Box(Modifier.size(Space.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
    if (forward) SIcon(R.drawable.ic_forward_30, "Forward 30 seconds", size = 32.dp)
    else { SIcon(R.drawable.ic_replay, "Rewind 15 seconds", size = 32.dp); SText("15", Modifier.offset(y = 2.dp).clearAndSetSemantics { }, Type.overline.copy(fontSize = 8.sp, letterSpacing = 0.sp), weight = FontWeight.Bold) }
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
        Row(Modifier.padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_keyboard_arrow_down, "Close queue", nav::back)
            SText("Queue", Modifier.weight(1f).semantics { heading() }, Type.titleMd, weight = FontWeight.Bold, align = TextAlign.Center)
            if (selected.isEmpty()) Spacer(Modifier.size(Space.touch)) else TextAction("Remove ${selected.size}", { selected.sortedDescending().forEach(vm.player::removeQueueItem); selected.clear() }, color = c.primary)
        }
        LazyColumn(Modifier.weight(1f), list) {
            s.current?.let { t ->
                item(key = "head") { SectionTitle("Now playing", style = Type.titleMd.copy(fontWeight = FontWeight.Bold)) }
                item(key = "now") { TrackRow(t, { nav.go(Route.NowPlaying) }, active = true, title = t.numbered(), subtitle = "${t.artistName} · ${t.seriesTitle}") { Box(Modifier.size(Space.touch), Alignment.Center) { SIcon(R.drawable.ic_graphic_eq, null, size = 20.dp, tint = c.primary) } } }
            }
            if (order.isNotEmpty()) item(key = "next") { SectionTitle("Next from: ${s.contextTitle}", Modifier.padding(top = Space.md), Type.titleMd.copy(fontWeight = FontWeight.Bold), "Clear", vm.player::clearUpNext) }
            else item(key = "empty") { SText("Nothing else in the queue. Use \"Add to queue\" in any track menu.", Modifier.padding(Space.md), color = c.textSecondary) }
            itemsIndexed(order, { _, (i, t) -> "q-$i-${t.id}" }) { pos, (i, t) ->
                TrackRow(
                    t, { vm.player.skipToQueueIndex(i) }, drag.itemModifier("q-$i-${t.id}"), title = t.numbered(), artSize = 44.dp,
                    leading = { val on = i in selected; Box(Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Checkbox) { if (on) selected.remove(i) else selected.add(i) }, Alignment.Center) { SIcon(if (on) R.drawable.ic_check_circle else R.drawable.ic_radio_button_unchecked, "Select ${t.title}", size = 20.dp, tint = if (on) c.primary else c.textSecondary) } },
                ) { if (!s.shuffle) DragHandle(drag, "q-$i-${t.id}", pos, order.size) { to -> vm.player.moveQueueItem(i, s.index + 1 + to) } }
            }
        }
        Row(Modifier.fillMaxWidth().background(c.elevated).padding(horizontal = Space.md, vertical = Space.sm), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            ShuffleButton(s, vm.player); IconBtn(R.drawable.ic_skip_previous, "Previous", vm.player::previous, size = 30.dp); BigPlay(s, vm.player, 48.dp); IconBtn(R.drawable.ic_skip_next, "Next", vm.player::next, size = 30.dp); RepeatButton(s, vm.player)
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
        Column(Modifier.fillMaxSize().background(if (t?.language == ContentLanguage.ENGLISH) Color(0xFF1E3B5A) else Color(0xFF5D361A)).systemBarsPadding()) {
            Row(Modifier.padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(R.drawable.ic_keyboard_arrow_down, "Close transcript", nav::back)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (searching) BasicTextField(query, { query = it }, Modifier.fillMaxWidth().padding(Space.sm).semantics { contentDescription = "Search transcript" }, singleLine = true, textStyle = Type.body.copy(color = Color.White), cursorBrush = SolidColor(Color.White))
                    else { SText(t?.numbered().orEmpty(), style = Type.titleMd, weight = FontWeight.Bold, maxLines = 1); SText(t?.let { "${it.artistName} · ${it.seriesTitle}" }.orEmpty(), style = Type.label, color = c.textSecondary, maxLines = 1) }
                }
                IconBtn(if (searching) R.drawable.ic_close else R.drawable.ic_search, if (searching) "Close search" else "Search transcript", { searching = !searching; query = "" }, enabled = all.isNotEmpty())
            }
            Box(Modifier.weight(1f)) {
                when {
                    lines == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), Color.White)
                    all.isEmpty() -> MessageState("No transcript yet", "The audio source doesn't provide a transcript for this track.", icon = R.drawable.ic_subtitles)
                    else -> LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(horizontal = Space.lg, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        items(shown, { it.startMs }) { l -> SText(l.text, Modifier.fillMaxWidth().clickable { vm.player.seekTo(l.startMs) }, Type.headlineMd, Color.White.copy(alpha = if (all.indexOf(l) == current || query.isNotBlank()) 1f else .55f)) }
                    }
                }
            }
            Column(Modifier.background(Color.Black.copy(alpha = .22f)).padding(horizontal = Space.lg, vertical = Space.sm)) {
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
            x.isEmpty -> MessageState("Nothing similar yet", "Explore the categories to find more audio.", action = "Browse categories", style = PillStyle.WHITE, onAction = { nav.go(Route.BrowseAll) })
            else -> LazyColumn(contentPadding = PaddingValues(bottom = Space.lg)) {
                item {
                    SectionTitle("Similar albums & series", Modifier.padding(bottom = Space.s12), Type.titleLg)
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.s12)) { items(x.series, { it.id }) { s -> MediaCard(s.title, s.subtitle(), s.artworkUrl, { nav.go(Route.Series(s.id)) }) } }
                }
                if (x.tracks.isNotEmpty()) item { SectionTitle("Recommended tracks", Modifier.padding(top = Space.lg, bottom = Space.xs), Type.titleLg) }
                items(x.tracks, { it.id }) { t -> TrackRow(t, { vm.play(t) }) }
            }
        }
    }
}
