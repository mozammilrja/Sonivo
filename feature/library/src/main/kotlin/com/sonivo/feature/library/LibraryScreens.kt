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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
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

enum class LibraryFilter(val label: String) { PLAYLISTS("Playlists"), ALBUMS("Albums"), PODCASTS("Podcasts"), AUDIOBOOKS("Audiobooks"), ARTISTS("Artists"), RADIO("Radio"), VIDEOS("Videos"), DOWNLOADED("Downloaded") }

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
    LazyColumn(Modifier.fillMaxSize().testTag("library"), contentPadding = PaddingValues(bottom = Space.xl)) {
        item(key = "head") {
            Row(Modifier.padding(start = Space.page, end = Space.sm, top = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                SText("Your Library", Modifier.weight(1f).semantics { heading() }, Type.headline, maxLines = 1)
                IconBtn(R.drawable.ic_add, "Create playlist", { nav.go(Route.CreatePlaylist()) })
                HeaderBadge { nav.go(Route.Settings) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), Arrangement.spacedBy(Space.sm)) {
                Chip("All", filter == null, { picked = null })
                LibraryFilter.entries.filter { (it != LibraryFilter.DOWNLOADED || u.hasDownloads) && (it != LibraryFilter.VIDEOS || u.videos > 0) }.forEach { f -> Chip(f.label, f == filter, { picked = f }) }
            }
        }
        if (u.isEmpty) { item(key = "empty") { MessageState("Your library is empty", "Tap the heart while something plays, save an album or podcast, or create a playlist. It all appears here.", Modifier.fillParentMaxHeight(.7f), action = "Explore Sonivo", onAction = { nav.go(Route.Home) }) }; return@LazyColumn }
        if (filter == null) item(key = "tiles") {
            // At most three, so they fill the width evenly on every phone.
            Row(Modifier.padding(horizontal = Space.page, vertical = Space.sm).height(IntrinsicSize.Min), Arrangement.spacedBy(Space.s12)) {
                Tile("${u.liked}", "Liked", Tone.LIKED, Modifier.weight(1f)) { nav.go(Route.Liked) }
                if (u.hasDownloads) Tile("${u.downloads.size}", if (u.pending > 0) "Offline, ${u.pending} to go" else "Offline", Tone.MUSIC, Modifier.weight(1f)) { nav.go(Route.Downloads) }
                else if (u.videos > 0) Tile("${u.videos}", "Saved videos", Tone.ENGLISH, Modifier.weight(1f)) { nav.go(Route.SavedVideos) }
                Tile(null, "History", Tone.LAKE, Modifier.weight(1f)) { nav.go(Route.History) }
            }
        }
        val rows = libraryRows(u, filter, nav).let { l -> if (byName) l.sortedBy { SearchText.fold(it.title) } else l }
        if (rows.isNotEmpty()) item(key = "sort") {
            Row(Modifier.padding(start = Space.page, end = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = Space.touch).clickable(onClickLabel = "Change the order") { byName = !byName }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { SText(if (byName) "By name" else "Recently added", style = Type.label, color = c.textSecondary); SIcon(R.drawable.ic_swap_vert, null, size = 16.dp, tint = c.textSecondary) }
                IconBtn(if (grid) R.drawable.ic_view_list else R.drawable.ic_grid_view, if (grid) "Show as list" else "Show as grid", { grid = !grid }, size = 20.dp, tint = c.textSecondary)
            }
        } else item(key = "none") { SText(if (filter == null) "Playlists, albums, podcasts and people you save appear here." else "Nothing here yet.", Modifier.padding(Space.page), color = c.textSecondary) }
        if (grid) items(rows.chunked(3), { it.first().key }) { three ->
            Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.lg), Arrangement.spacedBy(14.dp)) {
                three.forEach { r -> Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = r.open)) { BoxWithConstraints(Modifier.fillMaxWidth()) { r.cover(maxWidth) }; SText(r.title, Modifier.padding(top = Space.sm), weight = FontWeight.Medium, maxLines = 2); SText(r.kind, style = Type.label, color = c.textSecondary, maxLines = 1) } }
                repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
            }
        } else items(rows, { it.key }) { r -> LibraryRow(r.title, r.subtitle, r.open, cover = { r.cover(56.dp) }) }
    }
}

/** A flat field with a large figure, or the engraving where there is nothing to count. */
@Composable
private fun Tile(number: String?, label: String, tone: Tone, modifier: Modifier, onClick: () -> Unit) = Column(modifier.heightIn(min = 116.dp).fillMaxHeight().clip(AlbumShape).background(tone.field(Sonivo.colors)).clickable(role = Role.Button, onClick = onClick).padding(Space.s12), Arrangement.SpaceBetween) {
    if (number != null) SText(number, style = Type.numeral, maxLines = 1) else Dial(label, Modifier.fillMaxWidth(.6f).height(36.dp), needle = false)
    SText(label, Modifier.padding(top = Space.sm), Type.label, maxLines = 3)
}

private val SPOKEN = setOf(SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST)

private class LibraryEntry(val key: String, val title: String, val kind: String, val more: String, val open: () -> Unit, val cover: @Composable (Dp) -> Unit) { val subtitle get() = listOf(kind, more).filter { it.isNotBlank() }.joinToString(" · ") }

