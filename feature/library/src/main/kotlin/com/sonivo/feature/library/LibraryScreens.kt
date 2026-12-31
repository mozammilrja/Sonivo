package com.sonivo.feature.library

import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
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

enum class LibraryFilter(val label: Int) { PLAYLISTS(R.string.playlists), ALBUMS(R.string.albums), PODCASTS(R.string.podcasts), AUDIOBOOKS(R.string.audiobooks), ARTISTS(R.string.artists), RADIO(R.string.radio), VIDEOS(R.string.videos), DOWNLOADED(R.string.downloads) }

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
    val res = LocalResources.current
    var byName by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().testTag("library"), contentPadding = PaddingValues(bottom = Space.xl)) {
        item(key = "head") {
            Row(Modifier.padding(start = Space.page, end = Space.sm, top = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                SText(stringResource(R.string.library), Modifier.weight(1f).semantics { heading() }, Type.headline, maxLines = 1)
                IconBtn(R.drawable.ic_add, stringResource(R.string.new_playlist), { nav.go(Route.CreatePlaylist()) })
                HeaderBadge { nav.go(Route.Settings) }
            }
            ChipRow {
                Chip(stringResource(R.string.all), filter == null, { picked = null })
                LibraryFilter.entries.filter { (it != LibraryFilter.DOWNLOADED || u.hasDownloads) && (it != LibraryFilter.VIDEOS || u.videos > 0) }.forEach { f -> Chip(stringResource(f.label), f == filter, { picked = f }) }
            }
        }
        if (u.isEmpty) { item(key = "empty") { MessageState(stringResource(R.string.your_library_is_empty), stringResource(R.string.tap_the_heart_while_something_plays_save), Modifier.fillParentMaxHeight(.7f), action = stringResource(R.string.explore_sonivo), onAction = { nav.go(Route.Home) }) }; return@LazyColumn }
        if (filter == null) item(key = "tiles") {
            // At most three, so they fill the width evenly on every phone.
            val large = largeText()
            val tiles: @Composable (Modifier) -> Unit = { m ->
                Tile("${u.liked}", stringResource(R.string.liked), Tone.LIKED, m) { nav.go(Route.Liked) }
                if (u.hasDownloads) Tile("${u.downloads.size}", if (u.pending > 0) stringResource(R.string.downloads_to_go, u.pending) else stringResource(R.string.downloads), Tone.MUSIC, m) { nav.go(Route.Downloads) }
                else if (u.videos > 0) Tile("${u.videos}", stringResource(R.string.saved_videos), Tone.ENGLISH, m) { nav.go(Route.SavedVideos) }
                Tile(null, stringResource(R.string.history), Tone.LAKE, m) { nav.go(Route.History) }
            }
            if (large) Column(Modifier.padding(horizontal = Space.page, vertical = Space.sm), Arrangement.spacedBy(Space.s12)) { tiles(Modifier.fillMaxWidth()) }
            else Row(Modifier.padding(horizontal = Space.page, vertical = Space.sm).height(IntrinsicSize.Min), Arrangement.spacedBy(Space.s12)) { tiles(Modifier.weight(1f)) }
        }
        val rows = libraryRows(u, filter, nav, res).let { l -> if (byName) l.sortedBy { SearchText.fold(it.title) } else l }
        if (rows.isNotEmpty()) item(key = "sort") {
            Row(Modifier.padding(start = Space.page, end = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = Space.touch).clickable(onClickLabel = stringResource(R.string.change_the_order)) { byName = !byName }, Arrangement.spacedBy(Space.s6), Alignment.CenterVertically) { SText(if (byName) stringResource(R.string.by_name) else stringResource(R.string.recently_added), style = Type.label, color = c.textSecondary); SIcon(R.drawable.ic_swap_vert, null, size = Sizing.iconSmall, tint = c.textSecondary) }
                IconBtn(if (grid) R.drawable.ic_view_list else R.drawable.ic_grid_view, if (grid) stringResource(R.string.show_as_list) else stringResource(R.string.show_as_grid), { grid = !grid }, size = Sizing.icon, tint = c.textSecondary)
            }
        } else item(key = "none") { SText(if (filter == null) stringResource(R.string.playlists_albums_podcasts_and_people_you_save) else stringResource(R.string.nothing_here_yet_2), Modifier.padding(Space.page), color = c.textSecondary) }
        if (grid) items(rows.chunked(3), { it.first().key }) { three ->
            Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.lg), Arrangement.spacedBy(Space.gap)) {
                three.forEach { r -> Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = r.open)) { BoxWithConstraints(Modifier.fillMaxWidth()) { r.cover(maxWidth) }; SText(r.title, Modifier.padding(top = Space.sm), weight = FontWeight.Medium, maxLines = 2); SText(r.kind, style = Type.label, color = c.textSecondary, maxLines = 1) } }
                repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
            }
        } else items(rows, { it.key }) { r -> LibraryRow(r.title, r.subtitle, r.open, cover = { r.cover(Sizing.thumb) }) }
    }
}

