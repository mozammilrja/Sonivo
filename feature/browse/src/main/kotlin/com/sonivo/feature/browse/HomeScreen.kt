package com.sonivo.feature.browse

import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** Shared by the screens: a StateFlow that stays warm for a moment during navigation and rotation. */
internal fun <T> Flow<T>.stateIn(vm: ViewModel, initial: T) = stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

@HiltViewModel
class SplashViewModel @Inject constructor(private val catalog: CatalogRepository, private val settings: SettingsRepository, private val library: LibraryRepository, private val feeds: FeedStore) : ViewModel() {
    val ready = MutableStateFlow(false)
    /** Only on the very first start; whoever updates has already found their way. */
    var welcome = false; private set
    var firstStart = false; private set
    init {
        viewModelScope.launch {
            firstStart = catalog.isEmpty()
            val s = settings.settings.first()
            // Decided once and remembered: the first sync must not make a new listener look like an old one, nor the other way round.
            if (!s.welcomed && !s.welcomePending) {
                val known = s.lastSyncAt > 0 || s.youTubeAgreedAt > 0 || feeds.feeds().first().isNotEmpty() || library.history(1).first().isNotEmpty() || library.liked().first().isNotEmpty() || library.savedSeries().first().isNotEmpty()
                settings.update { if (known) it.copy(welcomed = true) else it.copy(welcomePending = true) }; welcome = !known
            } else welcome = s.welcomePending
            if (firstStart) launch { catalog.refresh() } // Home shows the skeleton or the error while this runs
            ready.value = true
        }
    }
}

@HiltViewModel
class WelcomeViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    private var answered = false
    val stored = MutableStateFlow(false)
    /** Leaves only when the answer is stored: closing the page ends this scope, and on a real phone that was quicker than the disk. */
    fun answer(languages: Set<LanguageFilter>) { if (answered) return; answered = true; lasting.launch { settings.update { it.copy(welcomed = true, welcomePending = false, languages = languages.map(LanguageFilter::name).toSet()) }; stored.value = true } }
}

@Composable
fun SplashScreen(onDone: (welcome: Boolean) -> Unit, vm: SplashViewModel = hiltViewModel()) {
    val ready by vm.ready.collectAsStateWithLifecycle()
    val progress = remember { Animatable(0f) }
    var left by remember { mutableStateOf(false) }
    // A tap shortens the picture, not the preparation: Home needs what happens meanwhile.
    fun leave() { if (ready && !left) { left = true; onDone(vm.welcome) } }
    LaunchedEffect(ready) { if (ready) { progress.animateTo(1f, tween(if (vm.firstStart) 900 else 350)); leave() } }
    Box(Modifier.fillMaxSize().background(Sonivo.colors.background).systemBarsPadding().clickable(onClickLabel = stringResource(R.string.skip), onClick = ::leave)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { Logo(132.dp); SText("sonivo", Modifier.padding(top = Space.md), Type.cover) }
        SeekBars(progress.value, Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp).width(160.dp))
    }
}

/** First start. Two things only: what to show first, and what happens to the listener's data. */
@Composable
fun WelcomeScreen(onDone: () -> Unit, vm: WelcomeViewModel = hiltViewModel()) {
    val c = Sonivo.colors
    val nav = LocalNavigator.current
    var chosen by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // As a state, it also reaches a page that was built anew meanwhile.
    val stored by vm.stored.collectAsStateWithLifecycle()
    LaunchedEffect(stored) { if (stored) onDone() }
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) {
        LazyColumn(Modifier.weight(1f).testTag("welcome"), contentPadding = PaddingValues(horizontal = Space.page, vertical = Space.lg)) {
            item { Logo(56.dp); SText(stringResource(R.string.choose_your_languages), Modifier.padding(top = Space.lg).semantics { heading() }, Type.cover); SText(stringResource(R.string.these_languages_come_first_on_home_you), Modifier.padding(top = Space.sm, bottom = Space.lg), color = c.textSecondary) }
            item { LanguageGrid(chosen, { l -> chosen = if (l.name in chosen) chosen - l.name else chosen + l.name }) }
            item { SText(stringResource(R.string.sonivo_has_no_account_and_no_tracking), Modifier.padding(top = Space.lg), color = c.textSecondary); TextAction(stringResource(R.string.privacy), { nav.go(Route.Terms) }, Modifier.offset(x = (-8).dp), c.primary) }
        }
        Pill(stringResource(R.string.continue_action), { vm.answer(chosen.mapNotNull { n -> LanguageFilter.entries.firstOrNull { it.name == n } }.toSet()) }, Modifier.padding(horizontal = Space.page, vertical = Space.md).fillMaxWidth(), height = Sizing.field)
    }
}

/** The sections of Home. */
enum class HomePage(val label: Int) { FOR_YOU(R.string.for_you), MUSIC(R.string.music), VIDEOS(R.string.videos), PODCASTS(R.string.podcasts), AUDIOBOOKS(R.string.audiobooks), RADIO(R.string.radio), MEDITATION(R.string.meditation) }

