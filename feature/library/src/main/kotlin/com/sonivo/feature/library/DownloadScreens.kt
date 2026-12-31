package com.sonivo.feature.library

import androidx.compose.ui.res.stringResource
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
    private fun go(block: suspend DownloadRepository.() -> Unit) { lasting.launch { downloads.block() } }
    fun play(list: List<AudioTrack>, t: AudioTrack, context: String) = player.play(list, list.indexOf(t), context)
    fun pause(id: String) = go { pause(id) }
    fun resume(id: String) = go { resume(id) }
    fun remove(id: String) = go { remove(id) }
    fun pauseAll() = go { pauseAll() }
    fun resumeAll() = go { resumeAll() }
    fun retryAll() = go { retryFailed() }
}

private enum class DownloadFilter(val label: Int) { ALL(R.string.all), DISCOURSES(R.string.spoken), MUSIC(R.string.music) }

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
        TopBar(stringResource(R.string.downloads), nav::back) { IconBtn(R.drawable.ic_downloading, if (active > 0) count(R.plurals.active_downloads, active) else stringResource(R.string.active_downloads), { nav.go(Route.ActiveDownloads) }, tint = if (active > 0) c.primary else c.textSecondary) }
        if (items == null) { ListSkeleton(); return@Column }
        if (done.isEmpty()) { MessageState(stringResource(R.string.no_downloads_yet), if (active > 0) count(R.plurals.on_their_way, active) else stringResource(R.string.sonivo_streams_audio_downloads_are_only_offered), action = if (active > 0) stringResource(R.string.show_progress) else null, onAction = { nav.go(Route.ActiveDownloads) }); return@Column }
        Row(Modifier.padding(start = Space.page, end = Space.s12), verticalAlignment = Alignment.CenterVertically) { SText(stringResource(R.string.offline, count(R.plurals.tracks, done.size), Sizes.format(done.sumOf { it.bytesTotal })), Modifier.weight(1f), Type.label, c.textSecondary); TextAction(stringResource(R.string.manage), { nav.go(Route.Storage) }, color = c.primary) }
        ChipRow { DownloadFilter.entries.forEach { f -> Chip(stringResource(f.label), f == filter, { filter = f }) } }
        val shown = done.filter { filter == DownloadFilter.ALL || (it.track.kind == TrackKind.DISCOURSE) == (filter == DownloadFilter.DISCOURSES) }
        val tracks = shown.map { it.track }
        val context = stringResource(R.string.downloads)
        LazyColumn(contentPadding = PaddingValues(top = Space.sm, bottom = Space.xl)) { items(shown, { it.track.id }) { d -> TrackRow(d.track, { vm.play(tracks, d.track, context) }, active = d.track.id == current, downloaded = true, title = d.track.numbered(), subtitle = "${d.track.artistName} · ${Sizes.format(d.bytesTotal)}") } }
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
        TopBar(stringResource(R.string.active_downloads), nav::back) {
            when { failed.isNotEmpty() && open.isEmpty() -> TopAction(stringResource(R.string.try_all_again), onRetryAll); open.any { it.status != DownloadStatus.PAUSED } -> TopAction(stringResource(R.string.pause_all), onPauseAll, c.textSecondary); open.isNotEmpty() -> TopAction(stringResource(R.string.resume_all), onResumeAll) }
        }
        if (all.isEmpty()) { MessageState(stringResource(R.string.no_active_downloads), stringResource(R.string.downloads_you_start_appear_here_with_their)); return@Column }
        LazyColumn(contentPadding = PaddingValues(bottom = Space.xl)) {
            if (failed.isNotEmpty()) {
                item(key = "failed") { Notice(count(R.plurals.failed_downloads, failed.size), failed.map { it.error }.distinct().map { stringResource(reason(it)) }.joinToString(" "), modifier = Modifier.padding(vertical = Space.sm)) }
                items(failed, { it.track.id }) { d ->
                    val full = d.error == DownloadError.STORAGE_FULL
                    val note = stringResource(R.string.failed) + (if (d.bytesDone > 0 && d.bytesTotal > 0) stringResource(R.string.at, (d.progress * 100).toInt()) else "") + " · " + if (full) stringResource(R.string.storage_full_free, Sizes.format(free)) else stringResource(short(d.error))
                    // The button stands under the words, so the title and the reason keep the whole width.
                    Column {
                        TrackRow(d.track, { onResume(d.track.id) }, title = d.track.numbered(), subtitle = note) { IconBtn(R.drawable.ic_close, stringResource(R.string.remove), { onRemove(d.track.id) }, size = Sizing.icon, tint = c.textSecondary) }
                        Pill(if (full) stringResource(R.string.free_up_space) else stringResource(R.string.try_again), { if (full) nav.go(Route.Storage) else onResume(d.track.id) }, Modifier.padding(start = Space.page + Sizing.track + Space.gap, end = Space.page, bottom = Space.sm), PillStyle.OUTLINE, padding = Space.md)
                    }
                }
            }
            if (open.isNotEmpty()) item(key = "open") { SectionTitle(stringResource(R.string.downloads_in_progress), Modifier.padding(bottom = Space.xs)) }
            items(open, { it.track.id }) { d ->
                val size = if (d.bytesTotal > 0) Sizes.format(d.bytesTotal) else null
                val note = when (d.status) {
                    DownloadStatus.RUNNING -> if (size != null) "${(d.progress * 100).toInt()}% · ${Sizes.format(d.bytesDone)} / $size" else stringResource(R.string.starting)
                    DownloadStatus.PAUSED -> listOfNotNull(stringResource(R.string.paused), if (d.bytesDone > 0) "${(d.progress * 100).toInt()}%" else null).joinToString(" · ")
                    else -> if (!online) stringResource(R.string.waiting_for_a_connection) else listOfNotNull(stringResource(R.string.queued), size).joinToString(" · ")
                }
                Column {
                    TrackRow(d.track, { if (d.status == DownloadStatus.PAUSED) onResume(d.track.id) else onPause(d.track.id) }, title = d.track.numbered(), subtitle = note) {
                        if (d.status == DownloadStatus.PAUSED) IconBtn(R.drawable.ic_play_arrow, stringResource(R.string.resume_download), { onResume(d.track.id) }, size = Sizing.icon, tint = c.textSecondary) else IconBtn(R.drawable.ic_pause, stringResource(R.string.pause_download), { onPause(d.track.id) }, size = Sizing.icon, tint = c.textSecondary)
                        IconBtn(R.drawable.ic_close, stringResource(R.string.cancel_download), { onRemove(d.track.id) }, size = Sizing.icon, tint = c.textSecondary)
                    }
                    ProgressLine(d.progress, Modifier.padding(horizontal = Space.page).padding(bottom = Space.sm))
                }
            }
            if (done.isNotEmpty()) item(key = "done") { SectionTitle(stringResource(R.string.completed), Modifier.padding(top = Space.xl, bottom = Space.xs)) }
            items(done, { it.track.id }) { d -> TrackRow(d.track, { nav.go(Route.Downloads) }, title = d.track.numbered(), subtitle = "${d.track.artistName} · ${Sizes.format(d.bytesTotal)}") { Box(Modifier.size(Space.touch), Alignment.Center) { SIcon(R.drawable.ic_check_circle, stringResource(R.string.completed), size = Sizing.icon, tint = c.primary) } } }
        }
    }
}

private fun short(e: DownloadError?) = when (e) { DownloadError.STORAGE_FULL -> R.string.storage_full; DownloadError.NOT_PERMITTED -> R.string.not_permitted; DownloadError.UNAVAILABLE -> R.string.not_available; else -> R.string.connection_lost }
private fun reason(e: DownloadError?) = when (e) {
    DownloadError.STORAGE_FULL -> R.string.not_enough_storage_space_to_save_audio
    DownloadError.NOT_PERMITTED -> R.string.the_audio_source_only_permits_streaming_for
    DownloadError.UNAVAILABLE -> R.string.some_tracks_are_no_longer_available_at
    else -> R.string.the_connection_dropped_while_saving_audio_files
}
