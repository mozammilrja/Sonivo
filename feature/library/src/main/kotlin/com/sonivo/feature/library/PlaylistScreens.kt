package com.sonivo.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class PlaylistUi(val playlist: Playlist? = null, val tracks: List<AudioTrack> = emptyList(), val downloaded: Set<String> = emptySet(), val player: PlayerState = PlayerState(), val loaded: Boolean = false)

@HiltViewModel(assistedFactory = PlaylistViewModel.Factory::class)
class PlaylistViewModel @AssistedInject constructor(@Assisted private val id: Long, private val playlists: PlaylistRepository, private val downloads: DownloadRepository, private val player: PlayerController) : ViewModel() {
    val ui = combine(playlists.playlist(id), playlists.tracks(id), downloads.downloads(), player.state) { p, t, d, s -> PlaylistUi(p, t, d.filter { it.status == DownloadStatus.COMPLETED }.map { it.track.id }.toSet(), s, true) }.stateIn(this, PlaylistUi())
    fun play(i: Int, shuffle: Boolean = false) = player.play(ui.value.tracks, i, ui.value.playlist?.name.orEmpty(), shuffle)
    fun toggle() = if (ui.value.player.current != null && ui.value.player.contextTitle == ui.value.playlist?.name) player.togglePlay() else play(0)
    fun download() { viewModelScope.launch { downloads.enqueue(ui.value.tracks.filter { it.available && it.downloadable }.map { it.id }) } }
    fun delete(then: () -> Unit) { viewModelScope.launch { playlists.delete(id); then() } }
    fun save(name: String, order: List<String>, then: () -> Unit) { viewModelScope.launch { playlists.rename(id, name); playlists.setTracks(id, order); then() } }
    @AssistedFactory interface Factory { fun create(id: Long): PlaylistViewModel }
}

@Composable
private fun playlistVm(id: Long) = hiltViewModel<PlaylistViewModel, PlaylistViewModel.Factory>(key = "playlist-$id") { it.create(id) }

