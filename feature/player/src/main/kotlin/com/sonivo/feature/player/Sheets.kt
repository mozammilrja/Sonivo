package com.sonivo.feature.player

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = SheetShape, containerColor = if (Sonivo.colors.isDark) Sonivo.colors.elevated else Sonivo.colors.surface,
    contentColor = Sonivo.colors.textPrimary, dragHandle = { Box(Modifier.padding(vertical = Space.s12).size(40.dp, 4.dp).background(Sonivo.colors.textMuted, CircleShape).described(stringResource(R.string.close))) },
) { Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.page).padding(bottom = Space.lg), content = content) }

@Composable
private fun SheetTitle(title: String, onDone: () -> Unit) = Row(Modifier.padding(bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) { SText(title, Modifier.weight(1f).semantics { heading() }, Type.section); TextAction(stringResource(R.string.done), onDone, Modifier.offset(x = Space.sm), color = Sonivo.colors.primary) }

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth().heightIn(min = Space.touch).selectable(selected, role = Role.RadioButton, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        SText(label, Modifier.weight(1f), weight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) c.primary else c.textPrimary)
        if (selected) SIcon(R.drawable.ic_check, null, size = Sizing.icon, tint = c.primary)
    }
}

@Composable
fun SpeedSheet(onClose: () -> Unit, vm: PlayerViewModel = hiltViewModel()) = Sheet(onClose) {
    val s by vm.userSettings.collectAsStateWithLifecycle()
    SheetTitle(stringResource(R.string.playback_speed), onClose)
    PlaybackRules.SPEEDS.forEach { v -> Choice(if (v == 1f) stringResource(R.string.n_1_0x_normal) else PlaybackRules.speedLabel(v), s.discourseSpeed == v) { vm.player.setSpeed(v) } }
    Hairline(Modifier.padding(vertical = Space.sm))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Space.md)) { SText(stringResource(R.string.skip_silence), weight = FontWeight.Medium); SText(stringResource(R.string.trim_long_pauses_in_spoken_audio), style = Type.label, color = Sonivo.colors.textSecondary) }
        SSwitch(s.skipSilence, vm::skipSilence, label = stringResource(R.string.skip_silence))
    }
}

