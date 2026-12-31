package com.sonivo.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal fun <T> Flow<T>.stateIn(vm: ViewModel, initial: T) = stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

enum class LibraryFilter(val label: String) { PLAYLISTS("Playlists"), SERIES("Series"), ALBUMS("Albums"), RADIO("Radio"), VIDEOS("Videos"), DOWNLOADED("Downloaded") }

data class LibraryUi(val liked: Int = 0, val downloads: List<DownloadItem> = emptyList(), val history: Int = 0, val playlists: List<Playlist> = emptyList(), val series: List<AudioSeries> = emptyList(), val artists: List<Artist> = emptyList(), val loaded: Boolean = false, /** Queued, paused or failed downloads. */ val pending: Int = 0, val videos: Int = 0) {
    val hasDownloads get() = downloads.isNotEmpty() || pending > 0
    val isEmpty get() = loaded && liked == 0 && !hasDownloads && history == 0 && playlists.isEmpty() && series.isEmpty() && artists.isEmpty() && videos == 0
}

@HiltViewModel
class LibraryViewModel @Inject constructor(library: LibraryRepository, playlists: PlaylistRepository, downloads: DownloadRepository, videos: VideoRepository) : ViewModel() {
    val ui = combine(library.liked(), downloads.downloads(), library.history(1), playlists.playlists(), combine(library.savedSeries(), library.followedArtists(), videos.saved(), ::Triple)) { l, d, h, p, (s, a, v) ->
        LibraryUi(l.size, d.filter { it.status == DownloadStatus.COMPLETED }, h.size, p, s, a, true, d.count { it.status != DownloadStatus.COMPLETED }, v.size)
    }.stateIn(this, LibraryUi())
}