@Composable
fun PlaylistScreen(id: Long, justCreated: Boolean, vm: PlaylistViewModel = playlistVm(id)) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var announced by rememberSaveable { mutableStateOf(false) }
    val p = u.playlist ?: return
    LaunchedEffect(Unit) { if (justCreated && !announced) { announced = true; nav.message("Playlist \"${p.name}\" created", "Add Tracks") { nav.go(Route.SearchQuery()) } } }
    val more: @Composable () -> Unit = {
        Box {
            IconBtn(R.drawable.ic_more_vert, "Playlist options", { menu = true }, tint = c.textSecondary)
            androidx.compose.material3.DropdownMenu(menu, { menu = false }, containerColor = c.elevated) {
                androidx.compose.material3.DropdownMenuItem({ SText("Edit playlist") }, { menu = false; nav.go(Route.EditPlaylist(id)) })
                androidx.compose.material3.DropdownMenuItem({ SText("Delete playlist") }, { menu = false; confirm = true })
            }
        }
    }
    if (u.tracks.isEmpty()) Column(Modifier.fillMaxSize().vertical(Tone.CREATED.header(c)).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(Space.sm)) { IconBtn(R.drawable.ic_arrow_back, "Back", nav::back); Spacer(Modifier.weight(1f)); more() }
        Box(Modifier.padding(top = Space.md).size(176.dp).background(c.elevated, RoundedCornerShape(8.dp)), Alignment.Center) { SIcon(R.drawable.ic_queue_music, null, size = 64.dp, tint = c.textSecondary) }
        SText(p.name, Modifier.padding(top = Space.md, start = Space.md, end = Space.md).semantics { heading() }, Type.headlineMd, align = TextAlign.Center)
        SText("Playlist · 0 tracks", Modifier.padding(top = Space.xs), Type.label, c.textSecondary)
        Row(Modifier.padding(top = Space.md), Arrangement.spacedBy(Space.s12)) { Pill("Add Audio", { nav.go(Route.SearchQuery()) }); Pill("Edit", { nav.go(Route.EditPlaylist(id)) }, style = PillStyle.ELEVATED, padding = 20.dp) }
    } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.lg)) {
        item {
            val here = u.player.contextTitle == p.name
            Column(Modifier.fillMaxWidth().vertical(Tone.LAKE.header(c)).statusBarsPadding().padding(bottom = Space.sm)) {
                IconBtn(R.drawable.ic_arrow_back, "Back", nav::back, Modifier.padding(start = Space.sm, top = Space.sm))
                Box(Modifier.fillMaxWidth().padding(vertical = Space.md), Alignment.Center) { Artwork(p.artworkUrl, Modifier.size(224.dp).shadow(20.dp)) }
                SText(p.name, Modifier.padding(horizontal = Space.md).semantics { heading() }, Type.headlineLg)
                SText("Playlist · Created by You · ${count(p.trackCount, "track")}" + if (p.durationMs > 0) " · ${Durations.long(p.durationMs)}" else "", Modifier.padding(horizontal = Space.md).padding(top = Space.xs), Type.label, c.textSecondary)
                Row(Modifier.padding(start = Space.xs, end = Space.md, top = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    val all = u.tracks.all { it.id in u.downloaded }
                    if (u.tracks.any { it.downloadable }) IconBtn(R.drawable.ic_arrow_circle_down, "Download all", { vm.download(); nav.message("Downloading ${count(u.tracks.size, "track")}", "View") { nav.go(Route.ActiveDownloads) } }, tint = if (all) c.primary else c.textSecondary, enabled = !all)
                    IconBtn(R.drawable.ic_edit, "Edit playlist", { nav.go(Route.EditPlaylist(id)) }, tint = c.textSecondary)
                    more()
                    Spacer(Modifier.weight(1f))
                    IconBtn(R.drawable.ic_shuffle, "Shuffle", { vm.play(0, true) }, tint = if (here && u.player.shuffle) c.primary else c.textSecondary)
                    Spacer(Modifier.width(Space.sm))
                    PlayFab(here && u.player.isPlaying, vm::toggle)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clickable { nav.go(Route.SearchQuery()) }.padding(horizontal = Space.md, vertical = Space.sm), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) { Box(Modifier.size(48.dp).background(c.elevated, RoundedCornerShape(4.dp)), Alignment.Center) { SIcon(R.drawable.ic_add, null) }; SText("Add to this playlist", weight = FontWeight.Medium) }
        }
        items(u.tracks, { it.id }) { t -> TrackRow(t, { vm.play(u.tracks.indexOf(t)) }, active = u.player.current?.id == t.id, downloaded = t.id in u.downloaded) }
    }
    if (confirm) Confirm("Delete \"${p.name}\"?", "The tracks themselves stay in your library and downloads.", "Delete", { confirm = false }) { vm.delete { nav.back(); nav.message("Playlist deleted") } }
}

@HiltViewModel
class PlaylistEditorViewModel @Inject constructor(private val playlists: PlaylistRepository) : ViewModel() {
    val all = playlists.playlists().stateIn(this, emptyList())
    fun containing(trackId: String) = playlists.playlistsContaining(trackId)
    fun create(name: String, trackId: String, then: (Long) -> Unit) { viewModelScope.launch { val id = playlists.create(name); if (trackId.isNotEmpty()) playlists.addTrack(id, trackId); then(id) } }
    fun apply(trackId: String, before: Set<Long>, after: Set<Long>, then: () -> Unit) { viewModelScope.launch { (after - before).forEach { playlists.addTrack(it, trackId) }; (before - after).forEach { playlists.removeTrack(it, trackId) }; then() } }
}

@Composable
fun CreatePlaylistScreen(trackId: String, onCreated: (Long) -> Unit, vm: PlaylistEditorViewModel = hiltViewModel()) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().vertical(listOf(c.elevated, c.background)).systemBarsPadding().imePadding().padding(horizontal = Space.lg), Arrangement.Center, Alignment.CenterHorizontally) {
        SText("Give your playlist a name", Modifier.semantics { heading() }, Type.headlineMd, align = TextAlign.Center)
        Field(name, { name = it.take(80) }, "Playlist name", Modifier.padding(top = Space.xl).fillMaxWidth(), Type.headlineLg.copy(textAlign = TextAlign.Center))
        Box(Modifier.padding(top = Space.s12).fillMaxWidth().height(1.dp).background(c.textSecondary))
        Row(Modifier.padding(top = 40.dp), Arrangement.spacedBy(Space.md)) { Pill("Cancel", nav::back, style = PillStyle.OUTLINE, padding = Space.lg); Pill("Create", { busy = true; vm.create(name, trackId, onCreated) }, enabled = name.isNotBlank() && !busy, padding = Space.lg) }
    }
}

