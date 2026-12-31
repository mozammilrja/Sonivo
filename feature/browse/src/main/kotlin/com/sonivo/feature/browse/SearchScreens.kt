package com.sonivo.feature.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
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
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@HiltViewModel
class SearchLandingViewModel @Inject constructor(catalog: CatalogRepository, private val library: LibraryRepository, videos: VideoRepository) : ViewModel() {
    val topics = videos.access.map { if (it == VideoAccess.ON) videos.topics else emptyList() }.stateIn(this, emptyList())
    val categories = catalog.categories().stateIn(this, emptyList())
    val recent = library.recentSearches().stateIn(this, emptyList())
    fun clear() { viewModelScope.launch { library.clearSearches() } }
}

@Composable
fun SearchLandingScreen(vm: SearchLandingViewModel = hiltViewModel()) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val topics by vm.topics.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 10.dp, end = Space.md, top = Space.sm), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { HeaderBadge { nav.go(Route.Settings) }; SText("Search", style = Type.headlineLg) }
        SearchBar(Modifier.padding(horizontal = Space.md, vertical = Space.sm))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.lg)) {
            if (recent.isNotEmpty()) item {
                SectionTitle("Recent searches", style = Type.titleLg, action = "Clear", onAction = vm::clear)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md), Arrangement.spacedBy(Space.sm)) { recent.forEach { q -> Chip(q, false, { nav.go(Route.SearchQuery(q)) }, 36.dp) } }
            }
            item { SectionTitle("Browse all", Modifier.padding(top = Space.sm), Type.titleLg, "See all", { nav.go(Route.BrowseAll) }) }
            categoryGrid(categories, nav)
            if (topics.isNotEmpty()) {
                item(key = "video-title") { YouTubeTitle("Music videos", Modifier.padding(top = Space.sm, bottom = Space.s12)) }
                val cards = LanguageFilter.entries.mapIndexed { i, l -> HomeSectionType.of(l).let { t -> Triple(l.label, LANGUAGE_COLORS[i % LANGUAGE_COLORS.size], Route.Videos(t.title, section = t.name)) } } + topics.map { Triple(it.title, it.colorArgb, Route.Videos(it.title, it.query)) }
                items(cards.chunked(2), { "topic-" + it.first().first }) { row -> Row(Modifier.padding(horizontal = Space.md).padding(bottom = Space.s12), Arrangement.spacedBy(Space.s12)) { row.forEach { (t, color, r) -> TopicCard(t, color, { nav.go(r) }, Modifier.weight(1f)) }; if (row.size == 1) Spacer(Modifier.weight(1f)) } }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.categoryGrid(categories: List<AudioCategory>, nav: Navigator) = items(categories.chunked(2), { it.first().id }) { row ->
    Row(Modifier.padding(horizontal = Space.md).padding(bottom = Space.s12), Arrangement.spacedBy(Space.s12)) {
        row.forEach { CategoryTile(it, { nav.go(Route.Category(it.id)) }, Modifier.weight(1f)) }
        if (row.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
fun BrowseAllScreen(vm: SearchLandingViewModel = hiltViewModel()) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize()) { TopBar("Browse all", nav::back); LazyColumn(contentPadding = PaddingValues(top = Space.sm, bottom = Space.lg)) { categoryGrid(categories, nav) } }
}

enum class SearchFilter(val label: String) { ALL("All"), VIDEOS("Videos"), TRACKS("Tracks"), ARTISTS("Artists"), ALBUMS("Albums"), PLAYLISTS("Playlists") }

data class SearchChoice(val type: AudioType = AudioType.ALL, val language: ContentLanguage? = null, val provider: String? = null)

sealed interface SearchUi {
    data object Idle : SearchUi
    data class Suggestions(val query: String, val results: SearchResults) : SearchUi
    data object Loading : SearchUi
    data class Results(val query: String, val results: SearchResults, val playlists: List<Playlist>, val failures: List<ProviderFailure> = emptyList(), val more: Boolean = false, val loadingMore: Boolean = false) : SearchUi
    data class Empty(val query: String) : SearchUi
    data class Failed(val message: String) : SearchUi
}

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(private val catalog: CatalogRepository, private val library: LibraryRepository, private val playlists: PlaylistRepository, private val player: PlayerController, private val videos: VideoRepository, private val saved: androidx.lifecycle.SavedStateHandle) : ViewModel() {
    val query = MutableStateFlow("")
    val starting = MutableStateFlow(false)
    private val mutable = MutableStateFlow<SearchUi>(SearchUi.Idle)
    val ui = mutable.asStateFlow()
    val playing = player.state.map { it.current?.id }.distinctUntilChanged().stateIn(this, null)
    private var job: Job? = null
    private var submitted: String? = null
    /** Null when this search doesn't include YouTube. */
    val found = MutableStateFlow<HomeSection?>(null)
    val region get() = videos.region
    private var videoJob: Job? = null
    private var running: List<String?> = emptyList()
    private var page = 0
    val choice = MutableStateFlow(SearchChoice(AudioType.entries.getOrElse(saved["type"] ?: 0) { AudioType.ALL }, saved.get<String>("language")?.let { l -> ContentLanguage.entries.firstOrNull { it.name == l } }, saved["provider"]))
    val sources = combine(catalog.sources, videos.access) { l, v -> l.filter { it.enabled }.map { it.info.id to it.info.name } + if (v == VideoAccess.ON) listOf(YOUTUBE to "YouTube") else emptyList() }.stateIn(this, emptyList())

    init {
        viewModelScope.launch { videos.access.distinctUntilChanged().collect { if (it != VideoAccess.ON) { videoJob?.cancel(); found.value = null } } }
        // Android may have ended the app in the background meanwhile.
        saved.get<String>("submitted")?.let(::submit)
        viewModelScope.launch {
            query.debounce(200).map { it.trim() }.distinctUntilChanged().collectLatest { q ->
                if (q == submitted) return@collectLatest
                mutable.value = if (q.isEmpty()) SearchUi.Idle else SearchUi.Suggestions(q, catalog.suggestions(q))
            }
        }
    }

    fun type(text: String) { if (text.trim() != submitted) { submitted = null; saved["submitted"] = null; job?.cancel(); videoJob?.cancel(); found.value = null }; query.value = text }

    fun submit(text: String = query.value) {
        val q = text.trim()
        if (q.isEmpty()) return
        submitted = q; query.value = q; saved["submitted"] = q
        job?.cancel()
        searchVideos(q)
        job = viewModelScope.launch {
            mutable.value = SearchUi.Loading
            library.addSearch(q)
            page = 0
            val lists = playlists.playlists().first().filter { SearchText.fold(q) in SearchText.key(it.name) }
            val o = ask(q)
            mutable.value = when {
                !o.results.isEmpty || lists.isNotEmpty() -> SearchUi.Results(q, o.results, lists, o.failures, o.hasMore)
                o.failures.isNotEmpty() -> SearchUi.Failed(o.failures.joinToString("\n") { "${it.name}: ${it.message}" })
                else -> SearchUi.Empty(q)
            }
        }
    }

    /** Runs beside the audio sources and only for submitted words: the daily number of searches is small. */
    private fun searchVideos(q: String, page: String? = null) {
        val c = choice.value
        val code = when (c.language) { ContentLanguage.HINDI -> "hi"; ContentLanguage.ENGLISH -> "en"; else -> null }
        val included = c.type != AudioType.SPOKEN && c.type != AudioType.RADIO && (c.provider == null || c.provider == YOUTUBE)
        // The same search is already on its way. Starting it again would cost another of the few searches per day.
        if (included && videoJob?.isActive == true && running == listOf(q, code, page)) return
        videoJob?.cancel(); running = listOf(q, code, page)
        videoJob = viewModelScope.launch {
            if (!included || videos.access.first() != VideoAccess.ON) { found.value = null; return@launch }
            val before = found.value.takeIf { page != null }
            found.value = before?.copy(loadingMore = true, problem = null) ?: HomeSection(HomeSectionType.DISCOVERY, loading = true)
            found.value = videos.search(q, page, code).fold(
                { p -> HomeSection(HomeSectionType.DISCOVERY, (before?.videos.orEmpty() + p.videos).distinctBy { it.id }, next = p.next, stale = p.stale) },
                { e -> (before ?: HomeSection(HomeSectionType.DISCOVERY)).copy(loading = false, loadingMore = false, problem = (e as? VideoException)?.problem ?: VideoProblem.UNEXPECTED) },
            )
        }
    }
    fun moreVideos() { val f = found.value ?: return; val q = submitted ?: return; if (f.next != null && !f.loadingMore) searchVideos(q, f.next) }
    fun retryVideos() { submitted?.let { searchVideos(it, found.value?.takeIf { f -> f.videos.isNotEmpty() }?.next) } }

    private suspend fun ask(q: String) = choice.value.let { c -> catalog.search(SearchRequest(q, c.type, c.language, page), c.provider) }
    fun choose(c: SearchChoice) { choice.value = c; saved["type"] = c.type.ordinal; saved["language"] = c.language?.name; saved["provider"] = c.provider; if (submitted != null) submit() }
    fun more() {
        val r = mutable.value as? SearchUi.Results ?: return
        if (!r.more || r.loadingMore) return
        mutable.value = r.copy(loadingMore = true)
        job = viewModelScope.launch {
            page++
            val o = ask(r.query)
            val nothing = o.results.isEmpty && o.failures.isNotEmpty()
            if (nothing) page--
            mutable.value = r.copy(failures = o.failures, results = SearchResults((r.results.tracks + o.results.tracks).distinctBy { it.id }, (r.results.series + o.results.series).distinctBy { it.id }, r.results.artists), more = o.hasMore || nothing, loadingMore = false)
        }
    }
    fun play(tracks: List<AudioTrack>, t: AudioTrack) = player.play(tracks, tracks.indexOf(t), "Search results")
    fun playSeries(s: AudioSeries, onFailure: () -> Unit) { viewModelScope.launch {
        starting.value = true
        catalog.ensureTracks(s.id)
        val tracks = catalog.tracks(s.id).first()
        starting.value = false
        if (tracks.any { it.available }) player.play(tracks, 0, s.title) else onFailure()
    } }
}

@Composable
fun SearchScreen(initial: String, vm: SearchViewModel = hiltViewModel()) {
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var started by rememberSaveable { mutableStateOf(false) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    fun submit(text: String) { field = TextFieldValue(text, TextRange(text.length)); vm.submit(text); focusManager.clearFocus() }
    LaunchedEffect(Unit) { if (!started) { started = true; if (initial.isNotEmpty()) vm.submit(initial) else focus.requestFocus() } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(c.elevated).padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_arrow_back, "Back", nav::back)
            Box(Modifier.weight(1f).padding(horizontal = Space.sm), Alignment.CenterStart) {
                if (field.text.isEmpty()) SText("What do you want to listen to?", color = c.textSecondary, maxLines = 1)
                BasicTextField(
                    field, { field = it; vm.type(it.text) }, Modifier.fillMaxWidth().focusRequester(focus).testTag("search_field").semantics { contentDescription = "Search" }, singleLine = true,
                    textStyle = Type.body.copy(color = c.textPrimary), cursorBrush = SolidColor(c.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit(field.text) }),
                )
            }
            if (field.text.isNotEmpty()) IconBtn(R.drawable.ic_close, "Clear", { field = TextFieldValue(""); vm.type(""); focus.requestFocus() }, size = 20.dp, tint = c.textSecondary)
        }
        if (ui !is SearchUi.Idle && ui !is SearchUi.Suggestions) Choices(vm)
        SearchBody(ui, vm, ::submit, { field = TextFieldValue(it, TextRange(it.length)); vm.type(it) })
    }
}

