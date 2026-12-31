package com.sonivo.feature.video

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private fun problemOf(e: Throwable?) = (e as? VideoException)?.problem ?: VideoProblem.UNEXPECTED

data class VideoUi(val video: Video? = null, val obstacle: VideoObstacle? = null, val problem: VideoProblem? = null, val loading: Boolean = true)

@HiltViewModel(assistedFactory = VideoViewModel.Factory::class)
class VideoViewModel @AssistedInject constructor(@Assisted private val id: String, private val videos: VideoRepository, private val player: PlayerController) : ViewModel() {
    val ui = MutableStateFlow(VideoUi())
    val saved = videos.isSaved(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    /** Starts of Sonivo's own audio: then the video has to stop. */
    val audioStarted: Flow<Unit> = player.state.map { it.isPlaying }.distinctUntilChanged().drop(1).filter { it }.map { }
    private var job: Job? = null
    init {
        load()
        // Without the listener's agreement nothing of YouTube may load, not even on a page further back.
        viewModelScope.launch { videos.access.distinctUntilChanged().drop(1).collect { if (it == VideoAccess.ON) load() else { job?.cancel(); ui.value = VideoUi(problem = VideoProblem.OFF, loading = false) } } }
    }
    fun load() {
        ui.value = VideoUi()
        job?.cancel()
        job = viewModelScope.launch {
            // Looked up before the player opens: YouTube demands it for "made for kids", and it avoids an error inside the player.
            ui.value = videos.video(id).fold({ VideoUi(it, it.obstacle(videos.region), loading = false) }, { VideoUi(problem = problemOf(it), loading = false) })
        }
    }
    fun setSaved(on: Boolean) { lasting.launch { videos.setSaved(id, on) } }
    fun silenceAudio() { if (player.state.value.isPlaying) player.togglePlay() }
    @AssistedFactory interface Factory { fun create(id: String): VideoViewModel }
}

@Composable
fun VideoScreen(id: String, vm: VideoViewModel = hiltViewModel<VideoViewModel, VideoViewModel.Factory>(key = "video-$id") { it.create(id) }) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val handle = remember { YouTubePlayerHandle() }
    // Only the start of a video stops the audio. Repeating it would stop audio that was just started instead.
    var before by remember { mutableIntStateOf(-1) }
    LaunchedEffect(vm) { vm.audioStarted.collect { handle.pause() } }
    VideoContent(id, u, saved, vm::load, vm::setSaved) { start, onReport, onGone, modifier -> YouTubePlayer(id, start, handle, { r -> if (r.state == 1 && before != 1) vm.silenceAudio(); before = r.state; onReport(r) }, onGone, modifier) }
}

/** Messages for the error numbers of the IFrame Player API. */
fun playerError(code: Int): Pair<Int, Int> = when (code) {
    100 -> R.string.no_longer_available to R.string.the_video_was_removed_or_made_private
    101, 150 -> R.string.only_on_youtube to R.string.the_owner_doesnt_allow_this_video_in
    153 -> R.string.the_player_didnt_start to R.string.youtube_couldnt_recognise_the_app
    else -> R.string.this_video_cant_be_played_here to R.string.youtubes_player_reported_a_problem_number
}

typealias PlayerSlot = @Composable (startSeconds: Int, onReport: (PlayerReport) -> Unit, onGone: () -> Unit, modifier: Modifier) -> Unit