/** A flat field with a large figure, or the engraving where there is nothing to count. */
@Composable
private fun Tile(number: String?, label: String, tone: Tone, modifier: Modifier, onClick: () -> Unit) = Column(modifier.heightIn(min = 116.dp).then(if (largeText()) Modifier else Modifier.fillMaxHeight()).clip(AlbumShape).background(tone.field(Sonivo.colors)).clickable(role = Role.Button, onClick = onClick).padding(Space.s12), Arrangement.SpaceBetween) {
    if (number != null) SText(number, style = Type.numeral, maxLines = 1) else Dial(label, Modifier.fillMaxWidth(.6f).height(36.dp), needle = false)
    SText(label, Modifier.padding(top = Space.sm), Type.label, maxLines = 3)
}

private val SPOKEN = setOf(SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST)

private class LibraryEntry(val key: String, val title: String, val kind: String, val more: String, val open: () -> Unit, val cover: @Composable (Dp) -> Unit) { val subtitle get() = listOf(kind, more).filter { it.isNotBlank() }.joinToString(" · ") }

private fun libraryRows(u: LibraryUi, f: LibraryFilter?, nav: Navigator, res: Resources): List<LibraryEntry> = buildList {
    if (f == LibraryFilter.PLAYLISTS) add(LibraryEntry("liked", res.getString(R.string.liked), res.getString(R.string.playlist_2), res.count(R.plurals.tracks, u.liked), { nav.go(Route.Liked) }) { d -> Box(Modifier.size(d).clip(AlbumShape).background(Tone.LIKED.field(Sonivo.colors)), Alignment.Center) { SIcon(R.drawable.ic_favorite_fill, null, size = Sizing.icon) } })
    if (f == LibraryFilter.DOWNLOADED) add(LibraryEntry("downloads", res.getString(R.string.downloads), res.getString(R.string.on_this_phone), res.count(R.plurals.tracks, u.downloads.size) + (u.downloads.sumOf { it.bytesTotal }.takeIf { it > 0 }?.let { " · " + Sizes.format(it) } ?: ""), { nav.go(Route.Downloads) }) { d -> Box(Modifier.size(d).clip(AlbumShape).background(Tone.MUSIC.field(Sonivo.colors)), Alignment.Center) { SIcon(R.drawable.ic_arrow_circle_down, null) } })
    if (u.videos > 0 && (f == LibraryFilter.VIDEOS || f == null && u.hasDownloads)) add(LibraryEntry("videos", res.getString(R.string.saved_videos), res.getString(R.string.youtube), res.count(R.plurals.videos, u.videos), { nav.go(Route.SavedVideos) }) { d -> Box(Modifier.size(d).clip(AlbumShape).background(Tone.ENGLISH.field(Sonivo.colors)), Alignment.Center) { SIcon(R.drawable.ic_play_circle, null) } })
    if (f == null || f == LibraryFilter.PLAYLISTS) u.playlists.forEach { p -> add(LibraryEntry("p${p.id}", p.name, res.getString(R.string.playlist_2), res.count(R.plurals.tracks, p.trackCount), { nav.go(Route.Playlist(p.id)) }) { d -> Stack(Modifier.size(d)) { Artwork(p.artworkUrl, Modifier.matchParentSize(), name = p.name) } }) }
    val series = when (f) {
        null -> u.series; LibraryFilter.PODCASTS -> u.series.filter { it.kind == SeriesKind.PODCAST || it.kind == SeriesKind.SERIES }; LibraryFilter.AUDIOBOOKS -> u.series.filter { it.kind == SeriesKind.AUDIOBOOK }
        LibraryFilter.RADIO -> u.series.filter { it.kind == SeriesKind.STATION }; LibraryFilter.ALBUMS -> u.series.filter { it.kind !in SPOKEN && it.kind != SeriesKind.STATION }; else -> emptyList()
    }
    series.forEach { s -> add(LibraryEntry("s${s.id}", s.title, res.getString(s.kind.label), s.artistName, { nav.go(Route.Series(s.id)) }) { d -> SeriesThumb(s, d) }) }
    if (f == null || f == LibraryFilter.ARTISTS) u.artists.forEach { a -> add(LibraryEntry("a${a.id}", a.name, a.role, "", { nav.go(Route.Artist(a.id)) }) { d -> PersonThumb(a.name, a.imageUrl, d) }) }
}