data class HomeUiState(
    val loading: Boolean = true, val series: List<AudioSeries> = emptyList(), val byCategory: Map<String, List<AudioSeries>> = emptyMap(), val history: List<HistoryItem> = emptyList(),
    val musicTracks: List<AudioTrack> = emptyList(), val meditationTracks: List<AudioTrack> = emptyList(), val downloads: List<AudioTrack> = emptyList(), val episodes: List<AudioTrack> = emptyList(),
    val online: Boolean = true, val syncError: String? = null, val sources: List<ProviderState> = emptyList(), val sourcesKnown: Boolean = false, val settings: UserSettings = UserSettings(), val today: Long = 0,
    /** One song of each of the newest albums. */ val newSongs: List<AudioTrack> = emptyList(), /** Languages with a category of their own. */ val languages: List<ContentLanguage> = emptyList(),
) {
    fun shelf(id: String) = byCategory[id].orEmpty()
    val sampleCatalog get() = sources.any { it.info.isSample && it.enabled }
    val sourceConnected get() = !sourcesKnown || sources.any { it.enabled }
    val failed get() = sources.filter { it.health == ProviderHealth.FAILED }
    val meditation get() = byCategory[CategoryIds.MEDITATION].orEmpty()
    private val meditationIds by lazy { meditation.map { it.id }.toSet() }
    /** Music that isn't meant for meditation: the two never share a shelf. */
    val music get() = series.filter { (it.kind == SeriesKind.ALBUM || it.kind == SeriesKind.SINGLE || it.kind == SeriesKind.KEERTAN) && it.id !in meditationIds }
    val podcasts get() = series.filter { it.kind == SeriesKind.PODCAST || it.kind == SeriesKind.SERIES }
    val books get() = series.filter { it.kind == SeriesKind.AUDIOBOOK }
    val stations get() = series.filter { it.kind == SeriesKind.STATION }
    fun of(page: HomePage) = when (page) { HomePage.FOR_YOU -> series; HomePage.MUSIC -> music; HomePage.PODCASTS -> podcasts; HomePage.AUDIOBOOKS -> books; HomePage.RADIO -> stations; HomePage.MEDITATION -> meditation; HomePage.VIDEOS -> emptyList() }

    /** The cover story changes daily and is always something the catalogue really has. */
    fun story(from: List<AudioSeries> = series): AudioSeries? {
        // New releases first: a picture that stays the same for months makes the whole page look old.
        val new = shelf(CategoryIds.NEW).toSet().let { n -> from.filter { it in n && !it.artworkUrl.isNullOrEmpty() }.take(8) }
        if (new.isNotEmpty()) return new[(today % new.size).toInt()]
        val good = from.filter { it.kind != SeriesKind.STATION && !it.artworkUrl.isNullOrEmpty() }.ifEmpty { from.filter { it.kind != SeriesKind.STATION } }
        val own = good.filter { it.language in preferred }.ifEmpty { good }
        return if (own.isEmpty()) null else own[(today % own.size).toInt()]
    }
    /** Audio languages among the chosen ones. */
    val preferred get() = LanguageFilter.entries.filter { it.name in settings.languages }.mapNotNull { it.audio }.toSet()
    val recommended get() = Recommend.from(series, history)
}

/** Titles in the chosen languages come first; everything else keeps its order. */
internal fun preferredFirst(all: List<AudioSeries>, s: UserSettings): List<AudioSeries> = HomeUiState(settings = s).preferred.let { p -> if (p.isEmpty()) all else all.sortedByDescending { it.language in p } }

/** Suggestions from this phone's own history. Nothing leaves the device for them. */
object Recommend {
    fun from(series: List<AudioSeries>, history: List<HistoryItem>, limit: Int = 12): List<AudioSeries> {
        if (history.isEmpty()) return emptyList()
        val heard = history.map { it.track.seriesId }.toSet()
        val people = history.groupingBy { it.track.artistId }.eachCount(); val languages = history.groupingBy { it.track.language }.eachCount()
        val kinds = series.filter { it.id in heard }.groupingBy { it.kind }.eachCount()
        return series.filter { it.id !in heard }.map { s -> s to (people[s.artistId] ?: 0) * 3 + (kinds[s.kind] ?: 0) * 2 + (if (s.language == ContentLanguage.NONE) 0 else languages[s.language] ?: 0) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(limit)
    }
}

@HiltViewModel
class HomeViewModel @Inject constructor(private val catalog: CatalogRepository, library: LibraryRepository, downloads: DownloadRepository, connectivity: Connectivity, private val settings: SettingsRepository, private val player: PlayerController, private val videos: VideoRepository) : ViewModel() {
    val page = MutableStateFlow(HomePage.FOR_YOU)
    val language = MutableStateFlow<LanguageFilter?>(null)
    val playing = player.state.stateIn(this, PlayerState())

    private val shown = listOf(CategoryIds.HINDI, CategoryIds.ENGLISH, CategoryIds.MUSIC, CategoryIds.MEDITATION, CategoryIds.NEW, CategoryIds.TRENDING, CategoryIds.POPULAR_NEW, CategoryIds.NEW_BOOKS)
    private val content = combine(catalog.series(), combine(shown.map(catalog::homeShelf)) { l -> shown.zip(l.toList()).toMap() }, ::Pair)
    private val discovery = combine(catalog.firstTracks(CategoryIds.NEW, NEW_SONGS), catalog.categories()) { songs, c -> songs to c.map { it.id }.toSet().let { ids -> LanguageFilter.entries.mapNotNull { it.audio }.filter { CategoryIds.language(it) in ids } } }
    val state = combine(
        content, combine(library.history(30), catalog.newEpisodes(12), ::Pair), combine(catalog.tracksOfKinds(setOf(TrackKind.MUSIC), 8), catalog.tracksOfKinds(setOf(TrackKind.MEDITATION), 8), ::Pair),
        combine(downloads.downloads(), connectivity.online, ::Pair), combine(catalog.sync, settings.settings, catalog.sources, ::Triple),
    ) { (all, cats), (history, episodes), (music, meditation), (dl, online), (sync, s, sources) ->
        HomeUiState(all.isEmpty() && (sync.running || (sync.error == null && s.lastSyncAt == 0L)), preferredFirst(all, s), cats, history, music, meditation, dl.filter { it.status == DownloadStatus.COMPLETED }.map { it.track }, episodes, online, sync.error, sources, true, s, LocalDate.now().toEpochDay())
    }.combine(discovery) { s, (songs, languages) -> s.copy(newSongs = songs, languages = languages) }.stateIn(this, HomeUiState())