@Composable
fun VideoContent(id: String, u: VideoUi, saved: Boolean, onRetry: () -> Unit, onSave: (Boolean) -> Unit, webViewAvailable: () -> Boolean = ::canShowPlayer, player: PlayerSlot) {
    val nav = LocalNavigator.current
    val open = rememberOpenWeb()
    val c = Sonivo.colors
    val res = LocalResources.current
    var report by remember { mutableStateOf(PlayerReport()) }
    var seconds by rememberSaveable { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    var crashed by remember { mutableStateOf(false) }
    val usable = remember(attempt) { webViewAvailable() }
    val v = u.video
    fun again() { report = PlayerReport(); crashed = false; attempt++ }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) {
        // On a phone turned sideways the player takes the whole page. It never becomes smaller than the 200 x 200 dp YouTube demands.
        val sideways = maxWidth > maxHeight && maxHeight < 480.dp
        val tooSmall = maxWidth < 200.dp || maxHeight < 200.dp
        val height = if (sideways) maxHeight else maxOf(minOf(maxWidth * 9 / 16, maxHeight * .6f), 200.dp)
        Column(Modifier.fillMaxSize()) {
            if (!sideways) IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), nav::back, Modifier.padding(horizontal = Space.sm, vertical = Space.xs))
            Box(Modifier.fillMaxWidth().height(height).background(Color.Black).testTag("video_player")) {
                when {
                    u.loading -> androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center), c.primary)
                    v == null -> Blocked(stringResource(R.string.cant_open_this_video), stringResource((u.problem ?: VideoProblem.UNEXPECTED).message), id, onRetry)
                    u.obstacle != null -> Blocked(stringResource(u.obstacle.title), stringResource(u.obstacle.message), id, null)
                    !YouTubePage.isId(id) -> Blocked(stringResource(R.string.cant_open_this_video), stringResource(VideoProblem.NOT_FOUND.message), id, null)
                    tooSmall -> Blocked(stringResource(R.string.window_too_small), stringResource(R.string.make_sonivos_window_larger_to_watch), id, null)
                    !usable -> Blocked(stringResource(R.string.cant_load_the_player), stringResource(R.string.android_system_webview_is_missing_or_switched), id, ::again)
                    crashed -> Blocked(stringResource(R.string.the_player_stopped), stringResource(R.string.android_ended_it_probably_because_memory_was), id, ::again)
                    report.failedToLoad -> Blocked(stringResource(R.string.cant_load_the_player), stringResource(VideoProblem.NETWORK.message), id, ::again)
                    report.error != 0 -> playerError(report.error).let { (t, m) -> Blocked(stringResource(t), stringResource(m, report.error), id, ::again) }
                    else -> key(attempt) { player(seconds, { r -> report = r; if (r.seconds > 0) seconds = r.seconds }, { crashed = true }, Modifier.fillMaxSize()) }
                }
            }
            if (v != null && !sideways) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Space.lg)) {
                SText(v.title, Modifier.padding(horizontal = Space.page).padding(top = Space.md).semantics { heading() }, Type.section)
                SText(listOf(v.date(), v.length(), if (v.madeForKids) stringResource(R.string.made_for_kids) else "").filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(horizontal = Space.page, vertical = Space.xs), Type.label, c.textSecondary)
                Row(Modifier.fillMaxWidth().clickable { nav.go(Route.Channel(v.channelId)) }.padding(horizontal = Space.page, vertical = Space.s12), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
                    Artwork(null, Modifier.size(44.dp), CircleShape, name = v.channelTitle)
                    Column(Modifier.weight(1f)) { SText(v.channelTitle, weight = FontWeight.SemiBold, maxLines = 1); SText(stringResource(R.string.youtube_channel), style = Type.label, color = c.textSecondary) }
                    Chevron()
                }
                val share = rememberShare()
                FlowRow(Modifier.padding(horizontal = Space.page), Arrangement.spacedBy(Space.sm), Arrangement.spacedBy(Space.sm)) {
                    Pill(if (saved) stringResource(R.string.saved) else stringResource(R.string.save_video), { onSave(!saved); nav.message(res.getString(if (saved) R.string.removed_from_saved_videos else R.string.added_to_saved_videos)) }, style = PillStyle.OUTLINE, padding = Space.md)
                    Pill(stringResource(R.string.share), { share(YouTubeLinks.watch(id)) }, style = PillStyle.OUTLINE, padding = Space.md)
                    Pill(stringResource(R.string.open_in_youtube), { open(YouTubeLinks.watch(id)) }, style = PillStyle.OUTLINE, padding = Space.md)
                }
                val ideas = remember(v) { suggestions(v) }
                if (ideas.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.search_for_more), Modifier.padding(top = Space.xl, bottom = Space.xs))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.page), Arrangement.spacedBy(Space.sm)) { ideas.forEach { t -> Tag(t) { nav.go(Route.SearchQuery(t)) } } }
                }
                SText(stringResource(R.string.source_youtube_video_id_the_video_belongs, id), Modifier.padding(Space.page), Type.label, c.textMuted)
            }
        }
    }
}

