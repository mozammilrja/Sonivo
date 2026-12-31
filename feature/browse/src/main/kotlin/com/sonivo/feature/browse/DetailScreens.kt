package com.sonivo.feature.browse

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel(assistedFactory = CategoryViewModel.Factory::class)
class CategoryViewModel @AssistedInject constructor(@Assisted private val id: String, private val catalog: CatalogRepository) : ViewModel() {
    data class Paging(val page: Int = 0, val loading: Boolean = false, val more: Boolean = true, val failed: Boolean = false, /** Pages in a row that added nothing visible. */ val barren: Int = 0, /** A source was missing on one of the pages. */ val partial: Boolean = false)
    val paging = MutableStateFlow(Paging())
    init { next() }
    fun next() {
        val p = paging.value
        if (p.loading || !p.more) return
        paging.value = p.copy(loading = true, failed = false)
        viewModelScope.launch {
            val before = catalog.seriesInCategory(id).first().size
            paging.value = catalog.loadMore(id, p.page).fold({ more -> Paging(p.page + 1, false, more.hasMore, false, if (catalog.seriesInCategory(id).first().size > before) 0 else p.barren + 1, p.partial || more.incomplete) }, { p.copy(failed = true) })
        }
    }
    fun again() { if (!paging.value.loading) { paging.value = Paging(); next() } }
    val category = catalog.category(id).stateIn(this, null)
    val series = catalog.seriesInCategory(id).map<List<AudioSeries>, List<AudioSeries>?> { it }.stateIn(this, null)
    @AssistedFactory interface Factory { fun create(id: String): CategoryViewModel }
}

@Composable
fun CategoryScreen(id: String, vm: CategoryViewModel = hiltViewModel<CategoryViewModel, CategoryViewModel.Factory>(key = "category-$id") { it.create(id) }) {
    val category by vm.category.collectAsStateWithLifecycle()
    val series by vm.series.collectAsStateWithLifecycle()
    val paging by vm.paging.collectAsStateWithLifecycle()
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    val nearEnd by remember { derivedStateOf { scroll.layoutInfo.let { i -> (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 6 } } }
    LaunchedEffect(nearEnd, paging) { if (nearEnd && paging.page > 0 && !paging.failed && paging.barren < 2) vm.next() }
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val cat = category ?: return
    val list = series
    LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(bottom = Space.xl)) {
        item {
            ToneField(when (cat.id) { CategoryIds.HINDI -> Tone.HINDI; CategoryIds.ENGLISH -> Tone.ENGLISH; CategoryIds.MUSIC, CategoryIds.SONGS, CategoryIds.KEERTANS -> Tone.MUSIC; CategoryIds.MEDITATION, CategoryIds.RADIO -> Tone.LAKE; else -> Tone.LIKED }) {
                IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), nav::back, Modifier.padding(start = Space.sm, top = Space.xs))
                SText(cat.title, Modifier.padding(horizontal = Space.page).padding(top = Space.sm).semantics { heading() }, Type.cover)
                if (cat.description.isNotEmpty()) SText(cat.description, Modifier.padding(horizontal = Space.page).padding(top = Space.xs), color = c.textSecondary)
                Spacer(Modifier.height(Space.lg))
            }
        }
        if (list == null) item { ListSkeleton() }
        else if (list.isEmpty() && paging.loading) item { ListSkeleton() }
        else if (list.isEmpty()) item { if (!paging.failed) SText(stringResource(R.string.nothing_here_at_the_moment_some_titles), Modifier.padding(horizontal = Space.page, vertical = Space.md), color = c.textSecondary) }
        else {
            if (list.size > 2) shelf(R.string.to_discover, list.take(8), nav)
            item { SectionTitle(stringResource(R.string.all_in, cat.title), Modifier.padding(top = Space.xl, bottom = Space.xs)) }
            items(list, { it.id }) { s -> LibraryRow(s.title, s.subtitle(), { nav.go(Route.Series(s.id)) }, cover = { SeriesThumb(s) }) }
        }
        if (paging.partial) item { Column(Modifier.padding(horizontal = Space.page, vertical = Space.md)) { SText(stringResource(R.string.one_of_your_audio_sources_didnt_answer), color = c.textSecondary); Pill(stringResource(R.string.try_again), vm::again, Modifier.padding(top = Space.sm), PillStyle.OUTLINE) } }
        if (paging.failed) item { Column(Modifier.padding(horizontal = Space.page, vertical = Space.md)) { SText(stringResource(R.string.couldnt_load_more), color = c.textSecondary); Pill(stringResource(R.string.try_again), vm::next, Modifier.padding(top = Space.sm), PillStyle.OUTLINE) } }
        else if (paging.loading && !list.isNullOrEmpty()) item { ListSkeleton(2) }
        else if (paging.more && paging.barren >= 2) item { Pill(stringResource(R.string.show_more), vm::next, Modifier.padding(horizontal = Space.page, vertical = Space.md), PillStyle.OUTLINE) }
    }
}

