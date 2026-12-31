package com.sonivo.feature.browse

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
    val categories = catalog.categories().map { l -> l.filter { it.id !in CategoryIds.SHELVES } }.stateIn(this, emptyList())
    val recent = library.recentSearches().stateIn(this, emptyList())
    fun clear() { lasting.launch { library.clearSearches() } }
}

@Composable
fun SearchLandingScreen(vm: SearchLandingViewModel = hiltViewModel()) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val topics by vm.topics.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val columns = if (largeText()) 1 else 2
    val res = LocalResources.current
    LazyColumn(Modifier.fillMaxSize().testTag("search"), contentPadding = PaddingValues(bottom = Space.xl)) {
        item {
            Row(Modifier.padding(start = Space.page, end = Space.sm, top = Space.sm), verticalAlignment = Alignment.CenterVertically) { SText(stringResource(R.string.search), Modifier.weight(1f).semantics { heading() }, Type.headline); HeaderBadge { nav.go(Route.Settings) } }
            FieldBox(Modifier.padding(horizontal = Space.page, vertical = Space.s12).fillMaxWidth().clip(CircleShape).clickable(role = Role.Button) { nav.go(Route.SearchQuery()) }, icon = R.drawable.ic_search) { SText(stringResource(R.string.songs_artists_videos_podcasts), color = c.textSecondary, maxLines = 1) }
        }
        if (recent.isNotEmpty()) {
            item(key = "recent") { SectionTitle(stringResource(R.string.recent_searches), Modifier.padding(top = Space.s12), action = stringResource(R.string.clear), onAction = vm::clear) }
            items(recent.take(4), { "r-$it" }) { q -> RecentRow(q, { nav.go(Route.SearchQuery(q)) }) }
        }
        if (topics.isNotEmpty()) {
            item(key = "languages") { SectionTitle(stringResource(R.string.music_videos_by_language), Modifier.padding(top = Space.xl)) }
            items(LanguageFilter.entries.chunked(columns), { "l-" + it.first().name }) { row ->
                Row(Modifier.padding(horizontal = Space.page), Arrangement.spacedBy(Space.page)) {
                    row.forEach { l -> Column(Modifier.weight(1f).clickable(role = Role.Button) { HomeSectionType.of(l).let { nav.go(Route.Videos(res.getString(it.title), section = it.name)) } }) { Box(Modifier.heightIn(min = Sizing.field), Alignment.CenterStart) { SText(stringResource(l.label), style = Type.section, maxLines = 1) }; Hairline() } }
                    if (row.size < columns) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (categories.isNotEmpty()) { item(key = "browse") { SectionTitle(stringResource(R.string.categories), Modifier.padding(top = Space.xl, bottom = Space.s12), action = stringResource(R.string.all)) { nav.go(Route.BrowseAll) } }; categoryGrid(categories.take(8), nav, columns) }
        if (topics.isNotEmpty()) { item(key = "genres") { SectionTitle(stringResource(R.string.genres), Modifier.padding(top = Space.xl, bottom = Space.s12)) }; tiles(topics.map { it.title to { nav.go(Route.Videos(it.title, it.query)) } }, columns) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.categoryGrid(categories: List<AudioCategory>, nav: Navigator, columns: Int) = items(categories.withIndex().chunked(columns), { it.first().value.id }) { row ->
    Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.s12), Arrangement.spacedBy(Space.s12)) {
        row.forEach { (i, x) -> CategoryTile(x, { nav.go(Route.Category(x.id)) }, Modifier.weight(1f), i) }
        if (row.size < columns) Spacer(Modifier.weight(1f))
    }
}

@Composable
fun BrowseAllScreen(vm: SearchLandingViewModel = hiltViewModel()) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val columns = if (largeText()) 1 else 2
    Column(Modifier.fillMaxSize()) { TopBar(stringResource(R.string.categories), nav::back); LazyColumn(contentPadding = PaddingValues(bottom = Space.xl)) { categoryGrid(categories, nav, columns) } }
}

enum class SearchFilter(val label: Int) { ALL(R.string.all), MUSIC(R.string.songs), VIDEOS(R.string.videos), ARTISTS(R.string.artists), ALBUMS(R.string.albums), PLAYLISTS(R.string.playlists), PODCASTS(R.string.podcasts), AUDIOBOOKS(R.string.audiobooks), RADIO(R.string.radio) }

data class SearchChoice(val type: AudioType = AudioType.ALL, val language: ContentLanguage? = null, val provider: String? = null)

data class SearchStart(val recent: List<String> = emptyList(), val new: List<AudioSeries> = emptyList(), val categories: List<AudioCategory> = emptyList())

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
    /** What the page offers before anything is typed. */
    val start = combine(library.recentSearches(), catalog.homeShelf(CategoryIds.NEW), catalog.categories()) { recent, new, categories -> SearchStart(recent.take(6), new.take(12), categories.filter { it.id !in CategoryIds.SHELVES }) }.stateIn(this, null)
    fun clearRecent() { lasting.launch { library.clearSearches() } }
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
        if (submitted != q && submitted != null) { filter.value = SearchFilter.ALL; choice.value = choice.value.copy(type = AudioType.ALL) }
        if (submitted != q) { channels.value = null; lists.value = null }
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
        val code = c.language?.code?.takeIf { it.isNotEmpty() }
        val included = c.provider == null || c.provider == YOUTUBE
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
    /** Channels and playlists of YouTube. Each costs a search of the day, so they are only fetched on request. */
    val channels = MutableStateFlow<Result<List<VideoChannel>>?>(null)
    val lists = MutableStateFlow<Result<List<VideoPlaylist>>?>(null)
    val fetching = MutableStateFlow(false)
    fun findChannels() { val q = submitted ?: return; viewModelScope.launch { fetching.value = true; channels.value = videos.searchChannels(q); fetching.value = false } }
    fun findPlaylists() { val q = submitted ?: return; viewModelScope.launch { fetching.value = true; lists.value = videos.searchPlaylists(q); fetching.value = false } }
    fun moreVideos() { val f = found.value ?: return; val q = submitted ?: return; if (f.next != null && !f.loadingMore) searchVideos(q, f.next) }
    fun retryVideos() { submitted?.let { searchVideos(it, found.value?.takeIf { f -> f.videos.isNotEmpty() }?.next) } }

    private suspend fun ask(q: String) = choice.value.let { c -> catalog.search(SearchRequest(q, c.type, c.language, page), c.provider) }
    /** What the listener wants to see. Kinds are also told to the sources, so they look further than the first mixed page. */
    val filter = MutableStateFlow(SearchFilter.ALL)
    fun pick(f: SearchFilter) {
        filter.value = f
        val type = when (f) { SearchFilter.MUSIC, SearchFilter.ALBUMS -> AudioType.MUSIC; SearchFilter.PODCASTS, SearchFilter.AUDIOBOOKS -> AudioType.SPOKEN; SearchFilter.RADIO -> AudioType.RADIO; else -> AudioType.ALL }
        if (type != choice.value.type) choose(choice.value.copy(type = type))
    }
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
    fun play(tracks: List<AudioTrack>, t: AudioTrack, context: String) = player.play(tracks, tracks.indexOf(t), context)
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
        Row(Modifier.fillMaxWidth().padding(start = Space.xs, end = Space.page, top = Space.sm, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), nav::back)
            var typing by remember { mutableStateOf(false) }
            FieldBox(Modifier.weight(1f).onFocusChanged { typing = it.hasFocus }, typing, R.drawable.ic_search) {
            Box(Modifier.weight(1f), Alignment.CenterStart) {
                if (field.text.isEmpty()) SText(stringResource(R.string.songs_artists_videos_podcasts), color = c.textSecondary, maxLines = 1)
                BasicTextField(
                    field, { field = it; vm.type(it.text) }, Modifier.fillMaxWidth().focusRequester(focus).testTag("search_field").described(stringResource(R.string.search)), singleLine = true,
                    textStyle = Type.body.copy(color = c.textPrimary), cursorBrush = SolidColor(c.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit(field.text) }),
                )
            }
            if (field.text.isNotEmpty()) IconBtn(R.drawable.ic_close, stringResource(R.string.clear), { field = TextFieldValue(""); vm.type(""); focus.requestFocus() }, size = Sizing.icon, tint = c.textSecondary)
            }
        }
        // Above every answer, also above "nothing found": otherwise a choice that leads nowhere could never be undone.
        if (ui !is SearchUi.Idle && ui !is SearchUi.Suggestions) Filters(vm)
        SearchBody(ui, vm, ::submit, { field = TextFieldValue(it, TextRange(it.length)); vm.type(it) })
    }
}

