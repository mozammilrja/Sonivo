package com.sonivo.feature.player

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
    onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp), containerColor = Sonivo.colors.elevated.let { if (Sonivo.colors.isDark) it else Sonivo.colors.background },
    contentColor = Sonivo.colors.textPrimary, dragHandle = { Box(Modifier.padding(vertical = Space.s12).size(40.dp, 4.dp).background(Sonivo.colors.textMuted, CircleShape)) },
) { Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.md).padding(bottom = Space.lg), content = content) }

@Composable
private fun SheetTitle(title: String, onDone: () -> Unit) = Row(Modifier.padding(bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) { SText(title, Modifier.weight(1f).semantics { heading() }, Type.titleLg); TextAction("Done", onDone, color = Sonivo.colors.primary) }

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth().heightIn(min = Space.touch).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
        SText(label, Modifier.weight(1f), weight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) c.primary else c.textPrimary)
        if (selected) SIcon(R.drawable.ic_check, null, size = 20.dp, tint = c.primary)
    }
}

@Composable
fun SpeedSheet(onClose: () -> Unit, vm: PlayerViewModel = hiltViewModel()) = Sheet(onClose) {
    val s by vm.userSettings.collectAsStateWithLifecycle()
    SheetTitle("Playback speed", onClose)
    PlaybackRules.SPEEDS.forEach { v -> Choice(if (v == 1f) "1.0x (Normal)" else PlaybackRules.speedLabel(v), s.discourseSpeed == v) { vm.player.setSpeed(v) } }
    Box(Modifier.padding(vertical = Space.sm).fillMaxWidth().height(1.dp).background(Sonivo.colors.selected))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { SText("Skip silence", weight = FontWeight.Medium); SText("Trim long pauses in spoken audio", style = Type.label, color = Sonivo.colors.textSecondary) }
        SSwitch(s.skipSilence, vm::skipSilence, label = "Skip silence")
    }
}

@Composable
fun TimerSheet(onClose: () -> Unit, vm: PlayerViewModel = hiltViewModel()) = Sheet(onClose) {
    val timer by vm.timer.collectAsStateWithLifecycle()
    SheetTitle("Sleep timer", onClose)
    (timer as? SleepTimerState.Until)?.let { t ->
        val left by produceState(t.endsAt - System.currentTimeMillis(), t) { while (true) { value = t.endsAt - System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
        SText("Stops in ${Durations.clock(left)}", Modifier.padding(start = Space.sm), Type.label, Sonivo.colors.textSecondary)
    }
    PlaybackRules.TIMER_MINUTES.forEach { m -> Choice(if (m == 60) "1 hour" else "$m minutes", (timer as? SleepTimerState.Until)?.minutes == m) { vm.player.setSleepTimer(m) } }
    val now by vm.state.collectAsStateWithLifecycle()
    if (!now.isLive) Choice("End of track", timer == SleepTimerState.EndOfTrack) { vm.player.sleepAtEndOfTrack() }
    if (timer != SleepTimerState.Off) Pill("Turn off timer", { vm.player.cancelSleepTimer(); onClose() }, Modifier.padding(top = Space.sm).fillMaxWidth(), PillStyle.OUTLINE)
}

@Composable
fun OutputSheet(onClose: () -> Unit, vm: PlayerViewModel = hiltViewModel()) = Sheet(onClose) {
    val outputs by vm.outputs.collectAsStateWithLifecycle()
    val c = Sonivo.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        SIcon(R.drawable.ic_speaker_group, null, tint = c.primary)
        Column(Modifier.weight(1f).padding(start = Space.sm)) { SText("Listening on", style = Type.titleLg); SText(outputs.firstOrNull { it.active }?.name ?: "This phone", style = Type.label, color = c.primary) }
        IconBtn(R.drawable.ic_close, "Close", onClose)
    }
    SText("Select a device", Modifier.padding(top = Space.md, bottom = Space.xs), Type.label, c.textSecondary)
    outputs.forEach { o ->
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(o.active, role = Role.RadioButton) { vm.player.selectOutput(o.id) }, Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
            SIcon(if (o.kind == OutputKind.PHONE) R.drawable.ic_smartphone else R.drawable.ic_headphones, null, tint = if (o.active) c.primary else c.textSecondary)
            Column(Modifier.weight(1f)) { SText(o.name, weight = FontWeight.Medium, color = if (o.active) c.primary else c.textPrimary); SText(when (o.kind) { OutputKind.PHONE -> "Speaker"; OutputKind.BLUETOOTH -> "Bluetooth · Connected"; OutputKind.WIRED -> "Wired"; OutputKind.USB -> "USB"; OutputKind.OTHER -> "External" }, style = Type.label, color = c.textSecondary) }
            if (o.active) SIcon(R.drawable.ic_graphic_eq, "Active", size = 20.dp, tint = c.primary)
        }
    }
    SText("Pair Bluetooth headphones or speakers in Android's settings and they appear here.", Modifier.padding(top = Space.sm), Type.label, c.textMuted)
}