private fun libraryRows(u: LibraryUi, f: LibraryFilter?, nav: Navigator): List<LibraryEntry> = buildList {
    if (f == LibraryFilter.PLAYLISTS) add(LibraryEntry("liked", "Liked", "Playlist", count(u.liked, "track"), { nav.go(Route.Liked) }) { d -> Box(Modifier.size(d).clip(AlbumShape).background(Tone.LIKED.field(Sonivo.colors)), Alignment.Center) { SIcon(R.drawable.ic_favorite_fill, null, size = 22.dp) } })
    if (f == LibraryFilter.DOWNLOADED) add(LibraryEntry("downloads", "Downloaded", "Offline", count(u.downloads.size, "track") + (u.downloads.sumOf { it.bytesTotal }.takeIf { it > 0 }?.let { " · " + Sizes.format(it) } ?: ""), { nav.go(Route.Downloads) }) { d -> Box(Modifier.size(d).clip(AlbumShape).background(Tone.MUSIC.field(Sonivo.colors)), Alignment.Center) { SIcon(R.drawable.ic_arrow_circle_down, null) } })
    if (u.videos > 0 && (f == LibraryFilter.VIDEOS || f == null && u.hasDownloads)) add(LibraryEntry("videos", "Saved Videos", "YouTube", count(u.videos, "video"), { nav.go(Route.SavedVideos) }) { d -> Box(Modifier.size(d).clip(AlbumShape).background(Tone.ENGLISH.field(Sonivo.colors)), Alignment.Center) { SIcon(R.drawable.ic_play_circle, null) } })
    if (f == null || f == LibraryFilter.PLAYLISTS) u.playlists.forEach { p -> add(LibraryEntry("p${p.id}", p.name, "Playlist", count(p.trackCount, "track"), { nav.go(Route.Playlist(p.id)) }) { d -> Stack(Modifier.size(d)) { Artwork(p.artworkUrl, Modifier.matchParentSize(), name = p.name) } }) }
    val series = when (f) {
        null -> u.series; LibraryFilter.PODCASTS -> u.series.filter { it.kind == SeriesKind.PODCAST || it.kind == SeriesKind.SERIES }; LibraryFilter.AUDIOBOOKS -> u.series.filter { it.kind == SeriesKind.AUDIOBOOK }
        LibraryFilter.RADIO -> u.series.filter { it.kind == SeriesKind.STATION }; LibraryFilter.ALBUMS -> u.series.filter { it.kind !in SPOKEN && it.kind != SeriesKind.STATION }; else -> emptyList()
    }
    series.forEach { s -> add(LibraryEntry("s${s.id}", s.title, s.kind.label, s.artistName, { nav.go(Route.Series(s.id)) }) { d -> SeriesThumb(s, d) }) }
    if (f == null || f == LibraryFilter.ARTISTS) u.artists.forEach { a -> add(LibraryEntry("a${a.id}", a.name, a.role, "", { nav.go(Route.Artist(a.id)) }) { d -> PersonThumb(a.name, a.imageUrl, d) }) }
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
            DetailHead(Tone.LIKED, "Liked Audio", nav::back, { SText("${u.tracks.size}", style = Type.numeral.copy(fontSize = 88.sp, lineHeight = 88.sp), maxLines = 1) }, { SText(count(u.tracks.size, "track"), Modifier.padding(top = Space.xs), Type.label, c.textSecondary) }) {
                val all = u.tracks.isNotEmpty() && u.tracks.all { it.id in u.downloaded }
                if (u.tracks.any { it.downloadable }) IconBtn(R.drawable.ic_arrow_circle_down, "Download all", { vm.download(); nav.message("Downloading ${count(u.tracks.size, "track")}", "View") { nav.go(Route.ActiveDownloads) } }, tint = if (all) c.primary else c.textSecondary, enabled = u.tracks.isNotEmpty() && !all)
                Spacer(Modifier.weight(1f))
                IconBtn(R.drawable.ic_shuffle, "Shuffle", { vm.play(0, true) }, Modifier.padding(end = Space.sm), tint = if (u.player.shuffle && u.player.contextTitle == LikedViewModel.TITLE) c.primary else c.textSecondary, enabled = u.tracks.isNotEmpty())
                PlayFab(u.player.isPlaying && u.player.contextTitle == LikedViewModel.TITLE, vm::toggle, enabled = u.tracks.isNotEmpty())
            }
        }
        if (u.loaded && u.tracks.isEmpty()) item { SText("Tap the heart on the player, or \"Save to Liked Audio\" in any track menu, and it shows up here.", Modifier.padding(Space.md), color = c.textSecondary) }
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
        TopBar("History", nav::back) { if (!items.isNullOrEmpty()) TextAction("Clear", { confirm = true }) }
        val list = items
        when {
            list == null -> ListSkeleton()
            list.isEmpty() -> MessageState("No listening history", "Everything you play shows up here, so you can pick it up again.")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = Space.lg)) {
                list.groupBy { dayLabel(it.playedAt) }.forEach { (day, entries) ->
                    item(key = day) { SectionTitle(day, Modifier.padding(top = Space.lg, bottom = Space.xs)) }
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