/** An earlier search: a tap repeats it, the arrow only puts it into the field. */
@Composable
private fun RecentRow(q: String, onClick: () -> Unit, onFill: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().heightIn(min = Sizing.field).clickable(role = Role.Button, onClick = onClick).padding(start = Space.page, end = if (onFill == null) Space.page else Space.xs), Arrangement.spacedBy(Space.gap), Alignment.CenterVertically) {
    SIcon(R.drawable.ic_history, null, size = Sizing.icon, tint = Sonivo.colors.textMuted); SText(q, Modifier.weight(1f), maxLines = 1)
    if (onFill != null) IconBtn(R.drawable.ic_north_west, stringResource(R.string.use, q), onFill, size = Sizing.icon, tint = Sonivo.colors.textSecondary)
}

/** Everything starts at the top, because the keyboard covers the lower half. */
@Composable
internal fun StartPage(s: SearchStart, submit: (String) -> Unit, fill: (String) -> Unit, onClear: () -> Unit) {
    val nav = LocalNavigator.current
    LazyColumn(Modifier.fillMaxSize().testTag("search_start"), contentPadding = PaddingValues(bottom = Space.xl)) {
        if (s.recent.isEmpty()) item(key = "hint") { SText(stringResource(R.string.search_for_titles_and_people_in_hindi), Modifier.padding(horizontal = Space.page).padding(top = Space.sm), Type.label, Sonivo.colors.textSecondary) }
        else {
            item(key = "recent") { SectionTitle(stringResource(R.string.recent_searches), Modifier.padding(top = Space.s12), action = stringResource(R.string.clear), onAction = onClear) }
            items(s.recent, { "r-$it" }) { q -> RecentRow(q, { submit(q) }, { fill(q) }) }
        }
        if (s.categories.isNotEmpty()) item(key = "categories") {
            SectionTitle(stringResource(R.string.categories), Modifier.padding(top = if (s.recent.isEmpty()) Space.lg else Space.xl, bottom = Space.xs), action = stringResource(R.string.all)) { nav.go(Route.BrowseAll) }
            ChipRow { s.categories.take(12).forEach { c -> Chip(c.title, false) { nav.go(Route.Category(c.id)) } } }
        }
        shelf(R.string.new_releases, s.new, nav)
    }
}

