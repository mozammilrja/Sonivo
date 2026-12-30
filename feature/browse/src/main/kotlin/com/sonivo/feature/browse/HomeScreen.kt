package com.sonivo.feature.browse

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** Shared by the screens: a StateFlow that stays warm for a moment during navigation and rotation. */
internal fun <T> Flow<T>.stateIn(vm: ViewModel, initial: T) = stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

@HiltViewModel
class SplashViewModel @Inject constructor(private val catalog: CatalogRepository) : ViewModel() {
    val ready = MutableStateFlow(false)
    var firstStart = false; private set
    init {
        viewModelScope.launch {
            firstStart = catalog.isEmpty()
            if (firstStart) launch { catalog.refresh() } // Home shows the skeleton or the error while this runs
            ready.value = true
        }
    }
}

@Composable
fun SplashScreen(onDone: () -> Unit, vm: SplashViewModel = hiltViewModel()) {
    val ready by vm.ready.collectAsStateWithLifecycle()
    val progress = remember { Animatable(0f) }
    val c = Sonivo.colors
    var left by remember { mutableStateOf(false) }
    fun leave() { if (!left) { left = true; onDone() } }
    LaunchedEffect(ready) { if (ready) { progress.animateTo(1f, tween(if (vm.firstStart) 900 else 350)); leave() } }
    Box(Modifier.fillMaxSize().background(c.deepBg).systemBarsPadding()) {
        TextAction("Skip", ::leave, Modifier.align(Alignment.TopEnd).padding(Space.sm))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Logo(96.dp)
            SText("sonivo", Modifier.padding(top = Space.md), Type.display)
            SText("Sound Without Limits", Modifier.padding(top = Space.xs), Type.body, c.textSecondary)
        }
        ProgressLine(progress.value, Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).width(160.dp))
    }
}

enum class HomeFilter(val label: String) { ALL("All"), HINDI("Hindi"), ENGLISH("English"), MUSIC("Music"), MEDITATION("Meditation") }

data class HomeState(
    val loading: Boolean = true, val series: List<AudioSeries> = emptyList(), val byCategory: Map<String, List<AudioSeries>> = emptyMap(), val history: List<HistoryItem> = emptyList(),
    val musicTracks: List<AudioTrack> = emptyList(), val meditationTracks: List<AudioTrack> = emptyList(), val downloads: List<AudioTrack> = emptyList(),
    val online: Boolean = true, val syncError: String? = null, val sources: List<ProviderState> = emptyList(), val sourcesKnown: Boolean = false, val settings: UserSettings = UserSettings(),
) {
    val sampleCatalog get() = sources.any { it.info.isSample && it.enabled }
    val sourceConnected get() = !sourcesKnown || sources.any { it.enabled }
    val failed get() = sources.filter { it.health == ProviderHealth.FAILED }
}

@HiltViewModel
class HomeViewModel @Inject constructor(private val catalog: CatalogRepository, library: LibraryRepository, downloads: DownloadRepository, connectivity: Connectivity, settings: SettingsRepository, private val player: PlayerController) : ViewModel() {
    val filter = MutableStateFlow(HomeFilter.ALL)
    val playing = player.state.map { it.current }.distinctUntilChanged().stateIn(this, null)

    private val content = combine(
        catalog.series(), catalog.seriesInCategory(CategoryIds.HINDI), catalog.seriesInCategory(CategoryIds.ENGLISH), catalog.seriesInCategory(CategoryIds.MUSIC), combine(catalog.seriesInCategory(CategoryIds.MEDITATION), catalog.seriesInCategory(CategoryIds.RADIO), catalog.seriesInCategory(CategoryIds.PODCASTS), ::Triple),
    ) { all, h, e, m, (d, r, p) -> all to mapOf(CategoryIds.HINDI to h, CategoryIds.ENGLISH to e, CategoryIds.MUSIC to m, CategoryIds.MEDITATION to d, CategoryIds.RADIO to r, CategoryIds.PODCASTS to p) }

