package com.sonivo.feature.browse

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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

/** A chip of Home: a language, or one of the two genres of the audio catalog. */
enum class HomeFilter(val label: String, val language: LanguageFilter? = null) {
    ALL("All"), HINDI("Hindi", LanguageFilter.HINDI), PUNJABI("Punjabi", LanguageFilter.PUNJABI), ENGLISH("English", LanguageFilter.ENGLISH), TAMIL("Tamil", LanguageFilter.TAMIL), TELUGU("Telugu", LanguageFilter.TELUGU),
    MALAYALAM("Malayalam", LanguageFilter.MALAYALAM), KANNADA("Kannada", LanguageFilter.KANNADA), BENGALI("Bengali", LanguageFilter.BENGALI), MARATHI("Marathi", LanguageFilter.MARATHI),
    INTERNATIONAL("International", LanguageFilter.INTERNATIONAL), MUSIC("Music"), MEDITATION("Meditation");

    companion object { fun of(l: LanguageFilter) = entries.first { it.language == l } }
}

data class HomeUiState(
    val loading: Boolean = true, val series: List<AudioSeries> = emptyList(), val byCategory: Map<String, List<AudioSeries>> = emptyMap(), val history: List<HistoryItem> = emptyList(),
    val musicTracks: List<AudioTrack> = emptyList(), val meditationTracks: List<AudioTrack> = emptyList(), val downloads: List<AudioTrack> = emptyList(),
    val online: Boolean = true, val syncError: String? = null, val sources: List<ProviderState> = emptyList(), val sourcesKnown: Boolean = false, val settings: UserSettings = UserSettings(),
) {
    val sampleCatalog get() = sources.any { it.info.isSample && it.enabled }
    val sourceConnected get() = !sourcesKnown || sources.any { it.enabled }
    val failed get() = sources.filter { it.health == ProviderHealth.FAILED }
}

@HiltViewModel
class HomeViewModel @Inject constructor(private val catalog: CatalogRepository, library: LibraryRepository, downloads: DownloadRepository, connectivity: Connectivity, settings: SettingsRepository, private val player: PlayerController, private val videos: VideoRepository) : ViewModel() {
    val filter = MutableStateFlow(HomeFilter.ALL)
    val playing = player.state.map { it.current }.distinctUntilChanged().stateIn(this, null)

    private val content = combine(
        catalog.series(), catalog.seriesInCategory(CategoryIds.HINDI), catalog.seriesInCategory(CategoryIds.ENGLISH), catalog.seriesInCategory(CategoryIds.MUSIC), combine(catalog.seriesInCategory(CategoryIds.MEDITATION), catalog.seriesInCategory(CategoryIds.RADIO), catalog.seriesInCategory(CategoryIds.PODCASTS), ::Triple),
    ) { all, h, e, m, (d, r, p) -> all to mapOf(CategoryIds.HINDI to h, CategoryIds.ENGLISH to e, CategoryIds.MUSIC to m, CategoryIds.MEDITATION to d, CategoryIds.RADIO to r, CategoryIds.PODCASTS to p) }

    val state = combine(
        content, library.history(12), combine(catalog.tracksOfKinds(setOf(TrackKind.MUSIC), 8), catalog.tracksOfKinds(setOf(TrackKind.MEDITATION), 8), ::Pair),
        combine(downloads.downloads(), connectivity.online, ::Pair), combine(catalog.sync, settings.settings, catalog.sources, ::Triple),
    ) { (all, cats), history, (music, meditation), (dl, online), (sync, s, sources) ->
        HomeUiState(all.isEmpty() && (sync.running || (sync.error == null && s.lastSyncAt == 0L)), all, cats, history, music, meditation, dl.filter { it.status == DownloadStatus.COMPLETED }.map { it.track }, online, sync.error, sources, true, s)
    }.stateIn(this, HomeUiState())