    private val shelves = HomeSections(videos, viewModelScope)
    val video = combine(videos.access, shelves.state, settings.settings) { access, sections, s ->
        HomeVideos(access, sections, videos.topics, setOfNotNull(LanguageFilter.HINDI.takeIf { !s.showHindi }, LanguageFilter.ENGLISH.takeIf { !s.showEnglish }), s.languages.mapNotNull { n -> LanguageFilter.entries.firstOrNull { it.name == n } }.toSet())
    }.stateIn(this, HomeVideos())
    val videoActions = HomeVideoActions(shelves::need, shelves::retry, shelves::more, { lasting.launch { videos.agree() } }, { lasting.launch { videos.switchOff() } })
    val refreshing = MutableStateFlow(false)
    init {
        viewModelScope.launch { firstSync() }
        viewModelScope.launch { videos.access.distinctUntilChanged().collect { if (it != VideoAccess.ON) shelves.clear() } }
        viewModelScope.launch { connectivity.online.collect { if (it) shelves.backOnline() } }
        // Track lists are loaded per series on demand; the music and meditation pages need a few up front.
        // Tried again after each refresh and when the connection returns; what is stored already costs nothing.
        val wanted = content.map { (_, c) -> (c[CategoryIds.NEW].orEmpty().take(NEW_SONGS) + c[CategoryIds.MUSIC].orEmpty().take(2) + c[CategoryIds.MEDITATION].orEmpty().take(4)).map { it.id }.distinct() }.distinctUntilChanged()
        viewModelScope.launch { combine(wanted, connectivity.online, catalog.sync.map { it.running }.distinctUntilChanged(), ::Triple).collectLatest { (ids, online, running) -> if (online && !running) ids.forEach { catalog.ensureTracks(it) } } }
    }
    /** Usually the splash screen has started the first sync. It hasn't when Android ended the app meanwhile and this page was restored. */
    private suspend fun firstSync() { if (settings.settings.first().lastSyncAt == 0L && catalog.sync.value.let { !it.running && it.error == null }) catalog.refresh() }
    fun open(p: HomePage) { page.value = p; if (p != HomePage.VIDEOS && p != HomePage.FOR_YOU) shelves.keepOnly { false } }
    fun choose(l: LanguageFilter?) { language.value = l; if (l != null) shelves.keepOnly { it.language == l || it.language == null } }
    /** Home is visible again. New titles appear without pulling, but the same answer isn't fetched over and over. */
    fun renew() { shelves.renew(); viewModelScope.launch { if (settings.settings.first().lastSyncAt > 0) catalog.refreshIfOlder(RENEW_MS) } }
    /** The listener pulled the page down. */
    fun pull() { viewModelScope.launch { refreshing.value = true; shelves.refresh(); if (catalog.sync.value.running) catalog.sync.first { !it.running } else state.value.let { s -> catalog.refreshIfOlder(if (s.failed.isNotEmpty() || s.syncError != null) 0 else PULL_MS) }; refreshing.value = false } }
    fun refresh() { viewModelScope.launch { catalog.refresh() } }
    fun play(tracks: List<AudioTrack>, index: Int, context: String) = player.play(tracks, index, context)
    fun toggle() = player.togglePlay()
    fun playSeries(s: AudioSeries, failed: () -> Unit) {
        if (player.state.value.current?.seriesId == s.id) return player.togglePlay()
        viewModelScope.launch { catalog.ensureTracks(s.id); val t = catalog.tracks(s.id).first().filter { it.available }; if (t.isEmpty()) failed() else player.play(t, 0, s.title) }
    }
    private companion object { const val NEW_SONGS = 8; const val RENEW_MS = 6 * 3_600_000L; const val PULL_MS = 60_000L }
    /** History entries continue in their own series. */
    fun resume(item: HistoryItem) { viewModelScope.launch {
        // What is stored plays at once; only an unknown series has to be fetched first.
        val tracks = catalog.tracks(item.track.seriesId).first().ifEmpty { catalog.ensureTracks(item.track.seriesId); catalog.tracks(item.track.seriesId).first() }.takeIf { l -> l.any { it.id == item.track.id } } ?: listOf(item.track)
        player.play(tracks, tracks.indexOfFirst { it.id == item.track.id }.coerceAtLeast(0), item.track.seriesTitle)
    } }
}

class HomeActions(
    val open: (HomePage) -> Unit = {}, val choose: (LanguageFilter?) -> Unit = {}, val refresh: () -> Unit = {}, val pull: () -> Unit = {}, val resume: (HistoryItem) -> Unit = {},
    val play: (List<AudioTrack>, Int, String) -> Unit = { _, _, _ -> }, val playSeries: (AudioSeries) -> Unit = {},
)

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val page by vm.page.collectAsStateWithLifecycle()
    val language by vm.language.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val video by vm.video.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val res = LocalResources.current
    LifecycleStartEffect(vm) { vm.renew(); onStopOrDispose { } }
    HomeContent(s, page, language, playing, HomeActions(vm::open, vm::choose, vm::refresh, vm::pull, vm::resume, vm::play, { x -> vm.playSeries(x) { nav.message(res.getString(R.string.this_cant_be_played_right_now)) } }), video, vm.videoActions, refreshing)
}

private val passing = HomeVideoActions(active = false)