data class SeriesUi(val series: AudioSeries? = null, val tracks: List<AudioTrack> = emptyList(), val saved: Boolean = false, val downloads: Map<String, DownloadStatus> = emptyMap(), val player: PlayerState = PlayerState(), val artistImage: String? = null)

@HiltViewModel(assistedFactory = SeriesViewModel.Factory::class)
class SeriesViewModel @AssistedInject constructor(@Assisted private val id: String, private val catalog: CatalogRepository, private val library: LibraryRepository, private val downloads: DownloadRepository, private val player: PlayerController) : ViewModel() {
    val error = MutableStateFlow<String?>(null)
    val loading = MutableStateFlow(true)
    private val series = catalog.seriesById(id)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val artist = series.flatMapLatest { s -> s?.let { catalog.artist(it.artistId) } ?: flowOf(null) }
    val ui = combine(series, catalog.tracks(id), combine(library.isSeriesSaved(id), artist, ::Pair), downloads.downloads(), player.state) { s, t, (saved, a), d, p ->
        SeriesUi(s, t, saved, d.filter { it.track.seriesId == id }.associate { it.track.id to it.status }, p, a?.imageUrl)
    }.stateIn(this, SeriesUi())
    init { load() }
    fun load() { viewModelScope.launch { loading.value = true; error.value = null; error.value = catalog.ensureTracks(id).exceptionOrNull()?.let { if (it is CatalogException) it.message else "" }; loading.value = false } }
    fun toggleSaved() { val on = !ui.value.saved; lasting.launch { library.setSeriesSaved(id, on) } }
    fun playOrPause() { val u = ui.value; if (u.player.current?.seriesId == id) player.togglePlay() else player.play(u.tracks, 0, u.series?.title.orEmpty()) }
    fun shuffle() { val u = ui.value; if (u.player.current?.seriesId == id) player.toggleShuffle() else player.play(u.tracks, 0, u.series?.title.orEmpty(), shuffle = true) }
    fun play(t: AudioTrack) { val u = ui.value; if (u.player.current?.id == t.id) player.togglePlay() else player.play(u.tracks, u.tracks.indexOf(t), u.series?.title.orEmpty()) }
    fun download() { lasting.launch { downloads.enqueue(ui.value.tracks.filter { it.available && it.downloadable }.map { it.id }) } }
    fun removeDownloads() { val ids = ui.value.downloads.keys.toList(); lasting.launch { ids.forEach { downloads.remove(it) } } }
    fun queue() = player.addToQueue(ui.value.tracks)
    @AssistedFactory interface Factory { fun create(id: String): SeriesViewModel }
}

