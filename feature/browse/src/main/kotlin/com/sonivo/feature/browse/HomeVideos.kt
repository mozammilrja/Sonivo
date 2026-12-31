package com.sonivo.feature.browse

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What Home knows about videos. */
data class HomeVideos(val access: VideoAccess = VideoAccess.MISSING, val sections: Map<HomeSectionType, HomeSection> = emptyMap(), val topics: List<VideoTopic> = emptyList(), val hidden: Set<LanguageFilter> = emptySet(), val favourites: Set<LanguageFilter> = emptySet()) {
    val on get() = access == VideoAccess.ON
    fun shown(t: HomeSectionType) = t.language !in hidden

    /** The newest of what the language shelves already hold, so it costs no request of its own. */
    val latest: HomeSection? get() = sections.values.filter { it.type.language != null && shown(it.type) }.flatMap { it.videos }.distinctBy { it.id }.sortedByDescending { it.publishedAt }.take(20)
        .takeIf { it.isNotEmpty() }?.let { HomeSection(HomeSectionType.LATEST, it) }
}

class HomeVideoActions(val need: (HomeSectionType) -> Unit = {}, val retry: (HomeSectionType) -> Unit = {}, val more: (HomeSectionType) -> Unit = {}, val agree: () -> Unit = {}, val decline: () -> Unit = {}, /** False while the page is only seen in passing. */ val active: Boolean = true)

/** Loads each shelf by itself, at most once at a time, and gives up those nobody waits for any more. */
class HomeSections(private val repository: HomeRepository, private val scope: CoroutineScope, private val clock: () -> Long = System::currentTimeMillis) {
    private val loadedAt = HashMap<HomeSectionType, Long>()
    val state = MutableStateFlow<Map<HomeSectionType, HomeSection>>(emptyMap())
    private val jobs = HashMap<HomeSectionType, Job>()

    fun need(type: HomeSectionType) { if (state.value[type] == null) load(type, false) }
    fun retry(type: HomeSectionType) = load(type, true)
    fun refresh() = state.value.keys.toList().forEach { load(it, true) }

    /** Home is visible again, maybe days later. The repository decides whether anything has to be asked. */
    fun renew() = loadedAt.filterValues { clock() - it > 12 * 3_600_000L }.keys.toList().forEach { load(it, false) }

    private fun load(type: HomeSectionType, refresh: Boolean) {
        if (type == HomeSectionType.LATEST || jobs[type]?.isActive == true) return
        state.update { it + (type to (it[type] ?: HomeSection(type)).copy(loading = true, problem = null)) }
        jobs[type] = scope.launch {
            val done = if (type == HomeSectionType.ARTISTS) repository.artists(refresh).map { HomeSection(type, channels = it) }
                else if (type == HomeSectionType.PLAYLISTS) repository.labelPlaylists(refresh).map { HomeSection(type, playlists = it) } else repository.section(type, refresh).map { HomeSection(type, it.videos, next = it.next, stale = it.stale) }
            loadedAt[type] = clock()
            state.update { m -> m + (type to done.getOrElse { e -> (m[type] ?: HomeSection(type)).copy(loading = false, problem = problem(e)) }) }
        }
    }

    fun more(type: HomeSectionType) {
        val s = state.value[type] ?: return
        val mark = s.next ?: return
        if (jobs[type]?.isActive == true) return
        state.update { it + (type to s.copy(loadingMore = true, problem = null)) }
        jobs[type] = scope.launch {
            val r = repository.more(type, mark)
            state.update { m -> val now = m[type] ?: s; m + (type to r.fold({ now.copy(videos = (now.videos + it.videos).distinctBy { v -> v.id }, next = it.next, loadingMore = false) }, { now.copy(loadingMore = false, problem = problem(it)) })) }
        }
    }

    /** Another language was chosen: requests for shelves that are no longer shown are pointless. */
    fun keepOnly(shown: (HomeSectionType) -> Boolean) = jobs.filter { (t, j) -> j.isActive && !shown(t) }.keys.forEach { t ->
        jobs.remove(t)?.cancel()
        state.update { m -> m[t]?.let { if (it.isEmpty) m - t else m + (t to it.copy(loading = false, loadingMore = false)) } ?: m }
    }
    /** Shelves that failed without a connection load again by themselves. */
    fun backOnline() = state.update { m -> m.filterValues { !(it.isEmpty && !it.loading && it.problem == VideoProblem.NETWORK) } }
    fun clear() { jobs.values.forEach { it.cancel() }; jobs.clear(); loadedAt.clear(); state.value = emptyMap() }
    private fun problem(e: Throwable) = (e as? VideoException)?.problem ?: VideoProblem.UNEXPECTED
}

/** A shelf that starts loading once it has been in view for a moment; flinging past costs nothing. */
internal fun LazyListScope.videoShelf(type: HomeSectionType, v: HomeVideos, a: HomeVideoActions, nav: Navigator, @androidx.annotation.StringRes name: Int = type.title) {
    if (!v.on || !v.shown(type)) return
    val s = if (type == HomeSectionType.LATEST) v.latest ?: return else v.sections[type]
    // Loaded, but nothing in it can be shown here: no empty heading.
    if (s != null && s.isEmpty && !s.loading && s.problem == null) return
    item(key = "video-$type") {
        if (s == null) LaunchedEffect(type, a.active) { if (a.active) { delay(250); a.need(type) } }
        val title = stringResource(name)
        Column(Modifier.padding(top = Space.xl)) {
            val all = type.language != null || type == HomeSectionType.POPULAR || type == HomeSectionType.DISCOVERY || type == HomeSectionType.ARTISTS
            YouTubeTitle(title, Modifier.padding(bottom = Space.s12), if (all && s?.isEmpty == false) stringResource(R.string.all) else null) { nav.go(if (type == HomeSectionType.ARTISTS) Route.Artists else Route.Videos(title, section = type.name)) }
            val gap = Arrangement.spacedBy(Space.gap); val edge = PaddingValues(horizontal = Space.page)
            when {
                s == null || s.loading && s.isEmpty -> VideoShelfSkeleton()
                s.isEmpty -> ShelfProblem(s.problem ?: VideoProblem.UNEXPECTED) { a.retry(type) }
                s.channels.isNotEmpty() -> LazyRow(contentPadding = edge, horizontalArrangement = gap) { items(s.channels, { it.id }) { c -> ChannelCard(c, { nav.go(Route.Channel(c.id)) }) } }
                s.playlists.isNotEmpty() -> LazyRow(contentPadding = edge, horizontalArrangement = gap) { items(s.playlists, { it.id }) { p -> VideoListCard(p, { nav.go(Route.VideoPlaylist(p.id, p.title)) }) } }
                else -> LazyRow(contentPadding = edge, horizontalArrangement = gap) {
                    items(s.videos, { it.id }) { x -> VideoCard(x, { nav.go(Route.Video(x.id)) }) }
                    if (s.next != null) item(key = "more") { Box(Modifier.width(120.dp).height(126.dp), Alignment.Center) { TextAction(if (s.loadingMore) stringResource(R.string.loading_2) else if (s.problem != null) stringResource(R.string.try_again) else stringResource(R.string.show_more), { a.more(type) }, color = Sonivo.colors.primary) } }
                }
            }
            if (s?.stale == true) SText(stringResource(R.string.couldnt_be_updated_just_now), Modifier.padding(horizontal = Space.page, vertical = Space.xs), Type.label, Sonivo.colors.textMuted)
        }
    }
}