internal fun greeting(hour: Int) = when (hour) { in 5..11 -> R.string.good_morning; in 12..16 -> R.string.good_afternoon; else -> R.string.good_evening }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeContent(s: HomeUiState, page: HomePage, language: LanguageFilter?, playing: PlayerState, a: HomeActions, video: HomeVideos = HomeVideos(), va: HomeVideoActions = HomeVideoActions(), refreshing: Boolean = false) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    if (s.sourceConnected && s.series.isEmpty() && !s.online && s.downloads.isEmpty()) { FirstLaunchOffline(a.refresh); return }
    val pages = sections(s, page, video)
    val pager = rememberPagerState(pages.indexOf(page)) { pages.size }
    val open by rememberUpdatedState(page)
    // A tap on a tab moves the pages; when only their number changed, everything stays in place.
    var known by remember { mutableStateOf(pages) }
    LaunchedEffect(page, pages) { val i = pages.indexOf(page); val moved = known != pages; known = pages; if (i != pager.currentPage) { if (moved || abs(i - pager.currentPage) > 2) pager.scrollToPage(i) else pager.animateScrollToPage(i) } }
    // Whatever stands still in the end is open, also when a finger stopped the way to another tab.
    LaunchedEffect(pages) { snapshotFlow { pager.settledPage to pager.isScrollInProgress }.drop(1).collect { (i, moving) -> if (!moving) pages.getOrNull(i)?.let { if (it != open) a.open(it) } } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.page, end = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            SText("sonivo", Modifier.weight(1f), Type.section)
            IconBtn(R.drawable.ic_search, stringResource(R.string.search), { nav.go(Route.SearchQuery()) })
            HeaderBadge { nav.go(Route.Settings) }
        }
        Masthead(pages.map { it to stringResource(it.label) }, pages.getOrElse(pager.targetPage) { page }, a.open)
        PullToRefreshBox(refreshing, a.pull, Modifier.fillMaxSize()) { HorizontalPager(pager, Modifier.fillMaxSize(), key = { pages.getOrNull(it)?.name ?: it }) { at -> val page = pages.getOrNull(at) ?: return@HorizontalPager; BoxWithConstraints(Modifier.fillMaxSize()) {
            // Pages that only pass by don't ask YouTube for anything.
            val va = if (page == open) va else passing
            val list = rememberLazyListState()
            var shown by rememberSaveable { mutableStateOf(language?.name) }
            LaunchedEffect(language) { if (shown != language?.name) { shown = language?.name; list.scrollToItem(0) } }
            val tall = Modifier.fillMaxWidth().heightIn(min = maxHeight * .8f)
            // A new notice goes above the first item, where nobody at the top of the page would see it.
            LaunchedEffect(s.failed.isNotEmpty()) { if (s.failed.isNotEmpty() && list.firstVisibleItemIndex <= 1 && list.firstVisibleItemScrollOffset == 0) list.scrollToItem(0) }
            LazyColumn(Modifier.testTag(if (page == open) "home" else "home-aside").fillMaxSize(), list, contentPadding = PaddingValues(bottom = Space.xl)) {
                fun state(content: @Composable (Modifier) -> Unit) = item(key = "state") { content(tall) }
                val chips = languages(s, page, video)
                val l = language.takeIf { it in chips }
                if (s.online && chips.isNotEmpty()) item(key = "chips") {
                    ChipRow { Chip(stringResource(R.string.all), l == null, { a.choose(null) }); chips.forEach { x -> Chip(stringResource(x.label), x == l, { a.choose(x) }) } }
                }
                val here = s.of(page).filter { l?.audio == null || it.language == l.audio }
                val videoPage = video.access.possible && video.access != VideoAccess.OFF
                when {
                    !s.online -> offline(s.downloads, playing, a, tall)
                    page == HomePage.VIDEOS -> videos(video, va, l, nav, tall)
                    page == HomePage.FOR_YOU && s.series.isEmpty() && videoPage -> forYou(s, video, va, playing, a, nav)
                    !s.sourceConnected && s.series.isEmpty() -> state { MessageState(stringResource(R.string.no_audio_source_is_connected), stringResource(R.string.choose_where_sonivo_may_get_audio_from), it, action = stringResource(R.string.audio_sources), onAction = { nav.go(Route.Sources) }) }
                    s.series.isEmpty() && s.syncError != null -> state { MessageState(stringResource(R.string.couldnt_load_the_catalogue), s.syncError, it, action = stringResource(R.string.try_again), onAction = a.refresh) }
                    s.loading -> item(key = "skeleton") { HomeSkeleton() }
                    here.isEmpty() && (page != HomePage.FOR_YOU || s.history.isEmpty()) -> state { empty(page, it) { nav.go(Route.Sources) } }
                    else -> {
                        if (s.failed.isNotEmpty()) item(key = "failed") { Notice(stringResource(R.string.cant_be_reached, s.failed.joinToString { it.info.name }), stringResource(R.string.everything_else_keeps_working_pull_down_to), modifier = Modifier.padding(vertical = Space.s12)) }
                        when (page) {
                            HomePage.FOR_YOU -> forYou(s, video, va, playing, a, nav)
                            HomePage.MUSIC -> music(s, here, playing, a, nav)
                            HomePage.PODCASTS -> podcasts(s, here, playing, a, nav)
                            HomePage.AUDIOBOOKS -> books(s, here, playing, a, nav)
                            HomePage.RADIO -> radio(here, playing, a, nav)
                            HomePage.MEDITATION -> { story(s, here, playing, a, nav, R.string.for_a_quiet_moment); grid(R.string.meditations, here.filter { it.kind == SeriesKind.MEDITATION }, nav); tracks(R.string.meditation_music, s.meditationTracks, playing, a); grid(R.string.calm_albums, here.filter { it.kind != SeriesKind.MEDITATION }, nav) }
                            HomePage.VIDEOS -> Unit
                        }
                    }
                }
                if (s.sampleCatalog) item(key = "sample") { SText(stringResource(R.string.development_build_with_a_sample_catalogue_of), Modifier.padding(horizontal = Space.page, vertical = Space.lg), Type.label, c.textMuted) }
            }
        } } }
    }
}