@Composable
fun SeriesScreen(id: String, vm: SeriesViewModel = hiltViewModel<SeriesViewModel, SeriesViewModel.Factory>(key = "series-$id") { it.create(id) }) {
    val res = LocalResources.current
    val u by vm.ui.collectAsStateWithLifecycle()
    val failed by vm.error.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val share = rememberShare()
    var menu by remember { mutableStateOf(false) }
    val s = u.series ?: return PendingPage(!loading, vm::load)
    val here = u.player.current?.seriesId == id
    val playable = u.tracks.filter { it.available }
    val allDownloaded = playable.isNotEmpty() && playable.all { u.downloads[it.id] == DownloadStatus.COMPLETED }
    val downloading = u.downloads.values.any { it == DownloadStatus.QUEUED || it == DownloadStatus.RUNNING }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
        item(key = "header") {
            DetailHead(s.tone(), s.title, nav::back, { SeriesCover(s, Modifier.width(if (s.kind == SeriesKind.AUDIOBOOK) Sizing.headBook else Sizing.head)) }, {
                if (s.altTitle.isNotEmpty()) SText(s.altTitle, Modifier.padding(top = Space.xs), color = c.textSecondary, maxLines = 1)
                Row(Modifier.heightIn(min = Space.touch).clickable(onClickLabel = stringResource(R.string.open)) { nav.go(Route.Artist(s.artistId)) }, verticalAlignment = Alignment.CenterVertically) { SText(s.artistName, style = Type.titleMd, maxLines = 1); SIcon(R.drawable.ic_chevron_right, null, size = Sizing.iconSmall, tint = c.textSecondary) }
                SText(listOfNotNull(stringResource(s.kind.label), s.language.label?.let { stringResource(it) }, s.size(), s.durationMs.takeIf { it > 0 }?.let(Durations::long)).joinToString(" · "), style = Type.label, color = c.textSecondary)
                if (s.description.isNotEmpty()) { var all by remember { mutableStateOf(false) }; SText(s.description, Modifier.padding(top = Space.s12).clickable(onClickLabel = if (all) stringResource(R.string.show_less) else stringResource(R.string.show_all)) { all = !all }, color = c.textSecondary, maxLines = if (all) Int.MAX_VALUE else 3) }
            }) {
                IconBtn(if (u.saved) R.drawable.ic_check_circle else R.drawable.ic_add_circle, if (u.saved) stringResource(R.string.remove_from_library) else stringResource(R.string.save_to_library), vm::toggleSaved, tint = if (u.saved) c.primary else c.textSecondary)
                if (playable.any { it.downloadable } || u.downloads.isNotEmpty()) IconBtn(if (downloading) R.drawable.ic_downloading else R.drawable.ic_arrow_circle_down, if (allDownloaded) stringResource(R.string.remove_downloads) else stringResource(R.string.download_all), {
                    when { allDownloaded -> { vm.removeDownloads(); nav.message(res.getString(R.string.downloads_removed)) }; downloading -> nav.go(Route.ActiveDownloads); else -> { vm.download(); nav.message(res.getString(R.string.downloading, res.count(R.plurals.tracks, playable.size)), res.getString(R.string.view)) { nav.go(Route.ActiveDownloads) } } }
                }, tint = if (allDownloaded || downloading) c.primary else c.textSecondary, enabled = playable.isNotEmpty())
                Box {
                    IconBtn(R.drawable.ic_more_vert, stringResource(R.string.more_options), { menu = true }, tint = c.textSecondary)
                    androidx.compose.material3.DropdownMenu(menu, { menu = false }, containerColor = c.elevated) {
                        @Composable fun entry(label: String, act: () -> Unit) = androidx.compose.material3.DropdownMenuItem({ SText(label) }, { menu = false; act() })
                        entry(stringResource(R.string.add_to_queue)) { vm.queue(); nav.message(res.getString(R.string.added_to_queue)) }
                        entry(when (s.kind) { SeriesKind.SERIES -> stringResource(R.string.more_from_this_speaker); SeriesKind.AUDIOBOOK -> stringResource(R.string.more_by_this_author); SeriesKind.PODCAST, SeriesKind.STATION -> stringResource(R.string.more_from, s.artistName); else -> stringResource(R.string.more_from_this_artist) }) { nav.go(Route.Artist(s.artistId)) }
                        entry(stringResource(R.string.share)) { share(listOfNotNull("${s.title} · ${s.artistName}", s.sourceUrl).joinToString("\n")) }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (s.kind != SeriesKind.STATION) IconBtn(R.drawable.ic_shuffle, stringResource(R.string.shuffle), vm::shuffle, Modifier.padding(end = Space.sm), tint = if (here && u.player.shuffle) c.primary else c.textSecondary, enabled = playable.isNotEmpty())
                PlayFab(here && u.player.isPlaying, vm::playOrPause, enabled = playable.isNotEmpty())
            }
        }
        if (u.tracks.isEmpty()) item { if (loading) ListSkeleton() else Column { Notice(if (failed != null) stringResource(R.string.couldnt_load_the_tracks) else stringResource(R.string.nothing_to_play_here), if (failed == null) stringResource(R.string.the_source_offers_no_audio_for_this) else failed!!.ifEmpty { stringResource(R.string.check_your_connection_and_try_again) }, R.drawable.ic_error); Pill(stringResource(R.string.try_again), vm::load, Modifier.padding(horizontal = Space.page, vertical = Space.md)) } }
        if (u.tracks.any { !it.available }) item { Notice(stringResource(R.string.some_tracks_arent_available), stringResource(R.string.the_source_doesnt_offer_them_at_the), R.drawable.ic_block, Modifier.padding(vertical = Space.sm)) }
        items(u.tracks, { it.id }) { t -> TrackRow(t, { if (t.available) vm.play(t) else nav.message(res.getString(R.string.this_track_isnt_available)) }, active = u.player.current?.id == t.id, showArt = false, number = t.number.takeIf { t.publishedAt == 0L && t.kind != TrackKind.RADIO && it > 0 }, title = t.title, downloaded = u.downloads[t.id] == DownloadStatus.COMPLETED) }
        if (u.tracks.isNotEmpty()) item(key = "credit") { SourceCredit(s.providerId, s.rights, s.sourceUrl, Modifier.padding(Space.md)) }
    }
}

data class ArtistUi(val artist: Artist? = null, val series: List<AudioSeries> = emptyList(), val popular: List<AudioTrack> = emptyList(), val followed: Boolean = false, val player: PlayerState = PlayerState(), val loaded: Boolean = false)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = ArtistViewModel.Factory::class)
class ArtistViewModel @AssistedInject constructor(@Assisted private val id: String, private val catalog: CatalogRepository, private val library: LibraryRepository, private val player: PlayerController) : ViewModel() {
    private val series = catalog.seriesByArtist(id)
    /** The opening track of each of the first series. */
    private val popular = series.map { l -> l.take(5).map { it.id } }.distinctUntilChanged().flatMapLatest { ids ->
        viewModelScope.launch { ids.forEach { catalog.ensureTracks(it) } }
        if (ids.isEmpty()) flowOf(emptyList()) else combine(ids.map { catalog.tracks(it) }) { lists -> lists.mapNotNull { l -> l.firstOrNull { it.available } } }
    }
    val ui = combine(catalog.artist(id), series, popular, library.isFollowed(id), player.state) { a, s, t, f, p -> ArtistUi(a, s, t, f, p, true) }.stateIn(this, ArtistUi())
    fun follow() { lasting.launch { library.setFollowed(id, !ui.value.followed) } }
    fun play(index: Int = 0, shuffle: Boolean = false) = ui.value.let { if (!shuffle && index == 0 && it.player.current?.artistId == id) player.togglePlay() else player.play(it.popular, index, it.artist?.name.orEmpty(), shuffle) }
    fun playTrack(index: Int) = player.play(ui.value.popular, index, ui.value.artist?.name.orEmpty())
    @AssistedFactory interface Factory { fun create(id: String): ArtistViewModel }
}