/** Parts of the title as search words. They are only words: Sonivo doesn't claim to know song, artist or album from a title. */
fun suggestions(v: Video): List<String> = (v.title.replace(Regex("[(\\[][^)\\]]*[)\\]]"), " ").split('|', '•', ':', '–', '—').flatMap { it.split(" - ") } + v.channelTitle)
    .map { it.replace(Regex("(?i)\\b(official|full|lyrical|lyrics?|music|video|song|audio|hd|4k|teaser|trailer)\\b"), " ").replace(Regex("\\s+"), " ").trim(' ', '-', ',', '"', '\'') }.filter { it.length in 3..40 }.distinctBy { it.lowercase() }.take(5)

@Composable
private fun Blocked(title: String, message: String, id: String, onRetry: (() -> Unit)?) {
    val open = rememberOpenWeb()
    Column(Modifier.fillMaxSize().padding(horizontal = Space.page).verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
        SText(title, style = Type.titleMd, color = DarkColors.textPrimary, weight = FontWeight.SemiBold, align = androidx.compose.ui.text.style.TextAlign.Center)
        SText(message, Modifier.padding(top = Space.xs), Type.label, DarkColors.textSecondary, align = androidx.compose.ui.text.style.TextAlign.Center)
        Row { if (onRetry != null) TextAction(stringResource(R.string.try_again), onRetry, color = DarkColors.primary); if (YouTubePage.isId(id)) TextAction(stringResource(R.string.open_in_youtube), { open(YouTubeLinks.watch(id)) }, color = DarkColors.primary) }
    }
}

data class ListUi(val videos: List<Video> = emptyList(), val next: String? = null, val loading: Boolean = true, val more: Boolean = false, val problem: VideoProblem? = null)

/** Loads a list page by page and keeps what is there when a later page fails. */
abstract class PagedVideos(protected val videos: VideoRepository) : ViewModel() {
    val list = MutableStateFlow(ListUi())
    val region get() = videos.region
    private var job: Job? = null
    protected abstract suspend fun page(mark: String?): Result<VideoPage>
    init { viewModelScope.launch { videos.access.distinctUntilChanged().drop(1).collect { if (it == VideoAccess.ON) reload() else { job?.cancel(); forget(); list.value = ListUi(loading = false, problem = VideoProblem.OFF) } } } }
    /** YouTube was switched off: nothing that came from it stays on the page. */
    protected open fun forget() = Unit
    fun reload() { job?.cancel(); list.value = ListUi(); fetch(null) }
    fun more() { val l = list.value; if (!l.loading && !l.more && l.next != null) { list.value = l.copy(more = true, problem = null); fetch(l.next) } }
    private fun fetch(mark: String?) {
        job = viewModelScope.launch {
            page(mark).fold(
                { p -> list.update { l -> ListUi((l.videos + p.videos).distinctBy { it.id }, p.next, false, false, p.problem.takeIf { p.videos.isEmpty() }) } },
                { e -> list.update { it.copy(loading = false, more = false, problem = problemOf(e)) } },
            )
        }
    }
}

@Composable
private fun PagedList(l: ListUi, region: String, empty: String, onMore: () -> Unit, onRetry: () -> Unit, header: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {}, footer: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {}) {
    val nav = LocalNavigator.current
    LazyColumn(Modifier.fillMaxSize().testTag("video_list"), contentPadding = PaddingValues(bottom = Space.xl)) {
        header()
        items(l.videos, { it.id }) { v -> VideoRow(v, { nav.go(Route.Video(v.id)) }, region) }
        when {
            l.loading -> item { ListSkeleton() }
            l.problem != null -> item { Spacer(Modifier.height(Space.sm)); ShelfProblem(l.problem, { if (l.videos.isEmpty()) onRetry() else onMore() }) }
            l.videos.isEmpty() && l.next == null -> item { SText(empty, Modifier.padding(Space.page), color = Sonivo.colors.textSecondary) }
        }
        if (l.next != null && !l.loading && l.problem == null) item(key = "more") { Box(Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.md)) { Pill(if (l.more) stringResource(R.string.loading_2) else stringResource(R.string.show_more), onMore, style = PillStyle.OUTLINE, enabled = !l.more) } }
        footer()
    }
}