@HiltViewModel
class TrackOptionsViewModel @Inject constructor(private val library: LibraryRepository, private val downloads: DownloadRepository, private val player: PlayerController) : ViewModel() {
    fun liked(id: String) = library.isLiked(id)
    fun download(id: String) = downloads.status(id)
    val current = player.state.map { it.current?.id }
    fun like(id: String, on: Boolean) { viewModelScope.launch { library.setLiked(id, on) } }
    fun toggleDownload(id: String, exists: Boolean) { viewModelScope.launch { if (exists) downloads.remove(id) else downloads.enqueue(listOf(id)) } }
    fun queue(t: AudioTrack) = player.addToQueue(listOf(t))
}

@Composable
fun TrackOptionsSheet(track: AudioTrack, onClose: () -> Unit, vm: TrackOptionsViewModel = hiltViewModel()) = Sheet(onClose) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val share = rememberShare()
    val liked by remember(track.id) { vm.liked(track.id) }.collectAsStateWithLifecycle(false)
    val download by remember(track.id) { vm.download(track.id) }.collectAsStateWithLifecycle(null)
    val current by vm.current.collectAsStateWithLifecycle(null)
    Row(Modifier.padding(bottom = Space.sm), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
        Artwork(track.artworkUrl, Modifier.size(48.dp))
        Column(Modifier.weight(1f)) { SText(track.numbered(), weight = FontWeight.Bold, maxLines = 2); SText("${track.artistName} · ${track.seriesTitle}", style = Type.label, color = c.textSecondary, maxLines = 1)
            SText(listOf(track.sourceName(), track.rights.licence).filter { it.isNotBlank() }.joinToString(" · "), style = Type.label, color = c.textSecondary, maxLines = 1) }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.selected))
    @Composable fun option(icon: Int, label: String, tint: androidx.compose.ui.graphics.Color = c.textSecondary, close: Boolean = true, act: () -> Unit) =
        Row(Modifier.fillMaxWidth().heightIn(min = Space.touch).clickable(role = Role.Button) { act(); if (close) onClose() }, Arrangement.spacedBy(Space.md), Alignment.CenterVertically) { SIcon(icon, null, tint = tint); SText(label) }
    option(if (liked) R.drawable.ic_favorite_fill else R.drawable.ic_favorite, if (liked) "Remove from Liked Audio" else "Save to Liked Audio", c.primary, close = false) { vm.like(track.id, !liked) }
    option(R.drawable.ic_playlist_add, "Add to playlist") { nav.go(Route.AddToPlaylist(track.id)) }
    if (track.available) option(R.drawable.ic_queue_music, "Add to queue") { vm.queue(track); nav.message("Added to queue") }
    if (track.available && (track.downloadable || download != null)) option(R.drawable.ic_arrow_circle_down, when (download?.status) { null -> "Download"; DownloadStatus.COMPLETED -> "Remove download"; else -> "Cancel download" }, if (download?.status == DownloadStatus.COMPLETED) c.primary else c.textSecondary) {
        val exists = download != null
        vm.toggleDownload(track.id, exists)
        if (exists) nav.message("Download removed") else nav.message("Downloading", "View") { nav.go(Route.ActiveDownloads) }
    }
    option(R.drawable.ic_album, when (track.kind) { TrackKind.DISCOURSE -> "Go to series"; TrackKind.RADIO -> "Go to station"; else -> "Go to album" }) { nav.go(Route.Series(track.seriesId)) }
    option(R.drawable.ic_person, "More from ${track.artistName}") { nav.go(Route.Artist(track.artistId)) }
    option(R.drawable.ic_auto_awesome, "More like this") { nav.go(Route.Related(track.id)) }
    option(R.drawable.ic_share, "Share") { share("${track.numbered()} · ${track.seriesTitle} · ${track.artistName}") }
}