    val state = combine(
        content, library.history(12), combine(catalog.tracksOfKinds(setOf(TrackKind.MUSIC), 8), catalog.tracksOfKinds(setOf(TrackKind.MEDITATION), 8), ::Pair),
        combine(downloads.downloads(), connectivity.online, ::Pair), combine(catalog.sync, settings.settings, catalog.sources, ::Triple),
    ) { (all, cats), history, (music, meditation), (dl, online), (sync, s, sources) ->
        HomeState(all.isEmpty() && (sync.running || (sync.error == null && s.lastSyncAt == 0L)), all, cats, history, music, meditation, dl.filter { it.status == DownloadStatus.COMPLETED }.map { it.track }, online, sync.error, sources, true, s)
    }.stateIn(this, HomeState())

    init {
        // Track lists are loaded per series on demand; the Music and Meditation tabs need a few up front.
        viewModelScope.launch {
            content.map { (_, c) -> (c[CategoryIds.MUSIC].orEmpty().take(2) + c[CategoryIds.MEDITATION].orEmpty().take(4)).map { it.id } }.distinctUntilChanged().collect { ids -> ids.forEach { catalog.ensureTracks(it) } }
        }
    }
    fun refresh() { viewModelScope.launch { catalog.refresh() } }
    fun play(tracks: List<AudioTrack>, index: Int, context: String) = player.play(tracks, index, context)
    /** History entries continue in their own series. */
    fun resume(item: HistoryItem) { viewModelScope.launch {
        // What is stored plays at once; only an unknown series has to be fetched first.
        val tracks = catalog.tracks(item.track.seriesId).first().ifEmpty { catalog.ensureTracks(item.track.seriesId); catalog.tracks(item.track.seriesId).first() }.takeIf { l -> l.any { it.id == item.track.id } } ?: listOf(item.track)
        player.play(tracks, tracks.indexOfFirst { it.id == item.track.id }.coerceAtLeast(0), item.track.seriesTitle)
    } }
}

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    HomeContent(s, filter, playing, { vm.filter.value = it }, vm::refresh, vm::resume, vm::play)
}