/** Sections without content stay away, so nobody is led to an empty page. What is open now never disappears under the finger. */
internal fun sections(s: HomeUiState, open: HomePage, v: HomeVideos) = HomePage.entries.filter { p ->
    p == open || when (p) { HomePage.FOR_YOU, HomePage.PODCASTS -> true; HomePage.VIDEOS -> v.access != VideoAccess.MISSING; else -> s.of(p).isNotEmpty() }
}

/** Only languages that really have something on this page. */
internal fun languages(s: HomeUiState, page: HomePage, v: HomeVideos): List<LanguageFilter> = when (page) {
    HomePage.VIDEOS -> if (v.on) LanguageFilter.entries.filter { it !in v.hidden }.sortedByDescending { it in v.favourites } else emptyList()
    HomePage.MUSIC, HomePage.AUDIOBOOKS, HomePage.RADIO, HomePage.PODCASTS -> s.of(page).map { it.language }.toSet().let { have -> LanguageFilter.entries.filter { it.audio != null && it.audio in have } }.takeIf { it.size > 1 }.orEmpty()
    else -> emptyList()
}

@Composable
private fun empty(page: HomePage, modifier: Modifier, onSources: () -> Unit) {
    val (title, body) = when (page) {
        HomePage.MUSIC -> stringResource(R.string.no_music_yet) to stringResource(R.string.none_of_your_audio_sources_has_music)
        HomePage.PODCASTS -> stringResource(R.string.no_podcasts_yet) to stringResource(R.string.paste_the_address_of_a_podcast_and)
        HomePage.AUDIOBOOKS -> stringResource(R.string.no_audiobooks_yet) to stringResource(R.string.none_of_your_audio_sources_has_audiobooks)
        HomePage.RADIO -> stringResource(R.string.no_stations_yet) to stringResource(R.string.internet_radio_is_off_or_not_part)
        HomePage.MEDITATION -> stringResource(R.string.nothing_for_meditation_yet) to stringResource(R.string.none_of_your_audio_sources_has_anything)
        else -> stringResource(R.string.nothing_here_yet) to stringResource(R.string.add_a_podcast_or_switch_on_an)
    }
    MessageState(title, body, modifier, action = if (page == HomePage.PODCASTS) stringResource(R.string.add_a_podcast) else stringResource(R.string.audio_sources), onAction = onSources)
}

private val GAP = Space.xl

private fun LazyListScope.story(s: HomeUiState, from: List<AudioSeries>, playing: PlayerState, a: HomeActions, nav: Navigator, @StringRes line: Int) {
    val x = s.story(from) ?: return
    item(key = "cover") { CoverStory(x.altTitle.takeIf { x.title.length > 48 && it.isNotEmpty() } ?: x.title, stringResource(line) + ". " + x.subtitle(), x.artworkUrl, x.tone(), playing.isPlaying && playing.current?.seriesId == x.id, { nav.go(Route.Series(x.id)) }, { a.playSeries(x) }, Modifier.testTag("cover")) }
}

private fun LazyListScope.forYou(s: HomeUiState, v: HomeVideos, va: HomeVideoActions, playing: PlayerState, a: HomeActions, nav: Navigator) {
    val chart = v.sections[HomeSectionType.POPULAR]?.videos.orEmpty()
    if (s.series.isNotEmpty()) story(s, s.series, playing, a, nav, greeting(LocalTime.now().hour))
    else if (chart.isNotEmpty()) item(key = "cover") { chart.first().let { x -> CoverStory(x.title, stringResource(R.string.popular_in_india_today, stringResource(greeting(LocalTime.now().hour))), x.thumbnailUrl, Tone.LIKED, false, { nav.go(Route.Video(x.id)) }, null, Modifier.testTag("cover")) } }
    if (v.access == VideoAccess.ASK) item(key = "consent") { YouTubeConsent(va.agree, va.decline, Modifier.padding(top = Space.lg)) }
    if (v.access == VideoAccess.NO_KEY) item(key = "no-key") { Notice(stringResource(R.string.videos_need_a_key), stringResource(R.string.videos_need_a_key_why), modifier = Modifier.padding(top = Space.lg)) }
    continueListening(s.history, playing, a, nav)
    shelf(R.string.recommended_for_you, s.recommended, nav, note = R.string.from_what_you_played_on_this_phone)
    chart(v, va, nav, 5)
    fresh(s, s.music, playing, a, nav)
    discover(s, v, nav)
    // Few language shelves instead of all: the chosen ones, or the first three. The others wait in the Videos section.
    val first = v.favourites.filter { it !in v.hidden }.ifEmpty { LanguageFilter.entries.filter { it !in v.hidden }.take(3) }
    LanguageFilter.entries.filter { it in first }.take(4).forEach { videoShelf(HomeSectionType.of(it), v, va, nav) }
    people(s.series, nav)
    videoShelf(HomeSectionType.ARTISTS, v, va, nav)
    episodes(s.episodes.take(4), playing, a, nav)
    shelf(R.string.podcasts, s.podcasts.take(12), nav, all = HomePage.PODCASTS, a)
    shelf(R.string.audiobooks, s.books.take(12), nav, all = HomePage.AUDIOBOOKS, a)
    shelf(R.string.live_radio, s.stations.take(10), nav, all = HomePage.RADIO, a)
    videoShelf(HomeSectionType.PLAYLISTS, v, va, nav)
    videoShelf(HomeSectionType.LATEST, v, va, nav)
    if (s.series.isEmpty()) when {
        s.syncError != null && s.sourceConnected -> item(key = "audio-failed") { Notice(stringResource(R.string.couldnt_load_the_audio_sources), s.syncError, modifier = Modifier.padding(top = GAP), action = stringResource(R.string.try_again), onAction = a.refresh) }
        s.loading -> item(key = "audio-loading") { Column(Modifier.padding(top = GAP)) { ListSkeleton(3) } }
        else -> item(key = "add-audio") { SectionTitle(stringResource(R.string.podcasts_and_audio), Modifier.padding(top = GAP)); SText(stringResource(R.string.add_a_podcast_or_switch_on_an_2), Modifier.padding(horizontal = Space.page, vertical = Space.sm), color = Sonivo.colors.textSecondary); Pill(stringResource(R.string.audio_sources), { nav.go(Route.Sources) }, Modifier.padding(horizontal = Space.page), PillStyle.OUTLINE) }
    }
}

