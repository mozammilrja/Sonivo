package com.sonivo.feature.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
class SearchLandingViewModel @Inject constructor(catalog: CatalogRepository, private val library: LibraryRepository) : ViewModel() {
    val categories = catalog.categories().stateIn(this, emptyList())
    val recent = library.recentSearches().stateIn(this, emptyList())
    fun clear() { viewModelScope.launch { library.clearSearches() } }
}

@Composable
fun SearchLandingScreen(vm: SearchLandingViewModel = hiltViewModel()) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 10.dp, end = Space.md, top = Space.sm), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { HeaderBadge { nav.go(Route.Settings) }; SText("Search", style = Type.headlineLg) }
        Row(
            Modifier.padding(horizontal = Space.md, vertical = Space.sm).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(4.dp)).background(if (c.isDark) c.textPrimary else c.surface).clickable { nav.go(Route.SearchQuery()) }.padding(horizontal = Space.md),
            Arrangement.spacedBy(Space.s12), Alignment.CenterVertically,
        ) {
            SIcon(R.drawable.ic_search, null, tint = if (c.isDark) c.deepBg else c.textPrimary)
            SText("What do you want to listen to?", weight = FontWeight.Medium, color = if (c.isDark) c.deepBg else c.textSecondary, maxLines = 1)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.lg)) {
            if (recent.isNotEmpty()) item {
                SectionTitle("Recent searches", style = Type.titleLg, action = "Clear", onAction = vm::clear)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md), Arrangement.spacedBy(Space.sm)) { recent.forEach { q -> Chip(q, false, { nav.go(Route.SearchQuery(q)) }, 36.dp) } }
            }
            item { SectionTitle("Browse all", Modifier.padding(top = Space.sm), Type.titleLg, "See all", { nav.go(Route.BrowseAll) }) }
            categoryGrid(categories, nav)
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

enum class SearchFilter(val label: String) { ALL("All"), TRACKS("Tracks"), ARTISTS("Artists"), ALBUMS("Albums"), PLAYLISTS("Playlists") }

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
class SearchViewModel @Inject constructor(private val catalog: CatalogRepository, private val library: LibraryRepository, private val playlists: PlaylistRepository, private val player: PlayerController, private val saved: androidx.lifecycle.SavedStateHandle) : ViewModel() {
    val query = MutableStateFlow("")
    val starting = MutableStateFlow(false)
    private val mutable = MutableStateFlow<SearchUi>(SearchUi.Idle)
    val ui = mutable.asStateFlow()
    val playing = player.state.map { it.current?.id }.distinctUntilChanged().stateIn(this, null)
    private var job: Job? = null
    private var submitted: String? = null
    private var page = 0
    val choice = MutableStateFlow(SearchChoice(AudioType.entries.getOrElse(saved["type"] ?: 0) { AudioType.ALL }, saved.get<String>("language")?.let { l -> ContentLanguage.entries.firstOrNull { it.name == l } }, saved["provider"]))
    val sources = catalog.sources.map { l -> l.filter { it.enabled }.map { it.info } }.stateIn(this, emptyList())

    init {
        // Android may have ended the app in the background meanwhile.
        saved.get<String>("submitted")?.let(::submit)
        viewModelScope.launch {
            query.debounce(200).map { it.trim() }.distinctUntilChanged().collectLatest { q ->
                if (q == submitted) return@collectLatest
                mutable.value = if (q.isEmpty()) SearchUi.Idle else SearchUi.Suggestions(q, catalog.suggestions(q))
            }
        }
    }

    fun type(text: String) { if (text.trim() != submitted) { submitted = null; saved["submitted"] = null; job?.cancel() }; query.value = text }

    fun submit(text: String = query.value) {
        val q = text.trim()
        if (q.isEmpty()) return
        submitted = q; query.value = q; saved["submitted"] = q
        job?.cancel()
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
        if (sources.size > 1) ChoiceChip("Source", listOf<Pair<String?, String>>(null to "All sources") + sources.map { it.id to it.name }, choice.provider, null) { vm.choose(choice.copy(provider = it)) }
    }
}