@Composable
fun LibraryScreen(vm: LibraryViewModel = hiltViewModel()) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var picked by rememberSaveable { mutableStateOf<LibraryFilter?>(null) }
    val filter = picked.takeIf { (it != LibraryFilter.DOWNLOADED || u.hasDownloads) && (it != LibraryFilter.VIDEOS || u.videos > 0) }
    var byName by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 10.dp, end = Space.xs, top = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            HeaderBadge { nav.go(Route.Settings) }
            SText("Your Library", Modifier.weight(1f).padding(start = 6.dp).semantics { heading() }, Type.headlineLg, maxLines = 1)
            IconBtn(R.drawable.ic_search, "Search", { nav.go(Route.SearchQuery()) })
            IconBtn(R.drawable.ic_add, "Create playlist", { nav.go(Route.CreatePlaylist()) }, size = 30.dp)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md), Arrangement.spacedBy(Space.sm)) { LibraryFilter.entries.filter { (it != LibraryFilter.DOWNLOADED || u.hasDownloads) && (it != LibraryFilter.VIDEOS || u.videos > 0) }.forEach { f -> Chip(f.label, f == filter, { picked = if (filter == f) null else f }) } }
        if (u.isEmpty) { MessageState("Your library is empty", "Save audiobooks, music, podcasts and stations, or create a playlist to build your collection.", icon = R.drawable.ic_library_music, action = "Explore Sonivo", onAction = { nav.go(Route.Home) }); return@Column }
        Row(Modifier.padding(start = Space.md, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.heightIn(min = Space.touch).clickable { byName = !byName }, Arrangement.spacedBy(Space.xs), Alignment.CenterVertically) { SIcon(R.drawable.ic_swap_vert, "Sort by", size = 18.dp); SText(if (byName) "Alphabetical" else "Recents", style = Type.label, weight = FontWeight.SemiBold) }
            Spacer(Modifier.weight(1f))
            IconBtn(if (grid) R.drawable.ic_view_list else R.drawable.ic_grid_view, if (grid) "Show as list" else "Show as grid", { grid = !grid }, size = 20.dp)
        }
        val rows = libraryRows(u, filter, nav, c).let { l -> if (byName) l.filter { it.pinned } + l.filter { !it.pinned }.sortedBy { SearchText.fold(it.title) } else l }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.lg)) {
            if (rows.isEmpty()) item { SText("Nothing here yet.", Modifier.padding(Space.md), color = c.textSecondary) }
            if (grid) items(rows.chunked(2), { it.first().key }) { pair ->
                Row(Modifier.padding(horizontal = Space.md).padding(bottom = Space.md), Arrangement.spacedBy(Space.md)) {
                    pair.forEach { r -> Column(Modifier.weight(1f).clickable(onClick = r.open)) { Box(Modifier.fillMaxWidth().aspectRatio(1f)) { r.cover(Modifier.fillMaxSize()) }; SText(r.title, Modifier.padding(top = Space.sm), weight = FontWeight.Medium, maxLines = 1); SText(r.subtitle, style = Type.label, color = c.textSecondary, maxLines = 1) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            } else items(rows, { it.key }) { r -> LibraryRow(r.title, r.subtitle, r.open, pinned = r.key == "liked", cover = { r.cover(Modifier.size(64.dp)) }) }
        }
    }
}

private val SPOKEN = setOf(SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST)

private class LibraryEntry(val key: String, val title: String, val subtitle: String, val pinned: Boolean, val open: () -> Unit, val cover: @Composable (Modifier) -> Unit)

private val likedBrush = Brush.linearGradient(listOf(Color(0xFF4D3494), Color(0xFF8C7AC8)))

private fun libraryRows(u: LibraryUi, f: LibraryFilter?, nav: Navigator, c: SonivoColors): List<LibraryEntry> = buildList {
    val tile = RoundedCornerShape(4.dp)
    if (f == null || f == LibraryFilter.PLAYLISTS) add(LibraryEntry("liked", "Liked Audio", "Playlist · ${count(u.liked, "track")}", true, { nav.go(Route.Liked) }) { m -> Box(m.background(likedBrush, tile), Alignment.Center) { SIcon(R.drawable.ic_favorite, null, tint = Color.White) } })
    if (u.hasDownloads && (f == null || f == LibraryFilter.DOWNLOADED)) add(LibraryEntry("downloads", "Downloaded Audio", "Offline · ${count(u.downloads.size, "track")}" + (u.downloads.sumOf { it.bytesTotal }.takeIf { it > 0 }?.let { " · " + Sizes.format(it) } ?: "") + (if (u.pending > 0) " · ${u.pending} unfinished" else ""), true, { nav.go(Route.Downloads) }) { m -> Box(m.background(c.downloadTile, tile), Alignment.Center) { SIcon(R.drawable.ic_arrow_circle_down, null, tint = c.primary) } })
    if (u.videos > 0 && (f == null || f == LibraryFilter.VIDEOS)) add(LibraryEntry("videos", "Saved Videos", "YouTube · ${count(u.videos, "video")}", true, { nav.go(Route.SavedVideos) }) { m -> Box(m.background(c.elevated, tile), Alignment.Center) { SIcon(R.drawable.ic_play_circle, null, tint = c.primary) } })
    if (f == null) add(LibraryEntry("history", "Listening History", "Everything you played", true, { nav.go(Route.History) }) { m -> Box(m.background(c.elevated, tile), Alignment.Center) { SIcon(R.drawable.ic_history, null, tint = c.textSecondary) } })
    if (f == null || f == LibraryFilter.PLAYLISTS) u.playlists.forEach { p -> add(LibraryEntry("p${p.id}", p.name, "Playlist · You · ${count(p.trackCount, "track")}", false, { nav.go(Route.Playlist(p.id)) }) { m -> Artwork(p.artworkUrl, m) }) }
    val series = when (f) { null -> u.series; LibraryFilter.SERIES -> u.series.filter { it.kind in SPOKEN }; LibraryFilter.RADIO -> u.series.filter { it.kind == SeriesKind.STATION }; LibraryFilter.ALBUMS -> u.series.filter { it.kind !in SPOKEN && it.kind != SeriesKind.STATION }; else -> emptyList() }
    series.forEach { s -> add(LibraryEntry("s${s.id}", s.title, "${s.kind.label} · ${s.artistName}", false, { nav.go(Route.Series(s.id)) }) { m -> Artwork(s.artworkUrl, m) }) }
    if (f == null) u.artists.forEach { a -> add(LibraryEntry("a${a.id}", a.name, a.role, false, { nav.go(Route.Artist(a.id)) }) { m -> Artwork(a.imageUrl, m, androidx.compose.foundation.shape.CircleShape) }) }
}

data class TrackListUi(val tracks: List<AudioTrack> = emptyList(), val downloaded: Set<String> = emptySet(), val player: PlayerState = PlayerState(), val loaded: Boolean = false)

@HiltViewModel
class LikedViewModel @Inject constructor(private val library: LibraryRepository, private val downloads: DownloadRepository, private val player: PlayerController) : ViewModel() {
    val ui = combine(library.liked(), downloads.downloads(), player.state) { l, d, p -> TrackListUi(l, d.filter { it.status == DownloadStatus.COMPLETED }.map { it.track.id }.toSet(), p, true) }.stateIn(this, TrackListUi())
    fun play(i: Int, shuffle: Boolean = false) = player.play(ui.value.tracks, i, TITLE, shuffle)
    fun toggle() = if (ui.value.player.contextTitle == TITLE) player.togglePlay() else play(0)
    fun unlike(t: AudioTrack) { viewModelScope.launch { library.setLiked(t.id, false) } }
    fun relike(t: AudioTrack) { viewModelScope.launch { library.setLiked(t.id, true) } }
    fun download() { viewModelScope.launch { downloads.enqueue(ui.value.tracks.filter { it.available && it.downloadable }.map { it.id }) } }
    companion object { const val TITLE = "Liked Audio" }
}

@Composable
fun LikedScreen(vm: LikedViewModel = hiltViewModel()) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.lg)) {
        item {
            Column(Modifier.fillMaxWidth().vertical(Tone.LIKED.header(c)).statusBarsPadding().padding(bottom = Space.sm)) {
                IconBtn(R.drawable.ic_arrow_back, "Back", nav::back, Modifier.padding(start = Space.sm, top = Space.sm))
                SText("Liked Audio", Modifier.padding(horizontal = Space.md, vertical = Space.xs).semantics { heading() }, Type.display)
                SText("${count(u.tracks.size, "track")}", Modifier.padding(horizontal = Space.md), Type.label, c.textSecondary)
                Row(Modifier.padding(start = Space.xs, end = Space.md, top = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    val all = u.tracks.isNotEmpty() && u.tracks.all { it.id in u.downloaded }
                    if (u.tracks.any { it.downloadable }) IconBtn(R.drawable.ic_arrow_circle_down, "Download all", { vm.download(); nav.message("Downloading ${count(u.tracks.size, "track")}", "View") { nav.go(Route.ActiveDownloads) } }, tint = if (all) c.primary else c.textSecondary, enabled = u.tracks.isNotEmpty() && !all)
                    Spacer(Modifier.weight(1f))
                    IconBtn(R.drawable.ic_shuffle, "Shuffle", { vm.play(0, true) }, tint = if (u.player.shuffle && u.player.contextTitle == LikedViewModel.TITLE) c.primary else c.textSecondary, enabled = u.tracks.isNotEmpty())
                    Spacer(Modifier.width(Space.sm))
                    PlayFab(u.player.isPlaying && u.player.contextTitle == LikedViewModel.TITLE, vm::toggle, enabled = u.tracks.isNotEmpty())
                }
            }
        }
        if (u.loaded && u.tracks.isEmpty()) item { SText("Tap the plus on the player, or \"Save to Liked Audio\" in any track menu, and it shows up here.", Modifier.padding(Space.md), color = c.textSecondary) }
        items(u.tracks, { it.id }) { t ->
            TrackRow(t, { vm.play(u.tracks.indexOf(t)) }, active = u.player.current?.id == t.id, downloaded = t.id in u.downloaded) {
                IconBtn(R.drawable.ic_favorite_fill, "Remove ${t.title} from Liked Audio", { vm.unlike(t); nav.message("Removed from Liked Audio", "Undo") { vm.relike(t) } }, size = 20.dp, tint = c.primary)
                MoreButton(t)
            }
        }
    }
}