private fun LazyListScope.chart(v: HomeVideos, va: HomeVideoActions, nav: Navigator, places: Int, /** Number one opens the page as a large picture. */ large: Boolean = false) {
    val s = v.sections[HomeSectionType.POPULAR]
    if (s == null || s.videos.isEmpty()) return videoShelf(HomeSectionType.POPULAR, v, va, nav)
    if (!v.on) return
    item(key = "chart") { val title = stringResource(HomeSectionType.POPULAR.title); YouTubeTitle(title, Modifier.padding(top = if (large) Space.md else GAP, bottom = if (large) Space.s12 else Space.xs), stringResource(R.string.all)) { nav.go(Route.Videos(title, section = HomeSectionType.POPULAR.name)) } }
    itemsIndexed(s.videos.take(places), { _, x -> "chart-" + x.id }) { i, x -> if (large && i == 0) ChartLead(x) { nav.go(Route.Video(x.id)) } else ChartRow(i + 1, x) { nav.go(Route.Video(x.id)) } }
}

private fun LazyListScope.videos(v: HomeVideos, va: HomeVideoActions, language: LanguageFilter?, nav: Navigator, tall: Modifier) {
    if (!v.on) { item(key = "consent") { if (v.access == VideoAccess.ASK) YouTubeConsent(va.agree, va.decline, Modifier.padding(top = Space.md)) else if (v.access == VideoAccess.NO_KEY) MessageState(stringResource(R.string.videos_need_a_key), stringResource(R.string.videos_need_a_key_why), tall, action = stringResource(R.string.source_diagnostics), onAction = { nav.go(Route.Diagnostics) }) else MessageState(stringResource(R.string.music_videos_are_off), stringResource(R.string.switch_youtube_on_under_audio_sources_to), tall, action = stringResource(R.string.audio_sources), onAction = { nav.go(Route.Sources) }) }; return }
    if (language != null) return languageVideos(HomeSectionType.of(language), v, va, nav)
    chart(v, va, nav, 6, large = true)
    videoShelf(HomeSectionType.LATEST, v, va, nav)
    LanguageFilter.entries.sortedByDescending { it in v.favourites }.forEach { videoShelf(HomeSectionType.of(it), v, va, nav) }
    videoShelf(HomeSectionType.ARTISTS, v, va, nav)
    videoShelf(HomeSectionType.PLAYLISTS, v, va, nav)
    videoShelf(HomeSectionType.DISCOVERY, v, va, nav)
    if (v.topics.isNotEmpty()) { item(key = "genres") { SectionTitle(stringResource(R.string.genres), Modifier.padding(top = GAP, bottom = Space.s12)) }; tiles(v.topics.map { it.title to { nav.go(Route.Videos(it.title, it.query)) } }) }
}

internal fun LazyListScope.tiles(tiles: List<Pair<String, () -> Unit>>, columns: Int = 2) = items(tiles.withIndex().chunked(columns), { "tile-" + it.first().value.first }) { row ->
    Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.s12), Arrangement.spacedBy(Space.s12)) { row.forEach { (i, x) -> TopicTile(x.first, x.second, Modifier.weight(1f), tileTone(i)) }; if (row.size < columns) Spacer(Modifier.weight(1f)) }
}

/** One language: its videos as a list. */
private fun LazyListScope.languageVideos(type: HomeSectionType, v: HomeVideos, a: HomeVideoActions, nav: Navigator) {
    val s = v.sections[type]
    if (s == null || s.videos.isEmpty()) { videoShelf(type, v, a, nav); if (s != null && !s.loading && s.problem == null) item { SText(stringResource(R.string.no_at_the_moment, stringResource(type.title)), Modifier.padding(Space.page), color = Sonivo.colors.textSecondary) }; return }
    item(key = "video-title") { val title = stringResource(type.title); YouTubeTitle(title, Modifier.padding(top = Space.md, bottom = Space.xs), stringResource(R.string.all)) { nav.go(Route.Videos(title, section = type.name)) } }
    items(s.videos, { "v-" + it.id }) { x -> VideoRow(x, { nav.go(Route.Video(x.id)) }) }
}

private fun LazyListScope.music(s: HomeUiState, here: List<AudioSeries>, playing: PlayerState, a: HomeActions, nav: Navigator) {
    story(s, here, playing, a, nav, if (s.shelf(CategoryIds.NEW).none { it in here }) R.string.album_of_the_day else R.string.new_release); fresh(s, here, playing, a, nav); if (s.newSongs.isEmpty()) tracks(R.string.tracks_to_discover, s.musicTracks, playing, a); people(here, nav); grid(R.string.all_albums, here, nav)
}