@Composable
private fun SearchBody(ui: SearchUi, vm: SearchViewModel, submit: (String) -> Unit, fill: (String) -> Unit) {
    val nav = LocalNavigator.current
    when (ui) {
        SearchUi.Idle -> MessageState("Find your sound", "Search for titles and people in Hindi, English or transliterated spelling.")
        SearchUi.Loading -> Column(Modifier.padding(top = Space.md)) { ListSkeleton() }
        is SearchUi.Empty -> MessageState("Couldn't find \"${ui.query}\"", "Try searching again using a different spelling, Hindi script, or browse all categories.", action = "Browse categories", style = PillStyle.WHITE, onAction = { nav.go(Route.BrowseAll) })
        is SearchUi.Failed -> MessageState("Search failed", ui.message, icon = R.drawable.ic_wifi_off, action = "Try Again", onAction = { vm.submit() })
        is SearchUi.Suggestions -> Suggestions(ui, vm, submit, fill)
        is SearchUi.Results -> Results(ui, vm)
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

@Composable
private fun Results(ui: SearchUi.Results, vm: SearchViewModel) {
    val names = LocalProviders.current
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val playing by vm.playing.collectAsStateWithLifecycle()
    val starting by vm.starting.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    val r = ui.results
    val top = r.series.firstOrNull()
    LazyColumn(contentPadding = PaddingValues(bottom = Space.lg)) {
        item { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md, vertical = Space.xs), Arrangement.spacedBy(Space.sm)) { SearchFilter.entries.forEach { f -> Chip(f.label, f == filter, { filter = f }) } } }
        if (ui.failures.isNotEmpty()) item { SText("Not searched: " + ui.failures.joinToString { "${it.name} (${it.message.lowercase()})" }, Modifier.padding(horizontal = Space.md, vertical = Space.xs), Type.label, c.textSecondary) }
        if (filter == SearchFilter.ALL && top != null) item {
            SectionTitle("Top result", Modifier.padding(bottom = Space.sm), Type.titleMd.copy(fontWeight = FontWeight.Bold))
            Row(Modifier.padding(horizontal = Space.md).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.surface).clickable { nav.go(Route.Series(top.id)) }.padding(Space.s12), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
                Artwork(top.artworkUrl, Modifier.size(64.dp))
                Column(Modifier.weight(1f)) { SText(top.title, style = Type.titleLg, maxLines = 1); SText(top.describe(names[top.providerId]?.name), style = Type.label, color = c.textSecondary, maxLines = 1) }
                if (starting) androidx.compose.material3.CircularProgressIndicator(Modifier.size(44.dp).semantics { contentDescription = "Loading" }, c.primary) else PlayFab(false, { vm.playSeries(top) { nav.message("This can't be played right now") } }, size = 44.dp)
            }
            Spacer(Modifier.height(Space.s12))
        }
        val tracks = when (filter) { SearchFilter.ALL -> if (r.series.isEmpty()) r.tracks else r.tracks.take(5); SearchFilter.TRACKS -> r.tracks; else -> emptyList() }
        items(tracks, { "t-" + it.id }) { t -> TrackRow(t, { vm.play(r.tracks, t) }, active = t.id == playing, subtitle = listOfNotNull(t.subtitle(), names[t.providerId]?.name).joinToString(" · ")) }
        if (filter == SearchFilter.ALL && tracks.size < r.tracks.size) item(key = "all-tracks") { TextAction("See all tracks", { filter = SearchFilter.TRACKS }, Modifier.padding(horizontal = Space.sm), c.primary) }
        if (filter == SearchFilter.ALL || filter == SearchFilter.ARTISTS) items(r.artists, { "a-" + it.id }) { a -> LibraryRow(a.name, "Artist / ${a.role}", { nav.go(Route.Artist(a.id)) }, artworkUrl = a.imageUrl, round = true, size = 48.dp) }
        val series = when (filter) { SearchFilter.ALL -> r.series.drop(1); SearchFilter.ALBUMS -> r.series; else -> emptyList() }
        items(series, { "s-" + it.id }) { s -> LibraryRow(if (s.altTitle.isEmpty()) s.title else "${s.title} (${s.altTitle})", s.describe(names[s.providerId]?.name), { nav.go(Route.Series(s.id)) }, artworkUrl = s.artworkUrl, size = 48.dp) }
        if (filter == SearchFilter.ALL || filter == SearchFilter.PLAYLISTS) items(ui.playlists, { "p-${it.id}" }) { p -> LibraryRow(p.name, "Playlist · ${p.trackCount} tracks", { nav.go(Route.Playlist(p.id)) }, artworkUrl = p.artworkUrl, size = 48.dp) }
        if (ui.more) item(key = "more") { Box(Modifier.fillMaxWidth().padding(Space.md), Alignment.Center) { Pill(if (ui.loadingMore) "Loading…" else "Show more", vm::more, style = PillStyle.ELEVATED, enabled = !ui.loadingMore) } }
        val none = when (filter) { SearchFilter.ALL -> false; SearchFilter.TRACKS -> r.tracks.isEmpty(); SearchFilter.ARTISTS -> r.artists.isEmpty(); SearchFilter.ALBUMS -> r.series.isEmpty(); SearchFilter.PLAYLISTS -> ui.playlists.isEmpty() }
        if (none) item { SText("No ${filter.label.lowercase()} match \"${ui.query}\"", Modifier.padding(Space.lg).fillMaxWidth(), color = c.textSecondary, align = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}