    private val shelves = HomeSections(videos, viewModelScope)
    val video = combine(videos.access, shelves.state, settings.settings) { access, sections, s ->
        HomeVideos(access, sections, videos.topics, setOfNotNull(LanguageFilter.HINDI.takeIf { !s.showHindi }, LanguageFilter.ENGLISH.takeIf { !s.showEnglish }))
    }.stateIn(this, HomeVideos())
    val videoActions = HomeVideoActions(shelves::need, shelves::retry, shelves::more, { viewModelScope.launch { videos.agree() } }, { viewModelScope.launch { videos.switchOff() } })
    val refreshing = MutableStateFlow(false)
    init {
        viewModelScope.launch { videos.access.distinctUntilChanged().collect { if (it != VideoAccess.ON) shelves.clear() } }
        viewModelScope.launch { connectivity.online.collect { if (it) shelves.backOnline() } }
    }
    fun choose(f: HomeFilter) { filter.value = f; shelves.keepOnly { f == HomeFilter.ALL || it.language == f.language } }
    fun renew() = shelves.renew()
    /** The listener pulled the page down. */
    fun pull() { viewModelScope.launch { refreshing.value = true; shelves.refresh(); catalog.refresh(); refreshing.value = false } }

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
    val video by vm.video.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleStartEffect(vm) { vm.renew(); onStopOrDispose { } }
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    HomeContent(s, filter, playing, vm::choose, vm::refresh, vm::resume, vm::play, video, vm.videoActions, refreshing, vm::pull)
}