@HiltViewModel(assistedFactory = VideosViewModel.Factory::class)
class VideosViewModel @AssistedInject constructor(@Assisted private val what: Route.Videos, videos: VideoRepository) : PagedVideos(videos) {
    private val type = HomeSectionType.entries.firstOrNull { it.name == what.section }
    /** The curated search that goes on where a shelf ends. It only runs when the listener asks. */
    val further = type?.let(videos::query)
    override suspend fun page(mark: String?) = when {
        type == null -> videos.search(what.query, mark)
        mark == null -> videos.section(type)
        else -> videos.more(type, mark)
    }
    init { reload() }
    @AssistedFactory interface Factory { fun create(what: Route.Videos): VideosViewModel }
}

@Composable
fun VideosScreen(what: Route.Videos, vm: VideosViewModel = hiltViewModel<VideosViewModel, VideosViewModel.Factory>(key = "videos-$what") { it.create(what) }) {
    val l by vm.list.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize()) {
        TopBar(what.title, nav::back)
        PagedList(l, vm.region, stringResource(R.string.no_videos_here_at_the_moment), vm::more, vm::reload, { item { SText(stringResource(R.string.videos_from_youtube), Modifier.padding(horizontal = Space.page, vertical = Space.xs), Type.label, Sonivo.colors.textSecondary) } }) {
            vm.further?.let { q -> if (!l.loading) item { Box(Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.md)) { Pill(stringResource(R.string.search_youtube_for_more), { nav.go(Route.Videos(what.title, q)) }, style = PillStyle.OUTLINE) } } }
        }
    }
}

@HiltViewModel(assistedFactory = ChannelViewModel.Factory::class)
class ChannelViewModel @AssistedInject constructor(@Assisted private val id: String, videos: VideoRepository) : PagedVideos(videos) {
    val channel = MutableStateFlow<VideoChannel?>(null)
    val playlists = MutableStateFlow<List<VideoPlaylist>>(emptyList())
    override fun forget() { channel.value = null; playlists.value = emptyList() }
    override suspend fun page(mark: String?): Result<VideoPage> {
        if (channel.value == null) videos.channel(id).onSuccess { channel.value = it }.onFailure { return Result.failure(it) }
        if (mark == null && playlists.value.isEmpty()) viewModelScope.launch { playlists.value = videos.playlists(id).getOrDefault(emptyList()) }
        return videos.uploads(id, mark)
    }
    init { reload() }
    @AssistedFactory interface Factory { fun create(id: String): ChannelViewModel }
}

@Composable
fun ChannelScreen(id: String, vm: ChannelViewModel = hiltViewModel<ChannelViewModel, ChannelViewModel.Factory>(key = "channel-$id") { it.create(id) }) {
    val l by vm.list.collectAsStateWithLifecycle()
    val channel by vm.channel.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val open = rememberOpenWeb()
    val c = Sonivo.colors
    Column(Modifier.fillMaxSize()) {
        IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), nav::back, Modifier.padding(horizontal = Space.sm, vertical = Space.xs))
        PagedList(l, vm.region, stringResource(R.string.this_channel_has_no_public_videos), vm::more, vm::reload, {
            channel?.let { ch ->
                item {
                    Row(Modifier.padding(horizontal = Space.page).padding(bottom = Space.md), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
                        Artwork(ch.thumbnailUrl, Modifier.size(96.dp), CircleShape, name = ch.title)
                        Column(Modifier.weight(1f)) { SText(ch.title, Modifier.semantics { heading() }, Type.headline, maxLines = 3); SText(stringResource(R.string.youtube_channel), style = Type.label, color = c.textSecondary); TextAction(stringResource(R.string.open_in_youtube), { open(YouTubeLinks.channel(id)) }, Modifier.offset(x = -Space.sm), c.primary) }
                    }
                    if (ch.description.isNotBlank()) SText(ch.description, Modifier.padding(horizontal = Space.page).padding(bottom = Space.sm), Type.label, c.textSecondary, maxLines = 3)
                }
            }
            if (playlists.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.playlists), Modifier.padding(vertical = Space.sm))
                LazyRow(contentPadding = PaddingValues(horizontal = Space.page), horizontalArrangement = Arrangement.spacedBy(Space.gap)) { items(playlists, { it.id }) { p -> VideoListCard(p, { nav.go(Route.VideoPlaylist(p.id, p.title)) }) } }
            }
            if (l.videos.isNotEmpty()) item { SectionTitle(stringResource(R.string.newest_videos), Modifier.padding(top = Space.xl, bottom = Space.xs)) }
        })
    }
}

