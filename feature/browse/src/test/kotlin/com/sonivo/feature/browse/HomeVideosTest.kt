package com.sonivo.feature.browse

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun v(id: String, at: Long = 0) = Video(id, "Video $id", "UC", "Channel $id", null, 200_000, at)

private class Shelves : HomeRepository {
    override val access = flowOf(VideoAccess.ON); override val topics = emptyList<VideoTopic>()
    val asked = mutableListOf<String>(); val failing = mutableMapOf<HomeSectionType, VideoProblem>(); var gate: CompletableDeferred<Unit>? = null
    private suspend fun page(t: HomeSectionType, p: VideoPage): Result<VideoPage> { gate?.await(); return failing[t]?.let { Result.failure(VideoException(it)) } ?: Result.success(p) }
    override suspend fun section(type: HomeSectionType, refresh: Boolean): Result<VideoPage> { asked += "$type"; return page(type, VideoPage(listOf(v("$type-1"), v("$type-2")), "n")) }
    override suspend fun more(type: HomeSectionType, page: String): Result<VideoPage> { asked += "$type+$page"; return page(type, VideoPage(listOf(v("$type-2"), v("$type-3")))) }
    override suspend fun labelPlaylists(refresh: Boolean) = Result.success(listOf(VideoPlaylist("PL", "Best", "Label", null, 3)))
    override suspend fun artists(refresh: Boolean): Result<List<VideoChannel>> { asked += "artists"; return Result.success(listOf(VideoChannel("UC", "Singer"))) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h851dp")
class HomeVideosTest {
    @get:Rule val rule = createComposeRule()
    private val nav = object : Navigator { val went = mutableListOf<Route>(); override fun go(route: Route) { went += route }; override fun back() = Unit; override fun trackOptions(track: AudioTrack) = Unit; override fun audioOutput() = Unit; override fun message(text: String, action: String?, onAction: () -> Unit) = Unit }
    private val series = listOf(AudioSeries("h", "Series H", artistId = "o", artistName = "A", language = ContentLanguage.HINDI))
    private val needed = mutableListOf<HomeSectionType>(); private val done = mutableListOf<String>()
    private fun section(t: HomeSectionType, vararg videos: Video) = t to HomeSection(t, videos.toList())
    private fun show(videos: HomeVideos, s: HomeUiState = HomeUiState(false, series), first: HomePage = HomePage.VIDEOS) = rule.setContent {
        var p by remember { mutableStateOf(first) }; var l by remember { mutableStateOf<LanguageFilter?>(null) }
        SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { HomeContent(s, p, l, PlayerState(), HomeActions(open = { p = it }, choose = { l = it }), videos, HomeVideoActions({ needed += it }, { done += "retry $it" }, { done += "more $it" }, { done += "agree" }, { done += "decline" })) } }
    }
    private fun chip(l: String) = rule.onNode(hasText(l) and isSelectable())
    private fun scrollTo(text: String) = rule.onNodeWithTag("home").performScrollToNode(hasText(text))

    @Test fun `each shelf loads once and a broken one stays alone`() = runTest(UnconfinedTestDispatcher()) {
        val r = Shelves().apply { failing[HomeSectionType.TAMIL] = VideoProblem.QUOTA }; val s = HomeSections(r, backgroundScope)
        listOf(HomeSectionType.HINDI, HomeSectionType.TAMIL, HomeSectionType.HINDI, HomeSectionType.ARTISTS, HomeSectionType.TAMIL).forEach(s::need)
        assertEquals(listOf("HINDI", "TAMIL", "artists"), r.asked); assertEquals(2, s.state.value[HomeSectionType.HINDI]!!.videos.size); assertEquals(VideoProblem.QUOTA, s.state.value[HomeSectionType.TAMIL]!!.problem); assertEquals("Singer", s.state.value[HomeSectionType.ARTISTS]!!.channels.single().title)
        s.more(HomeSectionType.HINDI); s.state.value[HomeSectionType.HINDI]!!.let { assertEquals(listOf("HINDI-1", "HINDI-2", "HINDI-3"), it.videos.map { x -> x.id }); assertNull(it.next) }; s.more(HomeSectionType.HINDI); assertEquals(1, r.asked.count { it == "HINDI+n" })
        r.failing.clear(); s.retry(HomeSectionType.TAMIL); assertNull(s.state.value[HomeSectionType.TAMIL]!!.problem)
    }
    @Test fun `another language cancels what is still loading`() = runTest(UnconfinedTestDispatcher()) {
        val r = Shelves(); val s = HomeSections(r, backgroundScope); s.need(HomeSectionType.HINDI); r.gate = CompletableDeferred(); s.need(HomeSectionType.TAMIL); s.need(HomeSectionType.TELUGU)
        s.keepOnly { it == HomeSectionType.TELUGU }; assertEquals(setOf(HomeSectionType.HINDI, HomeSectionType.TELUGU), s.state.value.keys); r.gate!!.complete(Unit); assertEquals(2, s.state.value[HomeSectionType.TELUGU]!!.videos.size); assertNull(s.state.value[HomeSectionType.TAMIL])
    }
    @Test fun `failures without connection heal by themselves`() = runTest(UnconfinedTestDispatcher()) {
        val r = Shelves().apply { failing[HomeSectionType.HINDI] = VideoProblem.NETWORK; failing[HomeSectionType.TAMIL] = VideoProblem.QUOTA }; val s = HomeSections(r, backgroundScope); s.need(HomeSectionType.HINDI); s.need(HomeSectionType.TAMIL); s.backOnline(); assertEquals(setOf(HomeSectionType.TAMIL), s.state.value.keys)
    }

    @Test fun `before agreeing there is a question and no request`() {
        show(HomeVideos(VideoAccess.ASK)); rule.mainClock.advanceTimeBy(2_000); rule.onNodeWithText("Add music videos from YouTube?").assertExists(); assertTrue(needed.isEmpty()); listOf("YouTube Terms", "Google privacy").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("Sonivo privacy").performClick(); assertEquals(Route.Terms, nav.went.single()); rule.onNodeWithText("Agree and continue").performClick(); rule.onNodeWithText("No thanks").performClick(); assertEquals(listOf("agree", "decline"), done)
    }
    @Test fun `only shelves in view are loaded`() { show(HomeVideos(VideoAccess.ON)); rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle(); assertTrue(HomeSectionType.POPULAR in needed); assertTrue("$needed", needed.size <= 5 && HomeSectionType.MARATHI !in needed) }
    @Test fun `the chart is numbered and shelves show errors and their source`() {
        show(HomeVideos(VideoAccess.ON, mapOf(section(HomeSectionType.POPULAR, v("p"), v("p2")), HomeSectionType.HINDI to HomeSection(HomeSectionType.HINDI, problem = VideoProblem.NETWORK), section(HomeSectionType.PUNJABI, v("q", 9)))))
        scrollTo("Popular music videos in India"); rule.onAllNodesWithText("Videos from YouTube").onFirst().assertExists(); scrollTo("Video p2"); rule.onNodeWithText("2").assertExists(); rule.onNodeWithText("Video p2").performClick(); assertEquals(Route.Video("p2"), nav.went.single())
        scrollTo("Hindi music"); rule.onNodeWithText("Try again").performClick(); assertEquals(listOf("retry HINDI"), done); scrollTo("Punjabi music")
    }
    @Test fun `titles in the chart start at the same edge for one and two digits`() {
        rule.setContent { SonivoTheme { androidx.compose.foundation.layout.Column { ChartRow(1, v("a")) {}; ChartRow(10, v("b")) {} } } }
        assertEquals(rule.onNodeWithText("Video a", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x, rule.onNodeWithText("Video b", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x, .5f)
    }
    @Test fun `every language can be chosen and All is chosen first`() { show(HomeVideos(VideoAccess.ON)); chip("All").assertIsSelected(); LanguageFilter.entries.forEach { chip(org.robolectric.RuntimeEnvironment.getApplication().getString(it.label)).assertExists() } }
    @Test fun `a language shows its own videos from the top`() {
        show(HomeVideos(VideoAccess.ON, mapOf(section(HomeSectionType.HINDI, v("h")), section(HomeSectionType.TAMIL, *Array(20) { v("t$it") })))); chip("Tamil").performScrollTo().performClick(); rule.onNodeWithText("Video t0").assertExists(); rule.onNodeWithText("Video h").assertDoesNotExist(); rule.onNodeWithTag("home").performScrollToNode(hasText("Video t19"))
        rule.onNodeWithTag("home").performScrollToIndex(0); chip("Hindi").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("Video h").assertIsDisplayed(); assertTrue("nothing new to load", needed.none { it == HomeSectionType.HINDI || it == HomeSectionType.TAMIL })
    }
    @Test fun `chosen languages come first`() { val l = languages(HomeUiState(), HomePage.VIDEOS, HomeVideos(VideoAccess.ON, favourites = setOf(LanguageFilter.TAMIL))); assertEquals(LanguageFilter.TAMIL, l.first()); assertEquals(LanguageFilter.entries.size, l.size) }
    @Test fun `switched off says so`() { show(HomeVideos(VideoAccess.OFF)); rule.onNodeWithText("Music videos are off").assertExists(); rule.onNodeWithText("Audio sources").performClick(); assertEquals(Route.Sources, nav.went.single()) }
    @Test fun `videos stand on their own without any audio source`() { show(HomeVideos(VideoAccess.ON, mapOf(section(HomeSectionType.POPULAR, v("p")))), HomeUiState(false, emptyList(), sourcesKnown = true), HomePage.FOR_YOU); rule.onAllNodesWithText("Video p").onFirst().assertExists() }
    @Test fun `without a key there is no trace of videos`() { show(HomeVideos(), first = HomePage.FOR_YOU); rule.onAllNodesWithText("YouTube", substring = true).assertCountEquals(0); rule.onNodeWithText("Videos").assertDoesNotExist(); rule.onAllNodesWithText("Series H").onFirst().assertExists() }
    @Test fun `trouble of the audio sources is told beside the videos`() { show(HomeVideos(VideoAccess.ON), HomeUiState(false, emptyList(), syncError = "No answer", sourcesKnown = true, sources = listOf(ProviderState(ProviderInfo("x", "X", "", "", null), true, ProviderHealth.FAILED))), HomePage.FOR_YOU); scrollTo("Couldn't load the audio sources"); rule.onNodeWithText("Add a podcast or switch on an audio source to listen in the background.").assertDoesNotExist() }
    @Test fun `old shelves are renewed when Home comes back`() = runTest(UnconfinedTestDispatcher()) { var now = 0L; val r = Shelves(); val s = HomeSections(r, backgroundScope) { now }; s.need(HomeSectionType.HINDI); s.renew(); assertEquals(1, r.asked.size); now = 13 * 3_600_000L; s.renew(); assertEquals(2, r.asked.size) }
    @Test fun `hidden languages stay hidden`() { val h = HomeVideos(VideoAccess.ON, mapOf(section(HomeSectionType.HINDI, v("h", 5)), section(HomeSectionType.TAMIL, v("t", 3))), hidden = setOf(LanguageFilter.HINDI)); assertEquals(listOf("t"), h.latest!!.videos.map { it.id }); assertFalse(h.shown(HomeSectionType.HINDI)) }
    @Test fun `latest is the newest of what is loaded`() = assertEquals(listOf("b", "c", "a"), HomeVideos(VideoAccess.ON, mapOf(section(HomeSectionType.HINDI, v("a", 1), v("b", 9)), section(HomeSectionType.TAMIL, v("c", 5)), section(HomeSectionType.POPULAR, v("x", 99)))).latest!!.videos.map { it.id })
    @Test fun greetings() = assertEquals(listOf("Good evening", "Good morning", "Good afternoon", "Good evening"), listOf(3, 8, 14, 20).map { org.robolectric.RuntimeEnvironment.getApplication().getString(greeting(it)) })
}