@Composable
fun TimerSheet(onClose: () -> Unit, vm: PlayerViewModel = hiltViewModel()) = Sheet(onClose) {
    val timer by vm.timer.collectAsStateWithLifecycle()
    SheetTitle(stringResource(R.string.sleep_timer), onClose)
    (timer as? SleepTimerState.Until)?.let { t ->
        val left by produceState(t.endsAt - System.currentTimeMillis(), t) { while (true) { value = t.endsAt - System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
        SText(stringResource(R.string.stops_in, Durations.clock(left)), Modifier, Type.label, Sonivo.colors.textSecondary)
    }
    PlaybackRules.TIMER_MINUTES.forEach { m -> Choice(if (m == 60) stringResource(R.string.n_1_hour) else count(R.plurals.minutes, m), (timer as? SleepTimerState.Until)?.minutes == m) { vm.player.setSleepTimer(m) } }
    val now by vm.state.collectAsStateWithLifecycle()
    if (!now.isLive) Choice(stringResource(R.string.end_of_track), timer == SleepTimerState.EndOfTrack) { vm.player.sleepAtEndOfTrack() }
    if (timer != SleepTimerState.Off) Pill(stringResource(R.string.turn_off_timer), { vm.player.cancelSleepTimer(); onClose() }, Modifier.padding(top = Space.sm).fillMaxWidth(), PillStyle.OUTLINE)
}

@Composable
fun OutputSheet(onClose: () -> Unit, vm: PlayerViewModel = hiltViewModel()) = Sheet(onClose) {
    val outputs by vm.outputs.collectAsStateWithLifecycle()
    val c = Sonivo.colors
    SheetTitle(stringResource(R.string.listening_on), onClose)
    outputs.forEach { o ->
        Row(Modifier.fillMaxWidth().heightIn(min = Sizing.row).selectable(o.active, role = Role.RadioButton) { vm.player.selectOutput(o.id) }, Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
            SIcon(if (o.kind == OutputKind.PHONE) R.drawable.ic_smartphone else R.drawable.ic_headphones, null, tint = if (o.active) c.primary else c.textSecondary)
            Column(Modifier.weight(1f)) { SText(o.name, weight = FontWeight.Medium, color = if (o.active) c.primary else c.textPrimary); SText(when (o.kind) { OutputKind.PHONE -> stringResource(R.string.speaker); OutputKind.BLUETOOTH -> stringResource(R.string.bluetooth_connected); OutputKind.WIRED -> stringResource(R.string.wired); OutputKind.USB -> stringResource(R.string.usb); OutputKind.OTHER -> stringResource(R.string.external) }, style = Type.label, color = c.textSecondary) }
            if (o.active) SIcon(R.drawable.ic_check, stringResource(R.string.active), size = Sizing.icon, tint = c.primary)
        }
    }
    SText(stringResource(R.string.pair_bluetooth_headphones_or_speakers_in_androids), Modifier.padding(top = Space.sm), Type.label, c.textMuted)
}

@HiltViewModel
class TrackOptionsViewModel @Inject constructor(private val library: LibraryRepository, private val downloads: DownloadRepository, private val player: PlayerController) : ViewModel() {
    fun liked(id: String) = library.isLiked(id)
    fun download(id: String) = downloads.status(id)
    val current = player.state.map { it.current?.id }
    fun like(id: String, on: Boolean) { lasting.launch { library.setLiked(id, on) } }
    fun toggleDownload(id: String, exists: Boolean) { lasting.launch { if (exists) downloads.remove(id) else downloads.enqueue(listOf(id)) } }
    fun queue(t: AudioTrack) = player.addToQueue(listOf(t))
}

@Composable
fun TrackOptionsSheet(track: AudioTrack, onClose: () -> Unit, vm: TrackOptionsViewModel = hiltViewModel()) = Sheet(onClose) {
    val nav = LocalNavigator.current
    val res = LocalResources.current
    val c = Sonivo.colors
    val share = rememberShare()
    val liked by remember(track.id) { vm.liked(track.id) }.collectAsStateWithLifecycle(false)
    val download by remember(track.id) { vm.download(track.id) }.collectAsStateWithLifecycle(null)
    val current by vm.current.collectAsStateWithLifecycle(null)
    Row(Modifier.padding(bottom = Space.sm), Arrangement.spacedBy(Space.gap), Alignment.CenterVertically) {
        Artwork(track.artworkUrl, Modifier.size(Sizing.track), if (track.kind == TrackKind.DISCOURSE) PodcastShape else AlbumShape, name = track.title, tone = track.tone())
        Column(Modifier.weight(1f)) { SText(track.numbered(), weight = FontWeight.SemiBold, maxLines = 2); SText("${track.artistName} · ${track.seriesTitle}", style = Type.label, color = c.textSecondary, maxLines = 1)
            SText(listOf(track.sourceName(), track.rights.licence).filter { it.isNotBlank() }.joinToString(" · "), style = Type.label, color = c.textSecondary, maxLines = 1) }
    }
    Hairline()
    @Composable fun option(icon: Int, label: String, tint: androidx.compose.ui.graphics.Color = c.textSecondary, close: Boolean = true, act: () -> Unit) =
        Row(Modifier.fillMaxWidth().heightIn(min = Space.touch).clickable(role = Role.Button) { act(); if (close) onClose() }, Arrangement.spacedBy(Space.md), Alignment.CenterVertically) { SIcon(icon, null, tint = tint); SText(label) }
    option(if (liked) R.drawable.ic_favorite_fill else R.drawable.ic_favorite, if (liked) stringResource(R.string.remove_from_liked_2) else stringResource(R.string.add_to_liked), if (liked) c.primary else c.textSecondary, close = false) { vm.like(track.id, !liked) }
    option(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist)) { nav.go(Route.AddToPlaylist(track.id)) }
    if (track.available) option(R.drawable.ic_queue_music, stringResource(R.string.add_to_queue)) { vm.queue(track); nav.message(res.getString(R.string.added_to_queue)) }
    if (track.available && (track.downloadable || download != null)) option(R.drawable.ic_arrow_circle_down, when (download?.status) { null -> stringResource(R.string.download); DownloadStatus.COMPLETED -> stringResource(R.string.remove_download); else -> stringResource(R.string.cancel_download) }, if (download?.status == DownloadStatus.COMPLETED) c.primary else c.textSecondary) {
        val exists = download != null
        vm.toggleDownload(track.id, exists)
        if (exists) nav.message(res.getString(R.string.download_removed)) else nav.message(res.getString(R.string.downloading_2), res.getString(R.string.view)) { nav.go(Route.ActiveDownloads) }
    }
    option(R.drawable.ic_album, when (track.kind) { TrackKind.DISCOURSE -> stringResource(R.string.go_to_series); TrackKind.RADIO -> stringResource(R.string.go_to_station); else -> stringResource(R.string.go_to_album) }) { nav.go(Route.Series(track.seriesId)) }
    option(R.drawable.ic_person, stringResource(R.string.more_from, track.artistName)) { nav.go(Route.Artist(track.artistId)) }
    option(R.drawable.ic_auto_awesome, stringResource(R.string.similar)) { nav.go(Route.Related(track.id)) }
    option(R.drawable.ic_share, stringResource(R.string.share)) { share("${track.numbered()} · ${track.seriesTitle} · ${track.artistName}") }
}