/** What the sources published last. Each part appears only when a source really delivers it. */
private fun LazyListScope.fresh(s: HomeUiState, from: List<AudioSeries>, playing: PlayerState, a: HomeActions, nav: Navigator) {
    val here = from.mapTo(HashSet()) { it.id }
    val new = s.shelf(CategoryIds.NEW).filter { it.id in here }; val trending = s.shelf(CategoryIds.TRENDING).filter { it.id in here }; val popular = s.shelf(CategoryIds.POPULAR_NEW).filter { it.id in here && it !in new }
    shelf(R.string.new_releases, new, nav, note = R.string.newest_first)
    tracks(R.string.new_songs, s.newSongs.filter { it.seriesId in here }, playing, a)
    shelf(R.string.trending_music, trending, nav)
    shelf(R.string.popular_new_music, popular, nav, note = R.string.released_lately_played_most)
    shelf(R.string.albums_to_discover, from.filter { it !in new && it !in trending && it !in popular }.take(16), nav)
}

/** Languages the sources really have, as doors to their own pages. */
private fun LazyListScope.discover(s: HomeUiState, v: HomeVideos, nav: Navigator) {
    val all = LanguageFilter.entries.filter { it !in v.hidden && (v.on || it.audio in s.languages) }
    if (all.size < 2) return
    item(key = "languages") {
        val res = LocalResources.current
        SectionTitle(stringResource(R.string.discover_by_language), Modifier.padding(top = GAP, bottom = Space.xs))
        ChipRow { all.forEach { l -> Chip(stringResource(l.label), false) { nav.go(if (v.on) Route.Videos(res.getString(HomeSectionType.of(l).title), section = HomeSectionType.of(l).name) else Route.Category(CategoryIds.language(l.audio!!))) } } }
    }
}

private fun LazyListScope.podcasts(s: HomeUiState, here: List<AudioSeries>, playing: PlayerState, a: HomeActions, nav: Navigator) {
    val ids = here.map { it.id }.toSet()
    continueListening(s.history.filter { it.track.seriesId in ids }, playing, a, nav)
    episodes(s.episodes, playing, a, nav)
    here.filter { it.kind == SeriesKind.PODCAST }.let { if (it.isNotEmpty()) grid(R.string.your_podcasts, it, nav) }
    here.filter { it.kind == SeriesKind.SERIES }.let { talks -> grid(R.string.in_hindi, talks.filter { it.language == ContentLanguage.HINDI }, nav); grid(R.string.in_english, talks.filter { it.language != ContentLanguage.HINDI }, nav) }
    item(key = "add") { Pill(stringResource(R.string.add_a_podcast), { nav.go(Route.Sources) }, Modifier.padding(horizontal = Space.page).padding(top = Space.md), PillStyle.OUTLINE) }
}

private fun LazyListScope.books(s: HomeUiState, here: List<AudioSeries>, playing: PlayerState, a: HomeActions, nav: Navigator) {
    s.story(here)?.let { x -> item(key = "cover") {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { nav.go(Route.Series(x.id)) }.padding(horizontal = Space.page, vertical = Space.md).testTag("cover"), Arrangement.spacedBy(Space.page)) {
            SeriesCover(x, Modifier.width(140.dp))
            Column(Modifier.weight(1f)) { SText(stringResource(R.string.book_of_the_day), style = Type.label, color = Sonivo.colors.textSecondary); SText(x.title, Modifier.padding(top = Space.xs).semantics { heading() }, Type.headline, maxLines = 4); SText(x.artistName, Modifier.padding(top = Space.sm, bottom = Space.md), color = Sonivo.colors.textSecondary, maxLines = 2); PlayFab(playing.isPlaying && playing.current?.seriesId == x.id, { a.playSeries(x) }) }
        }
    } }
    val ids = here.map { it.id }.toSet(); continueListening(s.history.filter { it.track.seriesId in ids }, playing, a, nav)
    shelf(R.string.new_audiobooks, s.shelf(CategoryIds.NEW_BOOKS).filter { it.id in ids }, nav, note = R.string.newest_first)
    shelf(R.string.hindi, here.filter { it.language == ContentLanguage.HINDI }, nav); shelf(R.string.english, here.filter { it.language == ContentLanguage.ENGLISH }, nav); people(here, nav, R.string.authors); grid(R.string.all_audiobooks, here, nav, 3)
}

private fun LazyListScope.radio(here: List<AudioSeries>, playing: PlayerState, a: HomeActions, nav: Navigator) {
    val on = here.firstOrNull { it.id == playing.current?.seriesId } ?: here.first()
    item(key = "cover") {
        Column(Modifier.fillMaxWidth().background(Tone.LAKE.field(Sonivo.colors)).padding(horizontal = Space.page, vertical = Space.lg).testTag("cover")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { SText(on.title, Modifier.semantics { heading() }, Type.headline, maxLines = 2); SText(on.subtitle(), Modifier.padding(top = Space.xs), color = Sonivo.colors.textSecondary, maxLines = 1) }
                PlayFab(playing.isPlaying && playing.current?.seriesId == on.id, { a.playSeries(on) })
            }
            Dial(on.id, Modifier.padding(top = Space.lg).fillMaxWidth().height(56.dp))
        }
    }
    item(key = "stations") { SectionTitle(stringResource(R.string.stations), Modifier.padding(top = Space.xl, bottom = Space.xs)) }
    items(here, { it.id }) { x -> LibraryRow(x.title, x.subtitle(), { nav.go(Route.Series(x.id)) }, cover = { SeriesThumb(x) }) { if (x.id == playing.current?.seriesId) PlayingBars(playing = playing.isPlaying) else IconBtn(R.drawable.ic_play_arrow_fill, stringResource(R.string.play_2, x.title), { a.playSeries(x) }) } }
}