internal fun greeting(hour: Int) = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeContent(
    s: HomeUiState, filter: HomeFilter, playing: AudioTrack?, onFilter: (HomeFilter) -> Unit, onRefresh: () -> Unit, onResume: (HistoryItem) -> Unit, onPlay: (List<AudioTrack>, Int, String) -> Unit,
    video: HomeVideos = HomeVideos(), actions: HomeVideoActions = HomeVideoActions(), refreshing: Boolean = false, onPull: () -> Unit = onRefresh,
) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    if (s.sourceConnected && s.series.isEmpty() && !s.online && s.downloads.isEmpty()) { FirstLaunchOffline(onRefresh); return }
    val chips = HomeFilter.entries.filter { (it != HomeFilter.HINDI || s.settings.showHindi) && (it != HomeFilter.ENGLISH || s.settings.showEnglish) &&
        // Without YouTube in the build these languages have no content. Development builds show them, to say what is missing.
        (video.access != VideoAccess.MISSING || it.language == null || it.language.audio != null || s.sampleCatalog) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    var shown by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(filter) }
    LaunchedEffect(filter) { if (shown != filter) { shown = filter; list.scrollToItem(0) } }
    // Videos, or the question whether to show them, stand on their own when there is no audio yet.
    val videoPage = s.online && (video.on || video.access == VideoAccess.ASK)
    val page = Modifier.testTag("home")
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(refreshing, onPull, Modifier.fillMaxSize()) {
        LazyColumn(page.fillMaxSize(), list, contentPadding = PaddingValues(bottom = Space.lg)) {
            item(key = "brand") {
                Column(Modifier.fillMaxWidth()) {
                    if (!s.online) OfflineBar { nav.go(Route.Downloads) }
                    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = Space.md, top = Space.xs), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { HeaderBadge { nav.go(Route.Settings) }; SText("sonivo", style = Type.titleLg) }
                    SText(remember { greeting(java.time.LocalTime.now().hour) }, Modifier.padding(horizontal = Space.md, vertical = Space.xs).semantics { heading() }, Type.headlineLg)
                    SearchBar(Modifier.padding(horizontal = Space.md, vertical = Space.xs))
                }
            }
            stickyHeader(key = "chips") {
                Row(Modifier.fillMaxWidth().background(c.background).horizontalScroll(rememberScrollState()).padding(horizontal = Space.md, vertical = Space.xs), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) { chips.forEach { f -> Chip(f.label, f == filter, { onFilter(f) }) } }
            }
            fun state(content: @Composable (Modifier) -> Unit) = item(key = "state") { content(Modifier.fillParentMaxHeight(.62f)) }
            when {
                !s.online -> offline(s.downloads, playing, onPlay)
                !videoPage && !s.sourceConnected && s.series.isEmpty() -> state { MessageState("No audio source is connected.", "Choose where Sonivo may get audio from.", it, R.drawable.ic_library_music, "Audio sources", onAction = { nav.go(Route.Sources) }) }
                !videoPage && s.series.isEmpty() && s.syncError != null -> state { MessageState("Couldn't load the catalog", s.syncError, it, R.drawable.ic_error, "Try Again", onAction = onRefresh) }
                !videoPage && s.loading -> item(key = "skeleton") { HomeSkeleton() }
                !videoPage && filter.language?.audio == null && filter.language != null -> state { MessageState("No ${filter.label} audio yet", if (video.access == VideoAccess.OFF) "Your audio sources offer nothing in this language. Music videos from YouTube are switched off." else if (s.sampleCatalog) "Music videos need a YouTube API key, which this development build doesn't have. See docs/YOUTUBE_INTEGRATION.md." else "Your audio sources offer nothing in this language.", it, R.drawable.ic_library_music, "Audio sources", onAction = { nav.go(Route.Sources) }) }
                !videoPage && s.series.isEmpty() && s.history.isEmpty() -> state { MessageState("Nothing here yet", "Add a podcast or switch on an audio source to start listening.", it, R.drawable.ic_library_music, "Audio sources", onAction = { nav.go(Route.Sources) }) }
                else -> {
                    if (s.sampleCatalog) item(key = "sample") { SText("Development build · sample catalog with test tones", Modifier.padding(horizontal = Space.md, vertical = Space.xs), Type.label, c.textMuted) }
                    if (s.failed.isNotEmpty()) item(key = "failed") { Notice("${s.failed.joinToString { it.info.name }} can't be reached", "Everything else keeps working. Pull down to try again.", R.drawable.ic_cloud_off, Modifier.padding(vertical = Space.sm)) }
                    if (video.access == VideoAccess.ASK && filter != HomeFilter.MEDITATION) item(key = "consent") { YouTubeConsent(actions.agree, actions.decline, Modifier.padding(vertical = Space.sm)) }
                    when (filter) {
                        HomeFilter.ALL -> all(s, video, actions, playing, nav, onResume, onFilter, onRefresh)
                        HomeFilter.HINDI -> language(s, CategoryIds.HINDI, "Continue Listening · हिंदी", "Popular in Hindi", ContentLanguage.HINDI, playing, nav, onResume) { videoShelf(HomeSectionType.HINDI, video, actions, nav) }
                        HomeFilter.ENGLISH -> language(s, CategoryIds.ENGLISH, "Continue Listening", "Popular in English", ContentLanguage.ENGLISH, playing, nav, onResume) { videoShelf(HomeSectionType.ENGLISH, video, actions, nav) }
                        HomeFilter.MUSIC -> { grid("Music", s.byCategory[CategoryIds.MUSIC].orEmpty(), nav); tracks("Popular Tracks", s.musicTracks, playing, onPlay); videoShelf(HomeSectionType.POPULAR, video, actions, nav); videoShelf(HomeSectionType.DISCOVERY, video, actions, nav); explore(video, nav) { onFilter(HomeFilter.of(it)) } }
                        HomeFilter.MEDITATION -> {
                            grid("Active Meditations", s.byCategory[CategoryIds.MEDITATION].orEmpty().filter { it.kind == SeriesKind.MEDITATION }, nav); tracks("Meditation Music", s.meditationTracks, playing, onPlay)
                            grid(if (s.byCategory[CategoryIds.MEDITATION].orEmpty().any { it.kind == SeriesKind.MEDITATION }) "More for meditation" else "Calm music", s.byCategory[CategoryIds.MEDITATION].orEmpty().filter { it.kind != SeriesKind.MEDITATION }, nav)
                            if (s.byCategory[CategoryIds.MEDITATION].isNullOrEmpty()) item { SText("Your audio sources offer nothing for meditation yet.", Modifier.padding(Space.lg), color = c.textSecondary) }
                        }
                        else -> languageVideos(HomeSectionType.of(filter.language!!), video, actions, nav)
                    }
                }
            }
        }
    }
}

/** Looks like the field of the search tab and opens the search. */
@Composable
internal fun SearchBar(modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(4.dp)).background(if (c.isDark) c.textPrimary else c.surface).clickable(role = Role.Button) { nav.go(Route.SearchQuery()) }.padding(horizontal = Space.md),
        Arrangement.spacedBy(Space.s12), Alignment.CenterVertically,
    ) {
        SIcon(R.drawable.ic_search, null, tint = if (c.isDark) c.deepBg else c.textPrimary)
        SText("What do you want to listen to?", weight = FontWeight.Medium, color = if (c.isDark) c.deepBg else c.textSecondary, maxLines = 1)
    }
}