@Composable
fun AddToPlaylistScreen(trackId: String, vm: PlaylistEditorViewModel = hiltViewModel()) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val all by vm.all.collectAsStateWithLifecycle()
    val before by remember(trackId) { vm.containing(trackId).map<Set<Long>, Set<Long>?> { it } }.collectAsStateWithLifecycle(null)
    // Only the changes are kept: playlists can appear in between, for example with "New playlist".
    var added by rememberSaveable { mutableStateOf(LongArray(0)) }
    var removed by rememberSaveable { mutableStateOf(LongArray(0)) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = before.orEmpty() + added.toSet() - removed.toSet()
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().imePadding()) {
        Row(Modifier.padding(Space.sm), verticalAlignment = Alignment.CenterVertically) { IconBtn(R.drawable.ic_arrow_back, "Back", nav::back); SText("Add to playlist", Modifier.weight(1f).semantics { heading() }, Type.titleMd, weight = FontWeight.Bold, align = TextAlign.Center); Spacer(Modifier.size(Space.touch)) }
        Pill("New playlist", { nav.go(Route.CreatePlaylist(trackId)) }, Modifier.align(Alignment.CenterHorizontally), PillStyle.WHITE, padding = Space.lg)
        if (all.isNotEmpty()) Row(Modifier.padding(Space.md).fillMaxWidth().height(Space.touch).clip(RoundedCornerShape(6.dp)).background(c.elevated).padding(horizontal = Space.s12), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) { SIcon(R.drawable.ic_search, null, size = 20.dp, tint = c.textSecondary); Field(query, { query = it }, "Find playlist", Modifier.weight(1f)) }
        LazyColumn(Modifier.weight(1f)) {
            if (all.isEmpty()) item { SText("You have no playlists yet.", Modifier.fillMaxWidth().padding(Space.lg), color = c.textSecondary, align = TextAlign.Center) }
            items(all.filter { SearchText.fold(query) in SearchText.key(it.name) }, { it.id }) { p ->
                val on = p.id in selected
                LibraryRow(p.name, "${count(p.trackCount, "track")}", { if (on) { added = (added.toSet() - p.id).toLongArray(); removed += p.id } else { removed = (removed.toSet() - p.id).toLongArray(); added += p.id } }, Modifier.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }, p.artworkUrl, size = 56.dp) { SIcon(if (on) R.drawable.ic_check_circle else R.drawable.ic_radio_button_unchecked, if (on) "Added" else "Not added", tint = if (on) c.primary else c.textSecondary) }
            }
        }
        if (all.isNotEmpty()) Pill("Done", { vm.apply(trackId, before ?: emptySet(), selected) { nav.back(); nav.message("Playlists updated") } }, Modifier.align(Alignment.CenterHorizontally).padding(Space.md), enabled = before != null, padding = Space.xl)
    }
}

@Composable
fun EditPlaylistScreen(id: Long, vm: PlaylistViewModel = playlistVm(id)) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val p = u.playlist ?: return
    var name by rememberSaveable(p.id) { mutableStateOf(p.name) }
    // Only ids are kept: they survive turning the phone.
    var ids by rememberSaveable(p.id) { mutableStateOf(ArrayList(u.tracks.map { it.id })) }
    val byId = remember(u.tracks) { u.tracks.associateBy { it.id } }
    val order = ids.mapNotNull(byId::get)
    val list = rememberLazyListState()
    fun move(from: Int, to: Int) { ids = ArrayList(ids).apply { add(to, removeAt(from)) } }
    val drag = rememberReorder(list, ::move)
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(72.dp), Alignment.CenterStart) { TextAction("Cancel", nav::back) }
            SText("Edit playlist", Modifier.weight(1f).semantics { heading() }, Type.titleMd, weight = FontWeight.Bold, align = TextAlign.Center)
            Box(Modifier.width(72.dp), Alignment.CenterEnd) { TextAction("Save", { vm.save(name, order.map { it.id }) { nav.back() } }, color = c.primary) }
        }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = Space.lg)) {
            item {
                Column(Modifier.fillMaxWidth().padding(Space.md), horizontalAlignment = Alignment.CenterHorizontally) {
                    Artwork(order.firstOrNull()?.artworkUrl, Modifier.size(144.dp))
                    Field(name, { name = it.take(80) }, "Playlist name", Modifier.padding(top = Space.lg).fillMaxWidth(), Type.titleLg.copy(textAlign = TextAlign.Center))
                    Box(Modifier.padding(top = Space.sm).fillMaxWidth().height(1.dp).background(c.divider))
                }
            }
            itemsIndexed(order, { _, t -> "q-" + t.id }) { i, t ->
                Row(drag.itemModifier("q-" + t.id).fillMaxWidth().background(c.background).padding(horizontal = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(R.drawable.ic_remove_circle_outline, "Remove ${t.title}", { ids = ArrayList(ids - t.id) }, size = 20.dp, tint = c.textSecondary)
                    Column(Modifier.weight(1f)) { SText(t.title, weight = FontWeight.Medium, maxLines = 1); SText(t.artistName, style = Type.label, color = c.textSecondary, maxLines = 1) }
                    DragHandle(drag, "q-" + t.id, i, order.size) { to -> move(i, to) }
                }
            }
        }
    }
}
