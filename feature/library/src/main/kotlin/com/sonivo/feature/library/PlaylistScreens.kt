package com.sonivo.feature.library

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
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
    fun download() { lasting.launch { downloads.enqueue(ui.value.tracks.filter { it.available && it.downloadable }.map { it.id }) } }
    fun delete(then: () -> Unit) = lasting({ playlists.delete(id) }) { then() }
    fun save(name: String, order: List<String>, then: () -> Unit) = lasting({ playlists.rename(id, name); playlists.setTracks(id, order) }) { then() }
    @AssistedFactory interface Factory { fun create(id: Long): PlaylistViewModel }
}

@Composable
private fun playlistVm(id: Long) = hiltViewModel<PlaylistViewModel, PlaylistViewModel.Factory>(key = "playlist-$id") { it.create(id) }

@Composable
fun PlaylistScreen(id: Long, justCreated: Boolean, vm: PlaylistViewModel = playlistVm(id)) {
    val res = LocalResources.current
    val u by vm.ui.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var announced by rememberSaveable { mutableStateOf(false) }
    val p = u.playlist ?: return
    LaunchedEffect(Unit) { if (justCreated && !announced) { announced = true; nav.message(res.getString(R.string.playlist_created, p.name), res.getString(R.string.add_tracks)) { nav.go(Route.SearchQuery()) } } }
    val more: @Composable () -> Unit = {
        Box {
            IconBtn(R.drawable.ic_more_vert, stringResource(R.string.playlist_options), { menu = true }, tint = c.textSecondary)
            androidx.compose.material3.DropdownMenu(menu, { menu = false }, containerColor = c.elevated) {
                androidx.compose.material3.DropdownMenuItem({ SText(stringResource(R.string.edit_playlist)) }, { menu = false; nav.go(Route.EditPlaylist(id)) })
                androidx.compose.material3.DropdownMenuItem({ SText(stringResource(R.string.delete_playlist)) }, { menu = false; confirm = true })
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
        item {
            val here = u.player.contextTitle == p.name
            val empty = u.tracks.isEmpty()
            DetailHead(Tone.LIKED, p.name, nav::back, { Stack(Modifier.size(Sizing.head)) { Artwork(p.artworkUrl, Modifier.matchParentSize(), name = p.name) } }, {
                SText(stringResource(R.string.playlist, count(R.plurals.tracks, p.trackCount)) + if (p.durationMs > 0) " · ${Durations.long(p.durationMs)}" else "", Modifier.padding(top = Space.sm), Type.label, c.textSecondary)
            }) {
                val all = !empty && u.tracks.all { it.id in u.downloaded }
                IconBtn(R.drawable.ic_edit, stringResource(R.string.edit_playlist), { nav.go(Route.EditPlaylist(id)) }, tint = c.textSecondary)
                if (u.tracks.any { it.downloadable }) IconBtn(R.drawable.ic_arrow_circle_down, stringResource(R.string.download_all), { vm.download(); nav.message(res.getString(R.string.downloading, res.count(R.plurals.tracks, u.tracks.size)), res.getString(R.string.view)) { nav.go(Route.ActiveDownloads) } }, tint = if (all) c.primary else c.textSecondary, enabled = !all)
                more()
                Spacer(Modifier.weight(1f))
                if (!empty) { IconBtn(R.drawable.ic_shuffle, stringResource(R.string.shuffle), { vm.play(0, true) }, Modifier.padding(end = Space.sm), tint = if (here && u.player.shuffle) c.primary else c.textSecondary); PlayFab(here && u.player.isPlaying, vm::toggle) }
            }
        }
        if (u.loaded && u.tracks.isEmpty()) item { SText(stringResource(R.string.this_playlist_is_empty_search_for_something), Modifier.padding(horizontal = Space.page, vertical = Space.lg), color = c.textSecondary); Pill(stringResource(R.string.add_tracks), { nav.go(Route.SearchQuery()) }, Modifier.padding(horizontal = Space.page)) }
        else item {
            Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { nav.go(Route.SearchQuery()) }.padding(horizontal = Space.page, vertical = Space.sm), Arrangement.spacedBy(Space.gap), Alignment.CenterVertically) { Box(Modifier.size(Sizing.track).border(1.dp, c.selected, AlbumShape), Alignment.Center) { SIcon(R.drawable.ic_add, null, tint = c.textSecondary) }; SText(stringResource(R.string.add_tracks), weight = FontWeight.Medium, color = c.textSecondary) }
        }
        items(u.tracks, { it.id }) { t -> TrackRow(t, { vm.play(u.tracks.indexOf(t)) }, active = u.player.current?.id == t.id, downloaded = t.id in u.downloaded) }
    }
    if (confirm) Confirm(stringResource(R.string.delete, p.name), stringResource(R.string.the_tracks_themselves_stay_in_your_library), stringResource(R.string.delete_2), { confirm = false }) { vm.delete { nav.back(); nav.message(res.getString(R.string.playlist_deleted)) } }
}

@HiltViewModel
class PlaylistEditorViewModel @Inject constructor(private val playlists: PlaylistRepository) : ViewModel() {
    val all = playlists.playlists().stateIn(this, emptyList())
    fun containing(trackId: String) = playlists.playlistsContaining(trackId)
    fun create(name: String, trackId: String, then: (Long) -> Unit) = lasting({ playlists.create(name).also { id -> if (trackId.isNotEmpty()) playlists.addTrack(id, trackId) } }, then)
    fun apply(trackId: String, before: Set<Long>, after: Set<Long>, then: () -> Unit) = lasting({ (after - before).forEach { playlists.addTrack(it, trackId) }; (before - after).forEach { playlists.removeTrack(it, trackId) } }) { then() }
}

@Composable
fun CreatePlaylistScreen(trackId: String, onCreated: (Long) -> Unit, vm: PlaylistEditorViewModel = hiltViewModel()) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var name by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().imePadding().padding(horizontal = Space.page), Arrangement.Center) {
        SText(stringResource(R.string.new_playlist), Modifier.semantics { heading() }, Type.headline)
        Field(name, { name = it.take(80) }, stringResource(R.string.playlist_name), Modifier.padding(top = Space.xl).fillMaxWidth(), Type.section)
        Hairline(Modifier.padding(top = Space.s12))
        Row(Modifier.padding(top = Space.xl), Arrangement.spacedBy(Space.s12)) { Pill(stringResource(R.string.create), { busy = true; vm.create(name, trackId, onCreated) }, enabled = name.isNotBlank() && !busy); Pill(stringResource(R.string.cancel), nav::back, style = PillStyle.OUTLINE) }
    }
}