/** The three latest, one below the other: a row of its own for each is easier to hit than a shelf. */
private fun LazyListScope.continueListening(history: List<HistoryItem>, playing: PlayerState, a: HomeActions, nav: Navigator) {
    if (history.isEmpty()) return
    item(key = "recent") { SectionTitle(stringResource(R.string.recently_played), Modifier.padding(top = GAP, bottom = Space.xs), action = stringResource(R.string.all)) { nav.go(Route.History) } }
    items(history.distinctBy { it.track.seriesId }.take(3), { "r-" + it.track.id }) { h -> TrackRow(h.track, { a.resume(h) }, active = h.track.id == playing.current?.id, title = h.track.shortTitle(), subtitle = h.track.artistName) { SText(h.left(), Modifier.padding(end = Space.s12), Type.label, Sonivo.colors.textMuted, maxLines = 1) } }
}

private fun LazyListScope.episodes(list: List<AudioTrack>, playing: PlayerState, a: HomeActions, nav: Navigator) {
    if (list.isEmpty()) return
    item(key = "episodes") { SectionTitle(stringResource(R.string.new_episodes), Modifier.padding(top = GAP, bottom = Space.xs)) }
    items(list, { "e-" + it.id }) { t -> val context = stringResource(R.string.new_episodes); TrackRow(t, { a.play(list, list.indexOf(t), context) }, active = t.id == playing.current?.id) }
}

internal fun LazyListScope.shelf(@StringRes title: Int, series: List<AudioSeries>, nav: Navigator, all: HomePage? = null, a: HomeActions? = null, @StringRes note: Int? = null) { if (series.isNotEmpty()) item(key = "shelf-$title") {
    SectionTitle(stringResource(title), Modifier.padding(top = GAP, bottom = Space.s12), action = if (all != null) stringResource(R.string.all) else null, note = note?.let { stringResource(it) }) { all?.let { a?.open?.invoke(it) } }
    LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.gap)) { items(series, { it.id }) { x -> SeriesCard(x, { nav.go(Route.Series(x.id)) }) } }
} }

/** The people behind the catalogue, in arches. */
private fun LazyListScope.people(series: List<AudioSeries>, nav: Navigator, @StringRes title: Int = R.string.artists_to_discover) {
    val people = series.filter { it.kind != SeriesKind.STATION && it.artistName.isNotBlank() }.distinctBy { it.artistId }.take(12)
    if (people.size < 2) return
    item(key = "people-$title") {
        SectionTitle(stringResource(title), Modifier.padding(top = GAP, bottom = Space.s12), action = stringResource(R.string.all)) { nav.go(Route.Artists) }
        LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.gap)) { items(people, { it.artistId }) { x -> PersonCard(x.artistName, x.artworkUrl, { nav.go(Route.Artist(x.artistId)) }) } }
    }
}

private fun LazyListScope.grid(@StringRes title: Int, series: List<AudioSeries>, nav: Navigator, columns: Int = 2) {
    if (series.isEmpty()) return
    item(key = "grid-$title") { SectionTitle(stringResource(title), Modifier.padding(top = GAP, bottom = Space.s12)) }
    items(series.chunked(columns), { it.first().id + "-$title" }) { row ->
        Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.lg), Arrangement.spacedBy(Space.gap)) { row.forEach { x -> SeriesCard(x, { nav.go(Route.Series(x.id)) }, Modifier.weight(1f), wide = true) }; repeat(columns - row.size) { Spacer(Modifier.weight(1f)) } }
    }
}

private fun LazyListScope.tracks(@StringRes title: Int, tracks: List<AudioTrack>, playing: PlayerState, a: HomeActions) {
    if (tracks.isEmpty()) return
    item(key = "tracks-$title") { SectionTitle(stringResource(title), Modifier.padding(top = GAP, bottom = Space.xs)) }
    items(tracks, { "t-" + it.id }) { t -> val context = stringResource(title); TrackRow(t, { a.play(tracks, tracks.indexOf(t), context) }, active = t.id == playing.current?.id) }
}

private fun LazyListScope.offline(tracks: List<AudioTrack>, playing: PlayerState, a: HomeActions, tall: Modifier) {
    if (tracks.isEmpty()) { item(key = "state") { MessageState(stringResource(R.string.youre_offline), stringResource(R.string.sonivo_streams_so_it_needs_a_connection), tall, R.drawable.ic_wifi_off) }; return }
    item(key = "offline") { SectionTitle(stringResource(R.string.youre_offline), Modifier.padding(top = Space.xl, bottom = Space.xs), Type.headline, note = stringResource(R.string.these_are_saved_on_this_phone)) }
    items(tracks, { it.id }) { t -> val context = stringResource(R.string.downloads); TrackRow(t, { a.play(tracks, tracks.indexOf(t), context) }, active = playing.current?.id == t.id, downloaded = true) }
}

@Composable
fun FirstLaunchOffline(onRetry: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        MessageState(stringResource(R.string.youre_offline), stringResource(R.string.connect_to_wi_fi_or_mobile_data), Modifier.weight(1f), R.drawable.ic_wifi_off, stringResource(R.string.try_again), onAction = onRetry)
        TextAction(stringResource(R.string.open_network_settings), { runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } }, Modifier.padding(horizontal = Space.s12, vertical = Space.md))
    }
}