@HiltViewModel(assistedFactory = VideoPlaylistViewModel.Factory::class)
class VideoPlaylistViewModel @AssistedInject constructor(@Assisted private val id: String, videos: VideoRepository) : PagedVideos(videos) {
    override suspend fun page(mark: String?) = videos.playlist(id, mark)
    init { reload() }
    @AssistedFactory interface Factory { fun create(id: String): VideoPlaylistViewModel }
}

@Composable
fun VideoPlaylistScreen(id: String, title: String, vm: VideoPlaylistViewModel = hiltViewModel<VideoPlaylistViewModel, VideoPlaylistViewModel.Factory>(key = "list-$id") { it.create(id) }) {
    val l by vm.list.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val open = rememberOpenWeb()
    Column(Modifier.fillMaxSize()) {
        TopBar(title, nav::back, { IconBtn(R.drawable.ic_open_in_new, stringResource(R.string.open_in_youtube), { open(YouTubeLinks.playlist(id)) }, size = Sizing.icon) })
        PagedList(l, vm.region, stringResource(R.string.this_playlist_has_no_public_videos), vm::more, vm::reload, { item { SText(stringResource(R.string.playlist_from_youtube), Modifier.padding(horizontal = Space.page, vertical = Space.xs), Type.label, Sonivo.colors.textSecondary) } })
    }
}

@HiltViewModel
class SavedVideosViewModel @Inject constructor(private val videos: VideoRepository) : ViewModel() {
    val saved = videos.saved().map<List<Pair<String, Video?>>, List<Pair<String, Video?>>?> { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val problem = MutableStateFlow<VideoProblem?>(null)
    val region get() = videos.region
    init { refresh() }
    fun refresh() { viewModelScope.launch { problem.value = videos.refreshSaved().exceptionOrNull()?.let(::problemOf) } }
    fun remove(id: String) { lasting.launch { videos.setSaved(id, false) } }
    fun restore(id: String) { lasting.launch { videos.setSaved(id, true) } }
}

@Composable
fun SavedVideosScreen(vm: SavedVideosViewModel = hiltViewModel()) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    val problem by vm.problem.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val res = LocalResources.current
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.saved_videos), nav::back)
        val l = saved
        if (l == null) ListSkeleton()
        else if (l.isEmpty()) MessageState(stringResource(R.string.no_saved_videos), stringResource(R.string.save_a_video_on_its_page_to))
        else LazyColumn(contentPadding = PaddingValues(bottom = Space.xl)) {
            problem?.let { p -> item { ShelfProblem(p, vm::refresh) } }
            items(l, { it.first }) { (id, v) ->
                val remove = @Composable { IconBtn(R.drawable.ic_close, stringResource(R.string.remove_2, v?.title ?: stringResource(R.string.this_video)), { vm.remove(id); nav.message(res.getString(R.string.removed_from_saved_videos), res.getString(R.string.undo)) { vm.restore(id) } }, size = Sizing.icon, tint = c.textSecondary) }
                if (v != null) VideoRow(v, { nav.go(Route.Video(id)) }, vm.region, remove)
                else Row(Modifier.fillMaxWidth().clickable { nav.go(Route.Video(id)) }.padding(horizontal = Space.page, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { SText(stringResource(R.string.video, id)); SText(stringResource(R.string.no_details_at_the_moment_it_may), style = Type.label, color = c.textSecondary) }; remove() }
            }
        }
    }
}