/** A language without audio series: its videos as a list. */
private fun LazyListScope.languageVideos(type: HomeSectionType, v: HomeVideos, a: HomeVideoActions, nav: Navigator) {
    val s = v.sections[type]
    if (s == null || s.videos.isEmpty()) { videoShelf(type, v, a, nav); if (s != null && !s.loading && s.problem == null) item { SText("No ${type.title.lowercase().replaceFirstChar { it.uppercase() }} at the moment.", Modifier.padding(Space.lg), color = Sonivo.colors.textSecondary) }; return }
    item(key = "video-title") { YouTubeTitle(type.title, Modifier.padding(top = Space.s12, bottom = Space.xs), "See all") { nav.go(Route.Videos(type.title, section = type.name)) } }
    items(s.videos, { "v-" + it.id }) { x -> VideoRow(x, { nav.go(Route.Video(x.id)) }) }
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

private fun LazyListScope.all(s: HomeUiState, v: HomeVideos, a: HomeVideoActions, playing: AudioTrack?, nav: Navigator, onResume: (HistoryItem) -> Unit, onFilter: (HomeFilter) -> Unit, onRefresh: () -> Unit) {
    if (s.series.isNotEmpty()) quick(s.series, true, playing, nav)
    HomeSectionType.entries.forEach { t -> if (t == HomeSectionType.DISCOVERY) explore(v, nav) { onFilter(HomeFilter.of(it)) }; videoShelf(t, v, a, nav) }
    shelf("Popular in Hindi", s.byCategory[CategoryIds.HINDI].orEmpty().take(12), nav)
    shelf("Popular in English", s.byCategory[CategoryIds.ENGLISH].orEmpty().take(12), nav)
    shelf("Music & Meditation", (s.byCategory[CategoryIds.MUSIC].orEmpty() + s.byCategory[CategoryIds.MEDITATION].orEmpty()).distinctBy { it.id }.take(12), nav)
    shelf("Podcasts", s.byCategory[CategoryIds.PODCASTS].orEmpty().take(12), nav)
    if (s.series.isEmpty() && s.syncError != null && s.sourceConnected) item(key = "audio-failed") { Notice("Couldn't load the audio sources", s.syncError, R.drawable.ic_error, Modifier.padding(top = Space.lg)); TextAction("Try Again", onRefresh, Modifier.padding(horizontal = Space.sm), Sonivo.colors.primary) }
    else if (s.series.isEmpty() && s.loading) item(key = "audio-loading") { Column(Modifier.padding(top = Space.lg)) { ListSkeleton(3) } }
    else if (s.series.isEmpty()) item(key = "add-audio") {
        SectionTitle("Podcasts & audio", Modifier.padding(top = Space.lg))
        SText("Add a podcast or switch on an audio source to listen in the background.", Modifier.padding(horizontal = Space.md, vertical = Space.xs), color = Sonivo.colors.textSecondary)
        TextAction("Audio sources", { nav.go(Route.Sources) }, Modifier.padding(horizontal = Space.sm), Sonivo.colors.primary)
    }
    shelf("Live radio", s.byCategory[CategoryIds.RADIO].orEmpty().take(12), nav)
    recents("Recently played", s.history, onResume)
}

private fun LazyListScope.language(s: HomeUiState, category: String, continueTitle: String, title: String, lang: ContentLanguage, playing: AudioTrack?, nav: Navigator, onResume: (HistoryItem) -> Unit, videos: LazyListScope.() -> Unit) {
    val list = s.byCategory[category].orEmpty()
    if (list.isNotEmpty()) quick(list, false, playing, nav)
    recents(continueTitle, s.history.filter { it.track.language == lang && !it.completed }, onResume)
    videos()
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

private fun LazyListScope.offline(tracks: List<AudioTrack>, playing: AudioTrack?, onPlay: (List<AudioTrack>, Int, String) -> Unit) {
    if (tracks.isEmpty()) { item(key = "state") { MessageState("You're offline", "Sonivo streams, so it needs a connection. Your library is still here.", Modifier.fillParentMaxHeight(.62f), R.drawable.ic_wifi_off) }; return }
    item(key = "offline") { SectionTitle("Available offline", Modifier.padding(vertical = Space.s12), Type.headlineLg) }
    items(tracks, { it.id }) { t -> TrackRow(t, { onPlay(tracks, tracks.indexOf(t), "Downloaded Audio") }, active = playing?.id == t.id, downloaded = true) }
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