@Composable
fun ArtistScreen(id: String, vm: ArtistViewModel = hiltViewModel<ArtistViewModel, ArtistViewModel.Factory>(key = "artist-$id") { it.create(id) }) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val share = rememberShare()
    val a = u.artist ?: return PendingPage(u.loaded, null)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.xl)) {
        item {
            // The name at the left, the portrait in its arch at the right, both standing on the same line.
            ToneField(u.series.firstOrNull()?.tone() ?: Tone.LIKED) {
                IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), nav::back, Modifier.padding(start = Space.sm, top = Space.xs))
                Row(Modifier.fillMaxWidth().padding(start = Space.page, end = Space.page), Arrangement.spacedBy(Space.md), Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(bottom = Space.lg)) {
                        SText(a.name, Modifier.semantics { heading() }, if (a.name.length > 16) Type.headline else Type.cover, maxLines = 4)
                        SText(listOf(u.series.sumOf { it.trackCount }.let { n -> if (n > 0) count(if (a.role == "Speaker") R.plurals.discourses else R.plurals.tracks, n) else a.role }, a.summary).filter { it.isNotBlank() }.joinToString(" · "), Modifier.padding(top = Space.sm), Type.label, c.textSecondary, maxLines = 3)
                    }
                    Artwork(a.imageUrl, Modifier.width(144.dp).aspectRatio(3 / 4f), ArchShape, alignment = Alignment.TopCenter, name = a.name, tone = Tone.PLAIN)
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = Space.page, end = Space.page, top = Space.md), verticalAlignment = Alignment.CenterVertically) {
                Pill(if (u.followed) stringResource(R.string.following) else stringResource(R.string.follow), vm::follow, style = PillStyle.OUTLINE)
                IconBtn(R.drawable.ic_share, stringResource(R.string.share), { share(a.name) }, Modifier.padding(start = Space.xs), size = Sizing.icon, tint = c.textSecondary)
                Spacer(Modifier.weight(1f))
                IconBtn(R.drawable.ic_shuffle, stringResource(R.string.shuffle), { vm.play(shuffle = true) }, Modifier.padding(end = Space.sm), tint = c.textSecondary, enabled = u.popular.isNotEmpty())
                PlayFab(u.player.isPlaying && u.player.current?.artistId == id, { vm.play() }, enabled = u.popular.isNotEmpty())
            }
        }
        if (u.popular.isNotEmpty()) item { SectionTitle(stringResource(R.string.start_listening), Modifier.padding(top = Space.xl, bottom = Space.xs)) }
        itemsIndexed(u.popular, { _, t -> t.id }) { i, t ->
            TrackRow(t, { vm.playTrack(i) }, active = u.player.current?.id == t.id, title = t.shortTitle(), subtitle = if (t.durationMs > 0) Durations.clock(t.durationMs) else t.subtitle(), number = i + 1)
        }
        shelf(R.string.titles, u.series.take(20), nav)
    }
}