@HiltViewModel
class HistoryViewModel @Inject constructor(private val library: LibraryRepository, private val catalog: CatalogRepository, private val player: PlayerController) : ViewModel() {
    val items = library.history().map<List<HistoryItem>, List<HistoryItem>?> { it }.stateIn(this, null)
    val current = player.state.map { it.current?.id }.distinctUntilChanged().stateIn(this, null)
    fun clear() { viewModelScope.launch { library.clearHistory() } }
    fun play(t: AudioTrack) { viewModelScope.launch { val l = catalog.tracks(t.seriesId).first().ifEmpty { listOf(t) }; player.play(l, l.indexOfFirst { it.id == t.id }.coerceAtLeast(0), t.seriesTitle) } }
}

fun dayLabel(at: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val d = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    return when (d) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "d MMMM" else "d MMMM yyyy")) }
}

@Composable
fun HistoryScreen(vm: HistoryViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Recents", nav::back) { if (!items.isNullOrEmpty()) TextAction("Clear", { confirm = true }) }
        val list = items
        when {
            list == null -> ListSkeleton()
            list.isEmpty() -> MessageState("No listening history", "Everything you play shows up here, so you can pick it up again.", icon = R.drawable.ic_history)
            else -> LazyColumn(contentPadding = PaddingValues(bottom = Space.lg)) {
                list.groupBy { dayLabel(it.playedAt) }.forEach { (day, entries) ->
                    item(key = day) { SectionTitle(day, Modifier.padding(top = Space.s12, bottom = Space.xs), Type.titleMd.copy(fontWeight = FontWeight.Bold)) }
                    items(entries, { it.track.id }) { h ->
                        TrackRow(h.track, { vm.play(h.track) }, active = h.track.id == current, title = h.track.shortTitle(), subtitle = "${h.track.artistName} · ${h.left()}")
                    }
                }
            }
        }
    }
    if (confirm) Confirm("Clear listening history?", "Saved positions of unfinished episodes and chapters are removed too.", "Clear", { confirm = false }) { vm.clear() }
}

@Composable
fun Confirm(title: String, body: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit) = androidx.compose.material3.AlertDialog(
    onClose, containerColor = Sonivo.colors.elevated, title = { SText(title, style = Type.titleLg) }, text = { SText(body, color = Sonivo.colors.textSecondary) },
    confirmButton = { TextAction(action, { onConfirm(); onClose() }, color = Sonivo.colors.primary) }, dismissButton = { TextAction("Cancel", onClose) },
)

@Composable
internal fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = Type.body) {
    val c = Sonivo.colors
    Box(modifier) {
        if (value.isEmpty()) SText(hint, Modifier.fillMaxWidth(), style, c.textMuted, maxLines = 1, align = style.textAlign)
        BasicTextField(value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true, textStyle = style.copy(color = c.textPrimary), cursorBrush = SolidColor(c.primary))
    }
}