@Composable
private fun Choices(vm: SearchViewModel) {
    val choice by vm.choice.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md), Arrangement.spacedBy(Space.sm)) {
        ChoiceChip("Type", AudioType.entries.map { it to it.label }, choice.type, AudioType.ALL) { vm.choose(choice.copy(type = it)) }
        ChoiceChip("Language", listOf<Pair<ContentLanguage?, String>>(null to "All languages", ContentLanguage.HINDI to "Hindi", ContentLanguage.ENGLISH to "English"), choice.language, null) { vm.choose(choice.copy(language = it)) }
        if (sources.size > 1) ChoiceChip("Source", listOf<Pair<String?, String>>(null to "All sources") + sources, choice.provider, null) { vm.choose(choice.copy(provider = it)) }
    }
}

@Composable
private fun SearchBody(ui: SearchUi, vm: SearchViewModel, submit: (String) -> Unit, fill: (String) -> Unit) {
    val nav = LocalNavigator.current
    val found by vm.found.collectAsStateWithLifecycle()
    val typed by vm.query.collectAsStateWithLifecycle()
    // Videos were found, or are still being searched, although the audio sources have nothing.
    val query = (ui as? SearchUi.Empty)?.query ?: typed
    val f = found
    if ((ui is SearchUi.Empty || ui is SearchUi.Failed) && f != null && (f.loading || f.videos.isNotEmpty() || f.problem != null)) { Results(SearchUi.Results(query, SearchResults(emptyList(), emptyList(), emptyList()), emptyList()), vm, f, (ui as? SearchUi.Failed)?.message ?: "Nothing found in your audio sources.", ui is SearchUi.Failed); return }
    when (ui) {
        SearchUi.Idle -> MessageState("Find your sound", "Search for titles and people in Hindi, English or transliterated spelling.")
        SearchUi.Loading -> Column(Modifier.padding(top = Space.md)) { ListSkeleton() }
        is SearchUi.Empty -> MessageState("Couldn't find \"${ui.query}\"", "Try searching again using a different spelling, Hindi script, or browse all categories.", action = "Browse categories", style = PillStyle.WHITE, onAction = { nav.go(Route.BrowseAll) })
        is SearchUi.Failed -> MessageState("Search failed", ui.message, icon = R.drawable.ic_wifi_off, action = "Try Again", onAction = { vm.submit() })
        is SearchUi.Suggestions -> Suggestions(ui, vm, submit, fill)
        is SearchUi.Results -> Results(ui, vm, found)
    }
}