@HiltViewModel
class ArtistsViewModel @javax.inject.Inject constructor(catalog: CatalogRepository, private val videos: VideoRepository) : ViewModel() {
    val people = catalog.series().map { l -> l.filter { it.kind != SeriesKind.STATION && it.artistName.isNotBlank() }.distinctBy { it.artistId } }.stateIn(this, emptyList())
    val channels = MutableStateFlow<List<VideoChannel>>(emptyList())
    init { viewModelScope.launch { if (videos.access.first() == VideoAccess.ON) channels.value = videos.artists().getOrDefault(emptyList()) } }
}

@Composable
fun ArtistsScreen(vm: ArtistsViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()) {
    val people by vm.people.collectAsStateWithLifecycle()
    val channels by vm.channels.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.artists), nav::back)
        LazyColumn(contentPadding = PaddingValues(bottom = Space.xl)) {
            if (people.isEmpty() && channels.isEmpty()) item { SText(stringResource(R.string.nobody_here_yet_artists_appear_with_the), Modifier.padding(Space.page), color = Sonivo.colors.textSecondary) }
            items(people.chunked(2), { it.first().artistId }) { row -> Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.lg), Arrangement.spacedBy(Space.gap)) { row.forEach { x -> PersonCard(x.artistName, x.artworkUrl, { nav.go(Route.Artist(x.artistId)) }, Modifier.weight(1f)) }; if (row.size == 1) Spacer(Modifier.weight(1f)) } }
            if (channels.isNotEmpty()) item { YouTubeTitle(stringResource(R.string.channels), Modifier.padding(top = Space.md, bottom = Space.s12)) }
            items(channels.chunked(3), { "c-" + it.first().id }) { row -> Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.lg), Arrangement.spacedBy(Space.gap)) { row.forEach { x -> ChannelCard(x, { nav.go(Route.Channel(x.id)) }, Modifier.weight(1f)) }; repeat(3 - row.size) { Spacer(Modifier.weight(1f)) } } }
        }
    }
}
