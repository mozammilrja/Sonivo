package com.sonivo.feature.video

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
    fun setSaved(on: Boolean) { viewModelScope.launch { videos.setSaved(id, on) } }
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
fun playerError(code: Int): Pair<String, String> = when (code) {
    100 -> "No longer available" to "The video was removed or made private."
    101, 150 -> "Only on YouTube" to "The owner doesn't allow this video in other apps."
    153 -> "The player didn't start" to "YouTube couldn't recognise the app."
    else -> "This video can't be played here" to "YouTube's player reported a problem (number $code)."
}

typealias PlayerSlot = @Composable (startSeconds: Int, onReport: (PlayerReport) -> Unit, onGone: () -> Unit, modifier: Modifier) -> Unit

@Composable
fun VideoContent(id: String, u: VideoUi, saved: Boolean, onRetry: () -> Unit, onSave: (Boolean) -> Unit, webViewAvailable: () -> Boolean = ::canShowPlayer, player: PlayerSlot) {
    val nav = LocalNavigator.current
    val open = rememberOpenWeb()
    val c = Sonivo.colors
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
            if (!sideways) TopBar("Video", nav::back)
            Box(Modifier.fillMaxWidth().height(height).background(Color.Black).testTag("video_player")) {
                when {
                    u.loading -> androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center), c.primary)
                    v == null -> Blocked("Can't open this video", (u.problem ?: VideoProblem.UNEXPECTED).message, id, onRetry)
                    u.obstacle != null -> Blocked(u.obstacle.title, u.obstacle.message, id, null)
                    !YouTubePage.isId(id) -> Blocked("Can't open this video", VideoProblem.NOT_FOUND.message, id, null)
                    tooSmall -> Blocked("Window too small", "Make Sonivo's window larger to watch.", id, null)
                    !usable -> Blocked("Can't load the player", "Android System WebView is missing or switched off.", id, ::again)
                    crashed -> Blocked("The player stopped", "Android ended it, probably because memory was short.", id, ::again)
                    report.failedToLoad -> Blocked("Can't load the player", VideoProblem.NETWORK.message, id, ::again)
                    report.error != 0 -> playerError(report.error).let { (t, m) -> Blocked(t, m, id, ::again) }
                    else -> key(attempt) { player(seconds, { r -> report = r; if (r.seconds > 0) seconds = r.seconds }, { crashed = true }, Modifier.fillMaxSize()) }
                }
            }
            if (v != null && !sideways) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Space.lg)) {
                SText(v.title, Modifier.padding(horizontal = Space.md).padding(top = Space.md).semantics { heading() }, Type.titleLg)
                SText(listOf(v.date(), v.length(), if (v.madeForKids) "Made for kids" else "").filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(horizontal = Space.md, vertical = Space.xs), Type.label, c.textSecondary)
                Row(Modifier.fillMaxWidth().clickable { nav.go(Route.Channel(v.channelId)) }.padding(horizontal = Space.md, vertical = Space.s12), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(c.elevated, CircleShape), Alignment.Center) { SIcon(R.drawable.ic_person, null, tint = c.textSecondary) }
                    Column(Modifier.weight(1f)) { SText(v.channelTitle, weight = FontWeight.SemiBold, maxLines = 1); SText("YouTube channel", style = Type.label, color = c.textSecondary) }
                    Chevron()
                }
                val share = rememberShare()
                FlowRow(Modifier.padding(horizontal = Space.md), Arrangement.spacedBy(Space.sm), Arrangement.spacedBy(Space.sm)) {
                    Pill(if (saved) "Saved" else "Save video", { onSave(!saved); nav.message(if (saved) "Removed from Saved Videos" else "Added to Saved Videos") }, style = PillStyle.ELEVATED, padding = Space.md)
                    Pill("Share", { share(YouTubeLinks.watch(id)) }, style = PillStyle.ELEVATED, padding = Space.md)
                    Pill("Open in YouTube", { open(YouTubeLinks.watch(id)) }, style = PillStyle.ELEVATED, padding = Space.md)
                }
                val ideas = remember(v) { suggestions(v) }
                if (ideas.isNotEmpty()) {
                    SectionTitle("Search for more", Modifier.padding(top = Space.lg), Type.titleMd)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.md), Arrangement.spacedBy(Space.sm)) { ideas.forEach { t -> Chip(t, false, { nav.go(Route.SearchQuery(t)) }, 36.dp) } }
                }
                SText("Source: YouTube · Video ID $id. The video belongs to its owner and plays in YouTube's player. It stops when you leave this page or the app.", Modifier.padding(Space.md), Type.label, c.textMuted)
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
    Column(Modifier.fillMaxSize().padding(horizontal = Space.md).verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
        SText(title, style = Type.titleMd, color = Color.White, weight = FontWeight.Bold, align = androidx.compose.ui.text.style.TextAlign.Center)
        SText(message, Modifier.padding(top = Space.xs), Type.label, Color(0xFFB3B3B3), align = androidx.compose.ui.text.style.TextAlign.Center)
        Row { if (onRetry != null) TextAction("Try again", onRetry, color = DarkColors.primary); if (YouTubePage.isId(id)) TextAction("Open in YouTube", { open(YouTubeLinks.watch(id)) }, color = DarkColors.primary) }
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
    LazyColumn(Modifier.fillMaxSize().testTag("video_list"), contentPadding = PaddingValues(bottom = Space.lg)) {
        header()
        items(l.videos, { it.id }) { v -> VideoRow(v, { nav.go(Route.Video(v.id)) }, region) }
        when {
            l.loading -> item { ListSkeleton() }
            l.problem != null -> item { Spacer(Modifier.height(Space.sm)); ShelfProblem(l.problem, { if (l.videos.isEmpty()) onRetry() else onMore() }) }
            l.videos.isEmpty() && l.next == null -> item { SText(empty, Modifier.padding(Space.lg), color = Sonivo.colors.textSecondary) }
        }
        if (l.next != null && !l.loading && l.problem == null) item(key = "more") { Box(Modifier.fillMaxWidth().padding(Space.md), Alignment.Center) { Pill(if (l.more) "Loading…" else "Show more", onMore, style = PillStyle.ELEVATED, enabled = !l.more) } }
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
        PagedList(l, vm.region, "No videos here at the moment.", vm::more, vm::reload, { item { SText("Videos from YouTube", Modifier.padding(horizontal = Space.md, vertical = Space.xs), Type.label, Sonivo.colors.textSecondary) } }) {
            vm.further?.let { q -> if (!l.loading) item { Box(Modifier.fillMaxWidth().padding(Space.md), Alignment.Center) { Pill("Search YouTube for more", { nav.go(Route.Videos(what.title, q)) }, style = PillStyle.OUTLINE) } } }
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
        TopBar(channel?.title ?: "Channel", nav::back)
        PagedList(l, vm.region, "This channel has no public videos.", vm::more, vm::reload, {
            channel?.let { ch ->
                item {
                    Row(Modifier.padding(Space.md), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
                        Artwork(ch.thumbnailUrl, Modifier.size(88.dp), CircleShape)
                        Column(Modifier.weight(1f)) { SText(ch.title, style = Type.titleLg, maxLines = 2); SText("YouTube channel", style = Type.label, color = c.textSecondary); TextAction("Open in YouTube", { open(YouTubeLinks.channel(id)) }, Modifier.offset(x = -Space.sm), c.primary) }
                    }
                    if (ch.description.isNotBlank()) SText(ch.description, Modifier.padding(horizontal = Space.md).padding(bottom = Space.sm), Type.label, c.textSecondary, maxLines = 3)
                }
            }
            if (playlists.isNotEmpty()) item {
                SectionTitle("Playlists", Modifier.padding(vertical = Space.sm), Type.titleLg)
                LazyRow(contentPadding = PaddingValues(horizontal = Space.md), horizontalArrangement = Arrangement.spacedBy(Space.s12)) { items(playlists, { it.id }) { p ->
                    Column(Modifier.width(180.dp).clickable { nav.go(Route.VideoPlaylist(p.id, p.title)) }) { Artwork(p.thumbnailUrl, Modifier.fillMaxWidth().aspectRatio(16 / 9f)); SText(p.title, Modifier.padding(top = Space.sm), weight = FontWeight.Medium, maxLines = 2); SText(if (p.size == 1) "1 video" else "${p.size} videos", style = Type.label, color = c.textSecondary) }
                } }
            }
            if (l.videos.isNotEmpty()) item { SectionTitle("Newest videos", Modifier.padding(top = Space.md, bottom = Space.xs), Type.titleLg) }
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
        TopBar(title, nav::back, trailing = { IconBtn(R.drawable.ic_open_in_new, "Open in YouTube", { open(YouTubeLinks.playlist(id)) }, size = 20.dp) })
        PagedList(l, vm.region, "This playlist has no public videos.", vm::more, vm::reload, { item { SText("Playlist from YouTube", Modifier.padding(horizontal = Space.md, vertical = Space.xs), Type.label, Sonivo.colors.textSecondary) } })
    }
}

@HiltViewModel
class SavedVideosViewModel @Inject constructor(private val videos: VideoRepository) : ViewModel() {
    val saved = videos.saved().map<List<Pair<String, Video?>>, List<Pair<String, Video?>>?> { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val problem = MutableStateFlow<VideoProblem?>(null)
    val region get() = videos.region
    init { refresh() }
    fun refresh() { viewModelScope.launch { problem.value = videos.refreshSaved().exceptionOrNull()?.let(::problemOf) } }
    fun remove(id: String) { viewModelScope.launch { videos.setSaved(id, false) } }
    fun restore(id: String) { viewModelScope.launch { videos.setSaved(id, true) } }
}

@Composable
fun SavedVideosScreen(vm: SavedVideosViewModel = hiltViewModel()) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    val problem by vm.problem.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    Column(Modifier.fillMaxSize()) {
        TopBar("Saved Videos", nav::back)
        val l = saved
        if (l == null) ListSkeleton()
        else if (l.isEmpty()) MessageState("No saved videos", "Save a video on its page to find it here. Videos stay on YouTube and can't be played offline.", icon = R.drawable.ic_play_circle)
        else LazyColumn(contentPadding = PaddingValues(bottom = Space.lg)) {
            problem?.let { p -> item { ShelfProblem(p, vm::refresh) } }
            items(l, { it.first }) { (id, v) ->
                val remove = @Composable { IconBtn(R.drawable.ic_close, "Remove ${v?.title ?: "video"}", { vm.remove(id); nav.message("Removed from Saved Videos", "Undo") { vm.restore(id) } }, size = 20.dp, tint = c.textSecondary) }
                if (v != null) VideoRow(v, { nav.go(Route.Video(id)) }, vm.region, remove)
                else Row(Modifier.fillMaxWidth().clickable { nav.go(Route.Video(id)) }.padding(horizontal = Space.md, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { SText("Video $id"); SText("No details at the moment. It may have been removed from YouTube.", style = Type.label, color = c.textSecondary) }; remove() }
            }
        }
    }
}