@Composable
fun AddToPlaylistScreen(trackId: String, vm: PlaylistEditorViewModel = hiltViewModel()) {
    val res = LocalResources.current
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
        TopBar(stringResource(R.string.add_to_playlist), nav::back)
        Pill(stringResource(R.string.new_playlist), { nav.go(Route.CreatePlaylist(trackId)) }, Modifier.padding(horizontal = Space.page), PillStyle.OUTLINE)
        if (all.isNotEmpty()) FieldBox(Modifier.padding(horizontal = Space.page, vertical = Space.md).fillMaxWidth()) { SIcon(R.drawable.ic_search, null, size = Sizing.icon, tint = c.textSecondary); Field(query, { query = it }, stringResource(R.string.find_a_playlist), Modifier.weight(1f)) }
        LazyColumn(Modifier.weight(1f)) {
            if (all.isEmpty()) item { SText(stringResource(R.string.you_have_no_playlists_yet), Modifier.padding(Space.page), color = c.textSecondary) }
            items(all.filter { SearchText.fold(query) in SearchText.key(it.name) }, { it.id }) { p ->
                val on = p.id in selected
                LibraryRow(p.name, count(R.plurals.tracks, p.trackCount), { if (on) { added = (added.toSet() - p.id).toLongArray(); removed += p.id } else { removed = (removed.toSet() - p.id).toLongArray(); added += p.id } }, Modifier.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }, cover = { Stack(Modifier.size(Sizing.thumb)) { Artwork(p.artworkUrl, Modifier.matchParentSize(), name = p.name) } }) { SIcon(if (on) R.drawable.ic_check_circle else R.drawable.ic_radio_button_unchecked, if (on) stringResource(R.string.added) else stringResource(R.string.not_added), tint = if (on) c.primary else c.textSecondary) }
            }
        }
        if (all.isNotEmpty()) Pill(stringResource(R.string.done), { vm.apply(trackId, before ?: emptySet(), selected) { nav.back(); nav.message(res.getString(R.string.playlists_updated)) } }, Modifier.padding(horizontal = Space.page, vertical = Space.md).fillMaxWidth(), enabled = before != null)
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
        TopBar(stringResource(R.string.edit_playlist), nav::back) { TopAction(stringResource(R.string.save), { vm.save(name, order.map { it.id }) { nav.back() } }) }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = Space.xl)) {
            item { Column(Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.md)) { Field(name, { name = it.take(80) }, stringResource(R.string.playlist_name), Modifier.fillMaxWidth(), Type.section); Hairline(Modifier.padding(top = Space.sm)) } }
            itemsIndexed(order, { _, t -> "q-" + t.id }) { i, t ->
                Row(drag.itemModifier("q-" + t.id).fillMaxWidth().heightIn(min = Sizing.row).background(c.background).padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(R.drawable.ic_remove_circle_outline, stringResource(R.string.remove_2, t.title), { ids = ArrayList(ids - t.id) }, size = Sizing.icon, tint = c.textSecondary)
                    Column(Modifier.weight(1f)) { SText(t.title, weight = FontWeight.Medium, maxLines = 1); SText(t.artistName, style = Type.label, color = c.textSecondary, maxLines = 1) }
                    DragHandle(drag, "q-" + t.id, i, order.size) { to -> move(i, to) }
                }
            }
        }
    }
}