@Composable
fun HomeContent(
    s: HomeState, filter: HomeFilter, playing: AudioTrack?, onFilter: (HomeFilter) -> Unit, onRefresh: () -> Unit, onResume: (HistoryItem) -> Unit, onPlay: (List<AudioTrack>, Int, String) -> Unit,
) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    if (s.sourceConnected && s.series.isEmpty() && !s.online && s.downloads.isEmpty()) { FirstLaunchOffline(onRefresh); return }
    Column(Modifier.fillMaxSize()) {
        if (!s.online) OfflineBar { nav.go(Route.Downloads) }
        val chips = HomeFilter.entries.filter { (it != HomeFilter.HINDI || s.settings.showHindi) && (it != HomeFilter.ENGLISH || s.settings.showEnglish) }
        Row(Modifier.fillMaxWidth().background(c.background).horizontalScroll(rememberScrollState()).padding(start = 10.dp, end = Space.md, top = Space.sm, bottom = Space.xs), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
            HeaderBadge { nav.go(Route.Settings) }
            chips.forEach { f -> Chip(f.label, f == filter, { onFilter(f) }) }
        }
        when {
            !s.sourceConnected && s.series.isEmpty() -> MessageState("No audio source is connected.", "Choose where Sonivo may get audio from.", icon = R.drawable.ic_library_music, action = "Audio sources", onAction = { nav.go(Route.Sources) })
            s.series.isEmpty() && s.syncError != null && s.online -> MessageState("Couldn't load the catalog", s.syncError, icon = R.drawable.ic_error, action = "Try Again", onAction = onRefresh)
            !s.online -> OfflineList(s.downloads, playing, onPlay)
            s.loading -> HomeSkeleton()
            s.series.isEmpty() && s.history.isEmpty() -> MessageState("Nothing here yet", "Add a podcast or switch on an audio source to start listening.", icon = R.drawable.ic_library_music, action = "Audio sources", onAction = { nav.go(Route.Sources) })
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.lg)) {
                if (s.sampleCatalog) item(key = "sample") { SText("Development build · sample catalog with test tones", Modifier.padding(horizontal = Space.md, vertical = Space.xs), Type.label, c.textMuted) }
                if (s.failed.isNotEmpty()) item(key = "failed") { Notice("${s.failed.joinToString { it.info.name }} can't be reached", "Everything else keeps working. Pull a new copy later under Storage & Catalog Sync.", R.drawable.ic_cloud_off, Modifier.padding(vertical = Space.sm)) }
                when (filter) {
                    HomeFilter.ALL -> all(s, playing, nav, onResume)
                    HomeFilter.HINDI -> language(s, CategoryIds.HINDI, "Continue Listening · हिंदी", "Popular in Hindi", ContentLanguage.HINDI, playing, nav, onResume)
                    HomeFilter.ENGLISH -> language(s, CategoryIds.ENGLISH, "Continue Listening", "Popular in English", ContentLanguage.ENGLISH, playing, nav, onResume)
                    HomeFilter.MUSIC -> { grid("Music", s.byCategory[CategoryIds.MUSIC].orEmpty(), nav); tracks("Popular Tracks", s.musicTracks, playing, onPlay) }
                    HomeFilter.MEDITATION -> {
                        grid("Active Meditations", s.byCategory[CategoryIds.MEDITATION].orEmpty().filter { it.kind == SeriesKind.MEDITATION }, nav); tracks("Meditation Music", s.meditationTracks, playing, onPlay)
                        grid(if (s.byCategory[CategoryIds.MEDITATION].orEmpty().any { it.kind == SeriesKind.MEDITATION }) "More for meditation" else "Calm music", s.byCategory[CategoryIds.MEDITATION].orEmpty().filter { it.kind != SeriesKind.MEDITATION }, nav)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.quick(series: List<AudioSeries>, liked: Boolean, playing: AudioTrack?, nav: Navigator) = item {
    Column(Modifier.padding(horizontal = Space.md).padding(top = Space.xs), Arrangement.spacedBy(Space.sm)) {
        val cells: List<AudioSeries?> = if (liked) series.take(4) + null + series.drop(4).take(1) else series.take(4)
        cells.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { x -> if (x == null) QuickTile("Liked Audio", { nav.go(Route.Liked) }, Modifier.weight(1f), icon = R.drawable.ic_favorite) else QuickTile(x.title, { nav.go(Route.Series(x.id)) }, Modifier.weight(1f), playing?.seriesId == x.id, x.artworkUrl) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal fun LazyListScope.shelf(title: String, series: List<AudioSeries>, nav: Navigator) { if (series.isNotEmpty()) item(key = "shelf-$title") {
    SectionTitle(title, Modifier.padding(top = Space.lg, bottom = Space.s12))
    LazyRow(contentPadding = PaddingValues(horizontal = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.s12)) { items(series, { it.id }) { x -> MediaCard(x.title, x.subtitle(), x.artworkUrl, { nav.go(Route.Series(x.id)) }) } }
} }

private fun LazyListScope.recents(title: String, items: List<HistoryItem>, onResume: (HistoryItem) -> Unit) { if (items.isNotEmpty()) item(key = "recent-$title") {
    SectionTitle(title, Modifier.padding(top = Space.lg, bottom = Space.s12))
    LazyRow(contentPadding = PaddingValues(horizontal = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.s12)) {
        items(items, { it.track.id }) { h -> MediaCard(h.track.shortTitle(), h.left(), h.track.artworkUrl, { onResume(h) }) }
    }
} }

private fun LazyListScope.grid(title: String, series: List<AudioSeries>, nav: Navigator) {
    if (series.isEmpty()) return
    item(key = "grid-$title") { SectionTitle(title, Modifier.padding(top = Space.lg, bottom = Space.s12)) }
    items(series.chunked(2), { it.first().id + title }) { row ->
        Row(Modifier.padding(horizontal = Space.md).padding(bottom = Space.md), Arrangement.spacedBy(Space.md)) {
            row.forEach { x -> MediaCard(x.title, x.subtitle(), x.artworkUrl, { nav.go(Route.Series(x.id)) }, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

private fun LazyListScope.tracks(title: String, tracks: List<AudioTrack>, playing: AudioTrack?, onPlay: (List<AudioTrack>, Int, String) -> Unit) {
    if (tracks.isEmpty()) return
    item(key = "tracks-$title") { SectionTitle(title, Modifier.padding(top = Space.sm, bottom = Space.xs)) }
    items(tracks, { "t-" + it.id }) { t -> TrackRow(t, { onPlay(tracks, tracks.indexOf(t), title) }, active = t.id == playing?.id) }
}

private fun LazyListScope.all(s: HomeState, playing: AudioTrack?, nav: Navigator, onResume: (HistoryItem) -> Unit) {
    quick(s.series, true, playing, nav)
    recents("Jump back in", s.history, onResume)
    shelf("Popular in Hindi", s.byCategory[CategoryIds.HINDI].orEmpty().take(12), nav)
    shelf("Popular in English", s.byCategory[CategoryIds.ENGLISH].orEmpty().take(12), nav)
    shelf("Music & Meditation", (s.byCategory[CategoryIds.MUSIC].orEmpty() + s.byCategory[CategoryIds.MEDITATION].orEmpty()).distinctBy { it.id }.take(12), nav)
    shelf("Podcasts", s.byCategory[CategoryIds.PODCASTS].orEmpty().take(12), nav)
    shelf("Live radio", s.byCategory[CategoryIds.RADIO].orEmpty().take(12), nav)
}

private fun LazyListScope.language(s: HomeState, category: String, continueTitle: String, title: String, lang: ContentLanguage, playing: AudioTrack?, nav: Navigator, onResume: (HistoryItem) -> Unit) {
    val list = s.byCategory[category].orEmpty()
    quick(list, false, playing, nav)
    recents(continueTitle, s.history.filter { it.track.language == lang && !it.completed }, onResume)
    grid(title, list, nav)
}

@Composable
private fun OfflineBar(onDownloads: () -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth().background(c.elevated).padding(start = Space.md, end = Space.sm), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
        SIcon(R.drawable.ic_cloud_off, null, size = 18.dp, tint = c.textSecondary)
        SText("You're offline", Modifier.weight(1f), Type.label, maxLines = 2)
    }
}

@Composable
private fun OfflineList(tracks: List<AudioTrack>, playing: AudioTrack?, onPlay: (List<AudioTrack>, Int, String) -> Unit) {
    if (tracks.isEmpty()) { MessageState("You're offline", "Sonivo streams its audio, so it needs a connection. Your library is still here.", icon = R.drawable.ic_wifi_off); return }
    LazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Available offline", Modifier.padding(vertical = Space.s12), Type.headlineLg) }
        items(tracks, { it.id }) { t -> TrackRow(t, { onPlay(tracks, tracks.indexOf(t), "Downloaded Audio") }, active = playing?.id == t.id, downloaded = true) }
    }
}

@Composable
fun FirstLaunchOffline(onRetry: () -> Unit) {
    val c = Sonivo.colors
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(c.deepBg).padding(Space.lg), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(top = Space.lg), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) { Logo(36.dp); SText("sonivo", style = Type.titleLg) }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(80.dp).background(c.elevated, androidx.compose.foundation.shape.CircleShape), Alignment.Center) { SIcon(R.drawable.ic_wifi_off, null, size = 40.dp, tint = c.textSecondary) }
        SText("You're offline", Modifier.padding(top = Space.lg), Type.headlineMd)
        SText("Connect to Wi-Fi or mobile data to load audio for the first time.", Modifier.padding(top = Space.sm, start = Space.lg, end = Space.lg), Type.body, c.textSecondary, align = TextAlign.Center)
        Pill("Try Again", onRetry, Modifier.padding(top = Space.lg))
        TextAction("Open Network Settings", { runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } }, Modifier.padding(top = Space.sm))
        Spacer(Modifier.weight(1.3f))
        SText("Sound Without Limits", style = Type.label, color = c.textMuted)
    }
}
