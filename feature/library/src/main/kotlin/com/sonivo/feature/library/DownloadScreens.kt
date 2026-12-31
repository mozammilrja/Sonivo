package com.sonivo.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@HiltViewModel
class DownloadsViewModel @Inject constructor(private val downloads: DownloadRepository, private val player: PlayerController, connectivity: Connectivity) : ViewModel() {
    val items = downloads.downloads().map<List<DownloadItem>, List<DownloadItem>?> { it }.stateIn(this, null)
    val current = player.state.map { it.current?.id }.distinctUntilChanged().stateIn(this, null)
    val online = connectivity.online
    val free = MutableStateFlow(0L)
    init { viewModelScope.launch { free.value = downloads.freeBytes() } }
    private fun go(block: suspend DownloadRepository.() -> Unit) { viewModelScope.launch { downloads.block() } }
    fun play(list: List<AudioTrack>, t: AudioTrack) = player.play(list, list.indexOf(t), "Downloaded Audio")
    fun pause(id: String) = go { pause(id) }
    fun resume(id: String) = go { resume(id) }
    fun remove(id: String) = go { remove(id) }
    fun pauseAll() = go { pauseAll() }
    fun resumeAll() = go { resumeAll() }
    fun retryAll() = go { retryFailed() }
}

private enum class DownloadFilter(val label: String) { ALL("All"), DISCOURSES("Spoken"), MUSIC("Music") }

@Composable
fun DownloadsScreen(vm: DownloadsViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var filter by rememberSaveable { mutableStateOf(DownloadFilter.ALL) }
    val all = items.orEmpty()
    val done = all.filter { it.status == DownloadStatus.COMPLETED }
    val active = all.size - done.size
    Column(Modifier.fillMaxSize()) {
        TopBar("Downloaded Audio", nav::back) { IconBtn(R.drawable.ic_downloading, if (active > 0) "$active active downloads" else "Active downloads", { nav.go(Route.ActiveDownloads) }, tint = if (active > 0) c.primary else c.textSecondary) }
        if (items == null) { ListSkeleton(); return@Column }
        if (done.isEmpty()) { MessageState("No downloads yet", if (active > 0) "$active downloads are on their way." else "Sonivo streams audio. Downloads are only offered where a source permits keeping recordings.", icon = R.drawable.ic_arrow_circle_down, action = if (active > 0) "Show progress" else null, onAction = { nav.go(Route.ActiveDownloads) }); return@Column }
        Row(Modifier.padding(start = Space.md, end = Space.sm), verticalAlignment = Alignment.CenterVertically) { SText("${count(done.size, "track")} · ${Sizes.format(done.sumOf { it.bytesTotal })} offline", Modifier.weight(1f), Type.label, c.textSecondary); TextAction("Manage", { nav.go(Route.Storage) }, color = c.primary) }
        Row(Modifier.padding(horizontal = Space.md), Arrangement.spacedBy(Space.sm)) { DownloadFilter.entries.forEach { f -> Chip(f.label, f == filter, { filter = f }) } }
        val shown = done.filter { filter == DownloadFilter.ALL || (it.track.kind == TrackKind.DISCOURSE) == (filter == DownloadFilter.DISCOURSES) }
        val tracks = shown.map { it.track }
        LazyColumn(contentPadding = PaddingValues(vertical = Space.sm)) { items(shown, { it.track.id }) { d -> TrackRow(d.track, { vm.play(tracks, d.track) }, active = d.track.id == current, downloaded = true, title = d.track.numbered(), subtitle = "${d.track.artistName} · ${Sizes.format(d.bytesTotal)}") } }
    }
}

@Composable
fun ActiveDownloadsScreen(vm: DownloadsViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val free by vm.free.collectAsStateWithLifecycle()
    ActiveDownloadsContent(items.orEmpty(), online, free, vm::pause, vm::resume, vm::remove, vm::pauseAll, vm::resumeAll, vm::retryAll)
}