@Composable
private fun Filters(vm: SearchViewModel) {
    val filter by vm.filter.collectAsStateWithLifecycle()
    val videos by vm.found.collectAsStateWithLifecycle()
    LaunchedEffect(videos == null) { if (videos == null && filter == SearchFilter.VIDEOS) vm.pick(SearchFilter.ALL) }
    ChipRow { SearchFilter.entries.filter { it != SearchFilter.VIDEOS || videos != null }.forEach { f -> Chip(stringResource(f.label), f == filter, { vm.pick(f) }) } }
    if (filter != SearchFilter.VIDEOS && filter != SearchFilter.ARTISTS && filter != SearchFilter.PLAYLISTS) Choices(vm)
}

@Composable
private fun Choices(vm: SearchViewModel) {
    val choice by vm.choice.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    ChipRow {
        ChoiceChip(stringResource(R.string.language), listOf<Pair<ContentLanguage?, String>>(null to stringResource(R.string.all_languages)) + LanguageFilter.entries.mapNotNull { l -> l.audio?.let { it to stringResource(l.label) } }, choice.language, null) { vm.choose(choice.copy(language = it)) }
        if (sources.size > 1) ChoiceChip(stringResource(R.string.source_2), listOf<Pair<String?, String>>(null to stringResource(R.string.all_sources)) + sources, choice.provider, null) { vm.choose(choice.copy(provider = it)) }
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
    if ((ui is SearchUi.Empty || ui is SearchUi.Failed) && f != null && (f.loading || f.videos.isNotEmpty() || f.problem != null)) { Results(SearchUi.Results(query, SearchResults(emptyList(), emptyList(), emptyList()), emptyList()), vm, f, (ui as? SearchUi.Failed)?.message ?: stringResource(R.string.nothing_found_in_your_audio_sources), ui is SearchUi.Failed); return }
    when (ui) {
        SearchUi.Idle -> { val start by vm.start.collectAsStateWithLifecycle(); start?.let { StartPage(it, submit, fill, vm::clearRecent) } }
        SearchUi.Loading -> Column(Modifier.padding(top = Space.md)) { ListSkeleton() }
        is SearchUi.Empty -> MessageState(stringResource(R.string.couldnt_find, ui.query), stringResource(R.string.try_another_spelling_or_hindi_script_or), action = stringResource(R.string.browse_categories), style = PillStyle.PRIMARY, onAction = { nav.go(Route.BrowseAll) })
        is SearchUi.Failed -> MessageState(stringResource(R.string.couldnt_search), ui.message, icon = R.drawable.ic_wifi_off, action = stringResource(R.string.try_again), onAction = { vm.submit() })
        is SearchUi.Suggestions -> Suggestions(ui, vm, submit, fill)
        is SearchUi.Results -> Results(ui, vm, found)
    }
}

@Composable
private fun AudioSeries.describe(source: String?) = listOfNotNull(stringResource(kind.label), artistName, size(), source).joinToString(" · ")

@Composable
private fun Suggestions(ui: SearchUi.Suggestions, vm: SearchViewModel, submit: (String) -> Unit, fill: (String) -> Unit) {
    val names = LocalProviders.current
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val context = stringResource(R.string.search_results)
    val res = LocalResources.current
    LazyColumn(contentPadding = PaddingValues(top = Space.sm, bottom = Space.xl)) {
        item { SText(stringResource(R.string.matches_in_english_hindi_and_transliterated_spelling), Modifier.padding(horizontal = Space.page, vertical = Space.sm), Type.label, c.textMuted) }
        val phrases = (listOf(ui.query to R.drawable.ic_search) + ui.results.series.take(3).flatMap { s -> listOfNotNull(s.altTitle.lowercase().takeIf { it.isNotEmpty() }?.let { it to R.drawable.ic_search }, s.title to if (SearchText.hasDevanagari(s.title)) R.drawable.ic_translate else R.drawable.ic_search) }).distinctBy { it.first.lowercase() }.take(5)
        items(phrases, { "p-" + it.first }) { (text, icon) ->
            Row(Modifier.fillMaxWidth().clickable { submit(text) }.padding(start = Space.page, end = Space.xs), Arrangement.spacedBy(Space.gap), Alignment.CenterVertically) {
                SIcon(icon, null, size = Sizing.icon, tint = c.textMuted)
                SText(text, Modifier.weight(1f), maxLines = 1, bold = ui.query)
                IconBtn(R.drawable.ic_north_west, stringResource(R.string.use, text), { fill(text) }, size = Sizing.icon, tint = c.textSecondary)
            }
        }
        items(ui.results.series, { "s-" + it.id }) { s -> LibraryRow(s.altTitle.ifEmpty { s.title }, s.describe(names[s.providerId]?.name), { vm.run { nav.go(Route.Series(s.id)) } }, cover = { SeriesThumb(s, 48.dp) }) }
        items(ui.results.tracks, { "t-" + it.id }) { t -> TrackRow(t, { vm.play(ui.results.tracks, t, context) }, subtitle = listOfNotNull(t.subtitle(), names[t.providerId]?.name).joinToString(" · ")) }
        items(ui.results.artists, { "a-" + it.id }) { a -> LibraryRow(a.name, a.role, { nav.go(Route.Artist(a.id)) }, artworkUrl = a.imageUrl, round = true, size = 48.dp) }
    }
}

@Composable
private fun Results(ui: SearchUi.Results, vm: SearchViewModel, videos: HomeSection?, note: String? = null, failed: Boolean = false) {
    val names = LocalProviders.current
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val context = stringResource(R.string.search_results)
    val res = LocalResources.current
    val playing by vm.playing.collectAsStateWithLifecycle()
    val starting by vm.starting.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val channels by vm.channels.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val fetching by vm.fetching.collectAsStateWithLifecycle()
    val all = filter == SearchFilter.ALL
    val r = ui.results
    val top = r.series.firstOrNull()
    fun source(id: String) = names[id]?.name
    val books = r.series.filter { it.kind == SeriesKind.AUDIOBOOK }.map { it.id }.toSet()
    fun isBook(t: AudioTrack) = t.kind == TrackKind.DISCOURSE && (t.seriesId in books || t.providerId == "archive")
    fun kindOf(t: AudioTrack) = when { t.kind == TrackKind.RADIO -> SearchFilter.RADIO; isBook(t) -> SearchFilter.AUDIOBOOKS; t.kind == TrackKind.DISCOURSE -> SearchFilter.PODCASTS; else -> SearchFilter.MUSIC }
    fun kindOf(s: AudioSeries) = when (s.kind) { SeriesKind.STATION -> SearchFilter.RADIO; SeriesKind.AUDIOBOOK -> SearchFilter.AUDIOBOOKS; SeriesKind.PODCAST, SeriesKind.SERIES -> SearchFilter.PODCASTS; SeriesKind.SINGLE -> SearchFilter.MUSIC; else -> SearchFilter.ALBUMS }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.testTag("search_results"), contentPadding = PaddingValues(bottom = Space.xl)) {
            fun tracks(l: List<AudioTrack>) = items(l, { "t-" + it.id }) { t -> TrackRow(t, { vm.play(r.tracks, t, context) }, active = t.id == playing, subtitle = listOfNotNull(t.subtitle(), source(t.providerId)).joinToString(" · ")) }
            fun series(l: List<AudioSeries>) = items(l, { "s-" + it.id }) { s -> LibraryRow(if (s.altTitle.isEmpty()) s.title else "${s.title} (${s.altTitle})", s.describe(source(s.providerId)), { nav.go(Route.Series(s.id)) }, cover = { SeriesThumb(s, 48.dp) }) }

            if (all && top != null) item(key = "top") {
                SectionTitle(stringResource(R.string.top_result), Modifier.padding(top = Space.s12, bottom = Space.s12))
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { nav.go(Route.Series(top.id)) }.padding(horizontal = Space.page), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
                    SeriesCover(top, Modifier.width(if (top.kind == SeriesKind.AUDIOBOOK) 88.dp else 112.dp))
                    Column(Modifier.weight(1f)) {
                        SText(top.title, style = Type.section, maxLines = 2); SText(top.describe(source(top.providerId)), Modifier.padding(top = Space.line, bottom = Space.sm), Type.label, c.textSecondary, maxLines = 2)
                        if (starting) androidx.compose.material3.CircularProgressIndicator(Modifier.size(Space.touch).described(stringResource(R.string.loading)), c.primary) else PlayFab(false, { vm.playSeries(top) { nav.message(res.getString(R.string.this_cant_be_played_right_now)) } }, size = Space.touch)
                    }
                }
            }
            // YouTube keeps to its own section; its results are never mixed with those of other sources.
            if (videos != null && (all || filter == SearchFilter.VIDEOS)) {
                item(key = "youtube") { YouTubeTitle(stringResource(R.string.videos), Modifier.padding(top = if (all && top != null) Space.xl else Space.s12, bottom = Space.s12), if (all && videos.videos.isNotEmpty()) stringResource(R.string.all) else null) { vm.pick(SearchFilter.VIDEOS) } }
                when {
                    videos.loading -> item(key = "youtube-loading") { VideoShelfSkeleton() }
                    videos.videos.isEmpty() && videos.problem != null -> item(key = "youtube-problem") { ShelfProblem(videos.problem!!, vm::retryVideos) }
                    videos.videos.isEmpty() && videos.next != null -> item(key = "youtube-more") { Pill(if (videos.loadingMore) stringResource(R.string.loading_2) else stringResource(R.string.show_more), vm::moreVideos, Modifier.padding(horizontal = Space.page), PillStyle.OUTLINE, !videos.loadingMore) }
                    videos.videos.isEmpty() -> item(key = "youtube-none") { SText(stringResource(R.string.no_music_videos_match, ui.query), Modifier.padding(horizontal = Space.page), Type.label, c.textSecondary) }
                    all -> item(key = "youtube-shelf") { LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.gap)) { items(videos.videos, { it.id }) { v -> VideoCard(v, { nav.go(Route.Video(v.id)) }) } } }
                    else -> {
                        items(videos.videos, { "v-" + it.id }) { v -> VideoRow(v, { nav.go(Route.Video(v.id)) }, vm.region) }
                        if (videos.problem != null) item(key = "youtube-problem") { ShelfProblem(videos.problem!!, vm::retryVideos) }
                        else if (videos.next != null) item(key = "youtube-more") { Pill(if (videos.loadingMore) stringResource(R.string.loading_2) else stringResource(R.string.show_more), vm::moreVideos, Modifier.padding(horizontal = Space.page, vertical = Space.md), PillStyle.OUTLINE, !videos.loadingMore) }
                    }
                }
            }
            if (note != null && all) item(key = "note") { Notice(note, "", modifier = Modifier.padding(top = Space.lg), action = if (failed) stringResource(R.string.try_again) else null) { vm.submit() } }

            val groups = listOf(SearchFilter.MUSIC to R.string.songs, SearchFilter.ALBUMS to R.string.albums, SearchFilter.PODCASTS to R.string.podcasts_and_spoken_word, SearchFilter.AUDIOBOOKS to R.string.audiobooks, SearchFilter.RADIO to R.string.radio)
            val noSongs = r.tracks.none { kindOf(it) == SearchFilter.MUSIC } && r.series.none { kindOf(it) == SearchFilter.MUSIC }
            groups.forEach { (kind, title) ->
                // Some sources only find whole albums. Under "Songs" they are better than nothing.
                if (!all && filter != kind && !(kind == SearchFilter.ALBUMS && filter == SearchFilter.MUSIC && noSongs)) return@forEach
                val t = r.tracks.filter { kindOf(it) == kind }; val s = (if (all) r.series.drop(1) else r.series).filter { kindOf(it) == kind }
                if (t.isEmpty() && s.isEmpty()) return@forEach
                val cut = all && t.size + s.size > 5
                item(key = "group-$kind") { SectionTitle(stringResource(title), Modifier.padding(top = Space.xl, bottom = Space.xs), action = if (cut) stringResource(R.string.all) else null) { vm.pick(kind) } }
                series(if (all) s.take(3) else s); tracks(if (all) t.take(4) else t)
            }
            if ((all || filter == SearchFilter.ARTISTS) && r.artists.isNotEmpty()) { item(key = "artists") { SectionTitle(stringResource(R.string.artists), Modifier.padding(top = Space.xl, bottom = Space.xs)) }; items(r.artists, { "a-" + it.id }) { a -> LibraryRow(a.name, a.role, { nav.go(Route.Artist(a.id)) }, artworkUrl = a.imageUrl, round = true) } }
            if ((all || filter == SearchFilter.PLAYLISTS) && ui.playlists.isNotEmpty()) { item(key = "playlists") { SectionTitle(stringResource(R.string.your_playlists), Modifier.padding(top = Space.xl, bottom = Space.xs)) }; items(ui.playlists, { "p-${it.id}" }) { p -> LibraryRow(p.name, stringResource(R.string.playlist, count(R.plurals.tracks, p.trackCount)), { nav.go(Route.Playlist(p.id)) }, cover = { Stack(Modifier.size(48.dp)) { Artwork(p.artworkUrl, Modifier.matchParentSize(), name = p.name) } }) } }
            if (videos != null && filter == SearchFilter.ARTISTS) onRequest("channels", R.string.channels, R.string.search_youtube_for_channels, channels, fetching, vm::findChannels) { x -> LibraryRow(x.title, stringResource(R.string.youtube_channel), { nav.go(Route.Channel(x.id)) }, cover = { Artwork(x.thumbnailUrl, Modifier.size(56.dp), CircleShape, name = x.title) }) }
            if (videos != null && filter == SearchFilter.PLAYLISTS) onRequest("yt-lists", R.string.youtube_playlists, R.string.search_youtube_for_playlists, lists, fetching, vm::findPlaylists) { x -> LibraryRow(x.title, listOf(x.channelTitle, count(R.plurals.videos, x.size)).filter { it.isNotBlank() }.joinToString(" · "), { nav.go(Route.VideoPlaylist(x.id, x.title)) }, cover = { Stack(Modifier.size(80.dp, 48.dp)) { Artwork(x.thumbnailUrl, Modifier.matchParentSize(), VideoShape, name = x.title) } }) }

            val nothing = when (filter) { SearchFilter.ALL, SearchFilter.VIDEOS -> false; SearchFilter.ARTISTS -> r.artists.isEmpty() && channels == null; SearchFilter.PLAYLISTS -> ui.playlists.isEmpty() && lists == null; SearchFilter.MUSIC -> noSongs && r.series.none { kindOf(it) == SearchFilter.ALBUMS }; else -> r.tracks.none { kindOf(it) == filter } && r.series.none { kindOf(it) == filter } }
            if (nothing && !(ui.more && filter != SearchFilter.ARTISTS && filter != SearchFilter.PLAYLISTS)) item(key = "none") { SText(stringResource(R.string.no_match_in_your_sources, stringResource(filter.label).lowercase(), ui.query), Modifier.padding(horizontal = Space.page, vertical = Space.md), color = c.textSecondary) }
            if (ui.failures.isNotEmpty()) item(key = "failures") { Notice(stringResource(R.string.didnt_answer, ui.failures.joinToString { it.name }), stringResource(R.string.the_other_sources_did), modifier = Modifier.padding(top = Space.lg), action = stringResource(R.string.try_again)) { vm.submit() } }
            if (ui.more && filter != SearchFilter.VIDEOS && filter != SearchFilter.ARTISTS && filter != SearchFilter.PLAYLISTS) item(key = "more") { Pill(if (ui.loadingMore) stringResource(R.string.loading_2) else stringResource(R.string.show_more), vm::more, Modifier.padding(horizontal = Space.page, vertical = Space.lg), PillStyle.OUTLINE, !ui.loadingMore) }
        }
    }
}

