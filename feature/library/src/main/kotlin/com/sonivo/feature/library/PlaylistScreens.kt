package com.sonivo.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.lg)) {
        item {
            val here = u.player.contextTitle == p.name
            val empty = u.tracks.isEmpty()
            DetailHead(Tone.LIKED, p.name, nav::back, { Stack(Modifier.size(if (empty) 120.dp else 200.dp)) { Artwork(p.artworkUrl, Modifier.matchParentSize(), name = p.name) } }, {
                SText("Playlist · Created by You · ${count(p.trackCount, "track")}" + if (p.durationMs > 0) " · ${Durations.long(p.durationMs)}" else "", Modifier.padding(top = Space.sm), Type.label, c.textSecondary)
            }) {
                val all = !empty && u.tracks.all { it.id in u.downloaded }
                IconBtn(R.drawable.ic_edit, "Edit playlist", { nav.go(Route.EditPlaylist(id)) }, tint = c.textSecondary)
                if (u.tracks.any { it.downloadable }) IconBtn(R.drawable.ic_arrow_circle_down, "Download all", { vm.download(); nav.message("Downloading ${count(u.tracks.size, "track")}", "View") { nav.go(Route.ActiveDownloads) } }, tint = if (all) c.primary else c.textSecondary, enabled = !all)
                more()
                Spacer(Modifier.weight(1f))
                if (!empty) { IconBtn(R.drawable.ic_shuffle, "Shuffle", { vm.play(0, true) }, Modifier.padding(end = Space.sm), tint = if (here && u.player.shuffle) c.primary else c.textSecondary); PlayFab(here && u.player.isPlaying, vm::toggle) }
            }
        }
        if (u.loaded && u.tracks.isEmpty()) item { SText("Nothing in it yet. Search for something, then choose \"Add to playlist\" behind the three dots.", Modifier.padding(horizontal = Space.page, vertical = Space.lg), color = c.textSecondary); Pill("Add Audio", { nav.go(Route.SearchQuery()) }, Modifier.padding(horizontal = Space.page)) }
        else item {
            Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { nav.go(Route.SearchQuery()) }.padding(horizontal = Space.page, vertical = Space.sm), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(48.dp).border(1.dp, c.selected, AlbumShape), Alignment.Center) { SIcon(R.drawable.ic_add, null, tint = c.textSecondary) }; SText("Add to this playlist", weight = FontWeight.Medium, color = c.textSecondary) }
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
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().imePadding().padding(horizontal = Space.page), Arrangement.Center) {
        SText("Name your playlist", Modifier.semantics { heading() }, Type.headline)
        Field(name, { name = it.take(80) }, "Playlist name", Modifier.padding(top = Space.xl).fillMaxWidth(), Type.section)
        Hairline(Modifier.padding(top = Space.s12))
        Row(Modifier.padding(top = Space.xl), Arrangement.spacedBy(Space.s12)) { Pill("Create", { busy = true; vm.create(name, trackId, onCreated) }, enabled = name.isNotBlank() && !busy); Pill("Cancel", nav::back, style = PillStyle.OUTLINE) }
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
        TopBar("Add to playlist", nav::back)
        Pill("New playlist", { nav.go(Route.CreatePlaylist(trackId)) }, Modifier.padding(horizontal = Space.page), PillStyle.OUTLINE)
        if (all.isNotEmpty()) Row(Modifier.padding(horizontal = Space.page, vertical = Space.md).fillMaxWidth().height(Space.touch).clip(RoundedCornerShape(4.dp)).background(c.elevated).padding(horizontal = Space.s12), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) { SIcon(R.drawable.ic_search, null, size = 20.dp, tint = c.textSecondary); Field(query, { query = it }, "Find playlist", Modifier.weight(1f)) }
        LazyColumn(Modifier.weight(1f)) {
            if (all.isEmpty()) item { SText("You have no playlists yet.", Modifier.padding(Space.page), color = c.textSecondary) }
            items(all.filter { SearchText.fold(query) in SearchText.key(it.name) }, { it.id }) { p ->
                val on = p.id in selected
                LibraryRow(p.name, "${count(p.trackCount, "track")}", { if (on) { added = (added.toSet() - p.id).toLongArray(); removed += p.id } else { removed = (removed.toSet() - p.id).toLongArray(); added += p.id } }, Modifier.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }, cover = { Stack(Modifier.size(56.dp)) { Artwork(p.artworkUrl, Modifier.matchParentSize(), name = p.name) } }) { SIcon(if (on) R.drawable.ic_check_circle else R.drawable.ic_radio_button_unchecked, if (on) "Added" else "Not added", tint = if (on) c.primary else c.textSecondary) }
            }
        }
        if (all.isNotEmpty()) Pill("Done", { vm.apply(trackId, before ?: emptySet(), selected) { nav.back(); nav.message("Playlists updated") } }, Modifier.padding(horizontal = Space.page, vertical = Space.md).fillMaxWidth(), enabled = before != null)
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
        TopBar("Edit playlist", nav::back) { TextAction("Save", { vm.save(name, order.map { it.id }) { nav.back() } }, Modifier.padding(end = Space.sm), c.primary) }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = Space.lg)) {
            item { Column(Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.md)) { Field(name, { name = it.take(80) }, "Playlist name", Modifier.fillMaxWidth(), Type.section); Hairline(Modifier.padding(top = Space.sm)) } }
            itemsIndexed(order, { _, t -> "q-" + t.id }) { i, t ->
                Row(drag.itemModifier("q-" + t.id).fillMaxWidth().background(c.background).padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(R.drawable.ic_remove_circle_outline, "Remove ${t.title}", { ids = ArrayList(ids - t.id) }, size = 20.dp, tint = c.textSecondary)
                    Column(Modifier.weight(1f)) { SText(t.title, weight = FontWeight.Medium, maxLines = 1); SText(t.artistName, style = Type.label, color = c.textSecondary, maxLines = 1) }
                    DragHandle(drag, "q-" + t.id, i, order.size) { to -> move(i, to) }
                }
            }
        }
    }
}