@Composable
fun ActiveDownloadsContent(all: List<DownloadItem>, online: Boolean, free: Long, onPause: (String) -> Unit, onResume: (String) -> Unit, onRemove: (String) -> Unit, onPauseAll: () -> Unit, onResumeAll: () -> Unit, onRetryAll: () -> Unit) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val failed = all.filter { it.status == DownloadStatus.FAILED }
    val open = all.filter { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.PAUSED }
    val done = all.filter { it.status == DownloadStatus.COMPLETED }.sortedByDescending { it.updatedAt }
    Column(Modifier.fillMaxSize()) {
        TopBar("Active downloads", nav::back) {
            when { failed.isNotEmpty() && open.isEmpty() -> TextAction("Retry All", onRetryAll, color = c.primary); open.any { it.status != DownloadStatus.PAUSED } -> TextAction("Pause all", onPauseAll); open.isNotEmpty() -> TextAction("Resume all", onResumeAll, color = c.primary) }
        }
        if (all.isEmpty()) { MessageState("No active downloads", "Downloads you start appear here with their progress.", icon = R.drawable.ic_downloading); return@Column }
        LazyColumn(contentPadding = PaddingValues(bottom = Space.lg)) {
            if (failed.isNotEmpty()) {
                item(key = "failed") { Notice("${failed.size} ${if (failed.size == 1) "download" else "downloads"} failed", failed.map { it.error }.distinct().joinToString(" ") { reason(it) }, R.drawable.ic_error, Modifier.padding(vertical = Space.sm), accent = true) }
                items(failed, { it.track.id }) { d ->
                    val full = d.error == DownloadError.STORAGE_FULL
                    val note = "Failed" + (if (d.bytesDone > 0 && d.bytesTotal > 0) " at ${(d.progress * 100).toInt()}%" else "") + " · " + if (full) "Storage full (${Sizes.format(free)} free)" else short(d.error)
                    TrackRow(d.track, { onResume(d.track.id) }, title = d.track.numbered(), subtitle = note) { Pill(if (full) "Free Space" else "Retry", { if (full) nav.go(Route.Storage) else onResume(d.track.id) }, style = PillStyle.ELEVATED, height = 36.dp, padding = Space.md); IconBtn(R.drawable.ic_close, "Remove", { onRemove(d.track.id) }, size = 20.dp, tint = c.textSecondary) }
                }
            }
            if (open.isNotEmpty()) item(key = "open") { SectionTitle("In progress", Modifier.padding(vertical = Space.xs), Type.titleMd.copy(fontWeight = FontWeight.Bold)) }
            items(open, { it.track.id }) { d ->
                val size = if (d.bytesTotal > 0) Sizes.format(d.bytesTotal) else null
                val note = when (d.status) {
                    DownloadStatus.RUNNING -> if (size != null) "${(d.progress * 100).toInt()}% · ${Sizes.format(d.bytesDone)} / $size" else "Starting…"
                    DownloadStatus.PAUSED -> listOfNotNull("Paused", if (d.bytesDone > 0) "${(d.progress * 100).toInt()}%" else null).joinToString(" · ")
                    else -> if (!online) "Waiting for a connection" else listOfNotNull("Queued", size).joinToString(" · ")
                }
                Column {
                    TrackRow(d.track, { if (d.status == DownloadStatus.PAUSED) onResume(d.track.id) else onPause(d.track.id) }, title = d.track.numbered(), subtitle = note) {
                        if (d.status == DownloadStatus.PAUSED) IconBtn(R.drawable.ic_play_arrow, "Resume download", { onResume(d.track.id) }, size = 22.dp, tint = c.textSecondary) else IconBtn(R.drawable.ic_pause, "Pause download", { onPause(d.track.id) }, size = 22.dp, tint = c.textSecondary)
                        IconBtn(R.drawable.ic_close, "Cancel download", { onRemove(d.track.id) }, size = 20.dp, tint = c.textSecondary)
                    }
                    ProgressLine(d.progress, Modifier.padding(horizontal = Space.md).padding(bottom = Space.sm))
                }
            }
            if (done.isNotEmpty()) item(key = "done") { SectionTitle("Completed", Modifier.padding(top = Space.md, bottom = Space.xs), Type.titleMd.copy(fontWeight = FontWeight.Bold)) }
            items(done, { it.track.id }) { d -> TrackRow(d.track, { nav.go(Route.Downloads) }, title = d.track.numbered(), subtitle = "${d.track.artistName} · ${Sizes.format(d.bytesTotal)}") { Box(Modifier.size(Space.touch), Alignment.Center) { SIcon(R.drawable.ic_check_circle, "Completed", size = 20.dp, tint = c.primary) } } }
        }
    }
}

private fun short(e: DownloadError?) = when (e) { DownloadError.STORAGE_FULL -> "Storage full"; DownloadError.NOT_PERMITTED -> "Not permitted"; DownloadError.UNAVAILABLE -> "Unavailable"; else -> "Connection lost" }
private fun reason(e: DownloadError?) = when (e) {
    DownloadError.STORAGE_FULL -> "Not enough storage space to save audio files."
    DownloadError.NOT_PERMITTED -> "The audio source only permits streaming for some tracks."
    DownloadError.UNAVAILABLE -> "Some tracks are no longer available at the source."
    else -> "The connection dropped while saving audio files."
}