/** Results of YouTube that the listener asks for with a button, because each costs one of the few searches per day. */
private fun <T> androidx.compose.foundation.lazy.LazyListScope.onRequest(key: String, title: Int, ask: Int, found: Result<List<T>>?, busy: Boolean, onAsk: () -> Unit, row: @Composable (T) -> Unit) {
    val list = found?.getOrNull()
    if (list == null) {
        if (found != null) item(key = "$key-problem") { ShelfProblem((found.exceptionOrNull() as? VideoException)?.problem ?: VideoProblem.UNEXPECTED, onAsk) }
        else item(key = "$key-ask") { Pill(if (busy) stringResource(R.string.searching) else stringResource(ask), onAsk, Modifier.padding(horizontal = Space.page, vertical = Space.md), PillStyle.OUTLINE, !busy) }
        return
    }
    item(key = key) { YouTubeTitle(stringResource(title), Modifier.padding(top = Space.lg, bottom = Space.xs)) }
    if (list.isEmpty()) item(key = "$key-none") { SText(stringResource(R.string.nothing_found_on_youtube), Modifier.padding(horizontal = Space.page), Type.label, Sonivo.colors.textSecondary) }
    items(list) { row(it) }
}

/** Among the sources to choose from; YouTube is no audio provider. */
private const val YOUTUBE = "youtube"