private fun AudioSeries.describe(source: String?) = listOfNotNull(kind.label, artistName, size(), source).joinToString(" · ")

@Composable
private fun Suggestions(ui: SearchUi.Suggestions, vm: SearchViewModel, submit: (String) -> Unit, fill: (String) -> Unit) {
    val names = LocalProviders.current
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    LazyColumn(contentPadding = PaddingValues(vertical = Space.sm)) {
        item { SText("English, Hindi & transliterated matches", Modifier.padding(horizontal = Space.md, vertical = Space.sm), Type.label, c.textSecondary) }
        val phrases = (listOf(ui.query to R.drawable.ic_search) + ui.results.series.take(3).flatMap { s -> listOfNotNull(s.altTitle.lowercase().takeIf { it.isNotEmpty() }?.let { it to R.drawable.ic_search }, s.title to if (SearchText.hasDevanagari(s.title)) R.drawable.ic_translate else R.drawable.ic_search) }).distinctBy { it.first.lowercase() }.take(5)
        items(phrases, { "p-" + it.first }) { (text, icon) ->
            Row(Modifier.fillMaxWidth().clickable { submit(text) }.padding(start = Space.md, end = Space.xs, top = Space.xs, bottom = Space.xs), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(c.elevated, CircleShape), Alignment.Center) { SIcon(icon, null, size = 20.dp, tint = c.textSecondary) }
                SText(text, Modifier.weight(1f), maxLines = 1, bold = ui.query)
                IconBtn(R.drawable.ic_north_west, "Use $text", { fill(text) }, size = 20.dp, tint = c.textSecondary)
            }
        }
        items(ui.results.series, { "s-" + it.id }) { s -> LibraryRow(s.altTitle.ifEmpty { s.title }, s.describe(names[s.providerId]?.name), { vm.run { nav.go(Route.Series(s.id)) } }, artworkUrl = s.artworkUrl, size = 48.dp) { Chevron() } }
        items(ui.results.tracks, { "t-" + it.id }) { t -> TrackRow(t, { vm.play(ui.results.tracks, t) }, subtitle = listOfNotNull(t.subtitle(), names[t.providerId]?.name).joinToString(" · ")) }
        items(ui.results.artists, { "a-" + it.id }) { a -> LibraryRow(a.name, a.role, { nav.go(Route.Artist(a.id)) }, artworkUrl = a.imageUrl, round = true, size = 48.dp) }
    }
}