data class TrackListUi(val tracks: List<AudioTrack> = emptyList(), val downloaded: Set<String> = emptySet(), val player: PlayerState = PlayerState(), val loaded: Boolean = false)

/** Queues saved before 1.3.0 carry the old name of the page. */
private fun isLiked(p: PlayerState, title: String) = p.contextTitle == title || p.contextTitle == OLD_NAME
private const val OLD_NAME = "Liked Audio"

@HiltViewModel
class LikedViewModel @Inject constructor(private val library: LibraryRepository, private val downloads: DownloadRepository, private val player: PlayerController) : ViewModel() {
    val ui = combine(library.liked(), downloads.downloads(), player.state) { l, d, p -> TrackListUi(l, d.filter { it.status == DownloadStatus.COMPLETED }.map { it.track.id }.toSet(), p, true) }.stateIn(this, TrackListUi())
    fun play(context: String, i: Int, shuffle: Boolean = false) = player.play(ui.value.tracks, i, context, shuffle)
    fun toggle(context: String) = if (isLiked(ui.value.player, context)) player.togglePlay() else play(context, 0)
    fun unlike(t: AudioTrack) { lasting.launch { library.setLiked(t.id, false) } }
    fun relike(t: AudioTrack) { lasting.launch { library.setLiked(t.id, true) } }
    fun download() { lasting.launch { downloads.enqueue(ui.value.tracks.filter { it.available && it.downloadable }.map { it.id }) } }
}

@Composable
fun LikedScreen(vm: LikedViewModel = hiltViewModel()) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val res = LocalResources.current
    val title = stringResource(R.string.liked)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
        item {
            DetailHead(Tone.LIKED, title, nav::back, { SText("${u.tracks.size}", style = Type.figure, maxLines = 1) }, { SText(count(R.plurals.tracks, u.tracks.size), Modifier.padding(top = Space.xs), Type.label, c.textSecondary) }) {
                val all = u.tracks.isNotEmpty() && u.tracks.all { it.id in u.downloaded }
                if (u.tracks.any { it.downloadable }) IconBtn(R.drawable.ic_arrow_circle_down, stringResource(R.string.download_all), { vm.download(); nav.message(res.getString(R.string.downloading, res.count(R.plurals.tracks, u.tracks.size)), res.getString(R.string.view)) { nav.go(Route.ActiveDownloads) } }, tint = if (all) c.primary else c.textSecondary, enabled = u.tracks.isNotEmpty() && !all)
                Spacer(Modifier.weight(1f))
                IconBtn(R.drawable.ic_shuffle, stringResource(R.string.shuffle), { vm.play(title, 0, true) }, Modifier.padding(end = Space.sm), tint = if (u.player.shuffle && isLiked(u.player, title)) c.primary else c.textSecondary, enabled = u.tracks.isNotEmpty())
                PlayFab(u.player.isPlaying && isLiked(u.player, title), { vm.toggle(title) }, enabled = u.tracks.isNotEmpty())
            }
        }
        if (u.loaded && u.tracks.isEmpty()) item { SText(stringResource(R.string.tap_the_heart_on_the_player_or), Modifier.padding(horizontal = Space.page, vertical = Space.md), color = c.textSecondary) }
        items(u.tracks, { it.id }) { t ->
            TrackRow(t, { vm.play(title, u.tracks.indexOf(t)) }, active = u.player.current?.id == t.id, downloaded = t.id in u.downloaded) {
                IconBtn(R.drawable.ic_favorite_fill, stringResource(R.string.remove_from_liked, t.title), { vm.unlike(t); nav.message(res.getString(R.string.removed_from_liked), res.getString(R.string.undo)) { vm.relike(t) } }, size = Sizing.icon, tint = c.primary)
                MoreButton(t)
            }
        }
    }
}

@HiltViewModel
class HistoryViewModel @Inject constructor(private val library: LibraryRepository, private val catalog: CatalogRepository, private val player: PlayerController) : ViewModel() {
    val items = library.history().map<List<HistoryItem>, List<HistoryItem>?> { it }.stateIn(this, null)
    val current = player.state.map { it.current?.id }.distinctUntilChanged().stateIn(this, null)
    fun clear() { lasting.launch { player.forget(); library.clearHistory() } }
    fun play(t: AudioTrack) { viewModelScope.launch { val l = catalog.tracks(t.seriesId).first().ifEmpty { listOf(t) }; player.play(l, l.indexOfFirst { it.id == t.id }.coerceAtLeast(0), t.seriesTitle) } }
}

fun dayLabel(res: Resources, at: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val d = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    return when (d) { today -> res.getString(R.string.today); today.minusDays(1) -> res.getString(R.string.yesterday); else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "d MMMM" else "d MMMM yyyy")) }
}

@Composable
fun HistoryScreen(vm: HistoryViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val res = LocalResources.current
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.history), nav::back) { if (!items.isNullOrEmpty()) TopAction(stringResource(R.string.clear), { confirm = true }, Sonivo.colors.textSecondary) }
        val list = items
        when {
            list == null -> ListSkeleton()
            list.isEmpty() -> MessageState(stringResource(R.string.no_listening_history), stringResource(R.string.everything_you_play_shows_up_here_so))
            else -> LazyColumn(contentPadding = PaddingValues(bottom = Space.xl)) {
                list.groupBy { dayLabel(res, it.playedAt) }.entries.forEachIndexed { i, (day, entries) ->
                    item(key = day) { SectionTitle(day, Modifier.padding(top = if (i == 0) 0.dp else Space.xl, bottom = Space.xs)) }
                    items(entries, { it.track.id }) { h ->
                        TrackRow(h.track, { vm.play(h.track) }, active = h.track.id == current, title = h.track.shortTitle(), subtitle = "${h.track.artistName} · ${h.left()}")
                    }
                }
            }
        }
    }
    if (confirm) Confirm(stringResource(R.string.clear_listening_history), stringResource(R.string.saved_positions_and_the_queue_are_removed), stringResource(R.string.clear), { confirm = false }) { vm.clear() }
}

@Composable
internal fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = Type.body) {
    val c = Sonivo.colors
    Box(modifier) {
        if (value.isEmpty()) SText(hint, Modifier.fillMaxWidth(), style, c.textMuted, maxLines = 1, align = style.textAlign)
        BasicTextField(value, onChange, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true, textStyle = style.copy(color = c.textPrimary), cursorBrush = SolidColor(c.primary))
    }
}