/** The labelled groups of the results. */
private val groups = listOf(AudioType.MUSIC to "Licensed music", AudioType.SPOKEN to "Podcasts & spoken word", AudioType.RADIO to "Online radio")
private fun AudioTrack.type() = when (kind) { TrackKind.RADIO -> AudioType.RADIO; TrackKind.DISCOURSE -> AudioType.SPOKEN; else -> AudioType.MUSIC }
private fun AudioSeries.type() = when (kind) { SeriesKind.STATION -> AudioType.RADIO; SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST -> AudioType.SPOKEN; else -> AudioType.MUSIC }

@Composable
private fun Results(ui: SearchUi.Results, vm: SearchViewModel, videos: HomeSection?, note: String? = null, failed: Boolean = false) {
    val names = LocalProviders.current
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val playing by vm.playing.collectAsStateWithLifecycle()
    val starting by vm.starting.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    if (videos == null && filter == SearchFilter.VIDEOS) filter = SearchFilter.ALL
    val r = ui.results
    val top = r.series.firstOrNull()
    fun source(id: String) = names[id]?.name
    LazyColumn(Modifier.testTag("search_results"), contentPadding = PaddingValues(bottom = Space.lg)) {
        item { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md, vertical = Space.xs), Arrangement.spacedBy(Space.sm)) { SearchFilter.entries.filter { it != SearchFilter.VIDEOS || videos != null }.forEach { f -> Chip(f.label, f == filter, { filter = f }) } } }
        if (ui.failures.isNotEmpty()) item { SText("Not searched: " + ui.failures.joinToString { "${it.name} (${it.message.lowercase()})" }, Modifier.padding(horizontal = Space.md, vertical = Space.xs), Type.label, c.textSecondary) }

        // YouTube keeps to its own section; its results are never mixed with those of other sources.
        if (videos != null && (filter == SearchFilter.ALL || filter == SearchFilter.VIDEOS)) {
            item(key = "youtube") { YouTubeTitle("YouTube videos", Modifier.padding(vertical = Space.sm), if (filter == SearchFilter.ALL && videos.videos.isNotEmpty()) "See all" else null) { filter = SearchFilter.VIDEOS } }
            when {
                videos.loading -> item(key = "youtube-loading") { VideoShelfSkeleton() }
                videos.videos.isEmpty() && videos.problem != null -> item(key = "youtube-problem") { ShelfProblem(videos.problem!!, vm::retryVideos) }
                videos.videos.isEmpty() && videos.next != null -> item(key = "youtube-more") { Box(Modifier.fillMaxWidth(), Alignment.Center) { Pill(if (videos.loadingMore) "Loading…" else "Show more", vm::moreVideos, style = PillStyle.ELEVATED, enabled = !videos.loadingMore) } }
                videos.videos.isEmpty() -> item(key = "youtube-none") { SText("No music videos match \"${ui.query}\"", Modifier.padding(horizontal = Space.md), Type.label, c.textSecondary) }
                filter == SearchFilter.ALL -> item(key = "youtube-shelf") { LazyRow(contentPadding = PaddingValues(horizontal = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.s12)) { items(videos.videos, { it.id }) { v -> VideoCard(v, { nav.go(Route.Video(v.id)) }) } } }
                else -> {
                    items(videos.videos, { "v-" + it.id }) { v -> VideoRow(v, { nav.go(Route.Video(v.id)) }, vm.region) }
                    if (videos.problem != null) item(key = "youtube-problem") { ShelfProblem(videos.problem!!, vm::retryVideos) }
                    else if (videos.next != null) item(key = "youtube-more") { Box(Modifier.fillMaxWidth().padding(Space.md), Alignment.Center) { Pill(if (videos.loadingMore) "Loading…" else "Show more", vm::moreVideos, style = PillStyle.ELEVATED, enabled = !videos.loadingMore) } }
                }
            }
            if (filter == SearchFilter.ALL) item { Spacer(Modifier.height(Space.lg)) }
        }
        if (note != null && filter == SearchFilter.ALL) item(key = "note") { SText(note, Modifier.padding(horizontal = Space.md), Type.label, c.textSecondary); if (failed) TextAction("Try Again", { vm.submit() }, Modifier.padding(horizontal = Space.sm), c.primary) }

        if (filter == SearchFilter.ALL && top != null) item {
            SectionTitle("Top result", Modifier.padding(bottom = Space.sm), Type.titleMd.copy(fontWeight = FontWeight.Bold))
            Row(Modifier.padding(horizontal = Space.md).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.surface).clickable { nav.go(Route.Series(top.id)) }.padding(Space.s12), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
                Artwork(top.artworkUrl, Modifier.size(64.dp))
                Column(Modifier.weight(1f)) { SText(top.title, style = Type.titleLg, maxLines = 1); SText(top.describe(source(top.providerId)), style = Type.label, color = c.textSecondary, maxLines = 1) }
                if (starting) androidx.compose.material3.CircularProgressIndicator(Modifier.size(44.dp).semantics { contentDescription = "Loading" }, c.primary) else PlayFab(false, { vm.playSeries(top) { nav.message("This can't be played right now") } }, size = 44.dp)
            }
            Spacer(Modifier.height(Space.s12))
        }
        fun tracks(l: List<AudioTrack>) = items(l, { "t-" + it.id }) { t -> TrackRow(t, { vm.play(r.tracks, t) }, active = t.id == playing, subtitle = listOfNotNull(t.subtitle(), source(t.providerId)).joinToString(" · ")) }
        fun series(l: List<AudioSeries>) = items(l, { "s-" + it.id }) { s -> LibraryRow(if (s.altTitle.isEmpty()) s.title else "${s.title} (${s.altTitle})", s.describe(source(s.providerId)), { nav.go(Route.Series(s.id)) }, artworkUrl = s.artworkUrl, size = 48.dp) }
        when (filter) {
            SearchFilter.ALL -> {
                val several = r.series.size > 1 || r.tracks.isNotEmpty()
                if (several) groups.forEach { (type, title) ->
                    val t = r.tracks.filter { it.type() == type }; val s = r.series.drop(1).filter { it.type() == type }
                    if (t.isEmpty() && s.isEmpty()) return@forEach
                    item(key = "group-$type") { SectionTitle(title, Modifier.padding(top = Space.sm, bottom = Space.xs), Type.titleMd.copy(fontWeight = FontWeight.Bold)) }
                    tracks(t.take(5)); series(s)
                }
                if (r.tracks.groupBy { it.type() }.values.any { it.size > 5 }) item(key = "all-tracks") { TextAction("See all tracks", { filter = SearchFilter.TRACKS }, Modifier.padding(horizontal = Space.sm), c.primary) }
            }
            SearchFilter.TRACKS -> tracks(r.tracks)
            SearchFilter.ALBUMS -> series(r.series)
            else -> Unit
        }
        if (filter == SearchFilter.ALL || filter == SearchFilter.ARTISTS) items(r.artists, { "a-" + it.id }) { a -> LibraryRow(a.name, "Artist / ${a.role}", { nav.go(Route.Artist(a.id)) }, artworkUrl = a.imageUrl, round = true, size = 48.dp) }
        if (filter == SearchFilter.ALL || filter == SearchFilter.PLAYLISTS) items(ui.playlists, { "p-${it.id}" }) { p -> LibraryRow(p.name, "Playlist · ${count(p.trackCount, "track")}", { nav.go(Route.Playlist(p.id)) }, artworkUrl = p.artworkUrl, size = 48.dp) }
        if (ui.more && filter != SearchFilter.VIDEOS) item(key = "more") { Box(Modifier.fillMaxWidth().padding(Space.md), Alignment.Center) { Pill(if (ui.loadingMore) "Loading…" else "Show more", vm::more, style = PillStyle.ELEVATED, enabled = !ui.loadingMore) } }
        val none = when (filter) { SearchFilter.ALL, SearchFilter.VIDEOS -> false; SearchFilter.TRACKS -> r.tracks.isEmpty(); SearchFilter.ARTISTS -> r.artists.isEmpty(); SearchFilter.ALBUMS -> r.series.isEmpty(); SearchFilter.PLAYLISTS -> ui.playlists.isEmpty() }
        if (none) item { SText("No ${filter.label.lowercase()} match \"${ui.query}\"", Modifier.padding(Space.lg).fillMaxWidth(), color = c.textSecondary, align = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

/** Among the sources to choose from; YouTube is no audio provider. */
private const val YOUTUBE = "youtube"
