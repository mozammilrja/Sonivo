package com.sonivo.feature.browse

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeNavigator : Navigator {
    val went = mutableListOf<Route>(); var output = false
    override fun go(route: Route) { went += route }
    override fun back() = Unit
    override fun trackOptions(track: AudioTrack) = Unit
    override fun audioOutput() { output = true }
    override fun message(text: String, action: String?, onAction: () -> Unit) = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h851dp")
class HomeStatesTest {
    @get:Rule val rule = createComposeRule()
    private val nav = FakeNavigator()
    private val series = listOf(AudioSeries("h", "गीता दर्शन", artistId = "o", artistName = "Osho", language = ContentLanguage.HINDI, trackCount = 180), AudioSeries("e", "The Mustard Seed", artistId = "o", artistName = "Osho", language = ContentLanguage.ENGLISH, trackCount = 21))
    private val track = AudioTrack("t", "e", "The Mustard Seed", 1, "On Fasting", "", "o", "Osho", 60_000)
    private var refreshed = 0; private var played: String? = null
    private fun show(s: HomeUiState, page: HomePage = HomePage.FOR_YOU) = rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { HomeContent(s, page, null, PlayerState(), HomeActions(refresh = { refreshed++ }, play = { l, i, _ -> played = l[i].id })) } } }

    @Test fun `first launch without internet`() { show(HomeUiState(online = false)); rule.onNodeWithText("You're offline").assertExists(); rule.onNodeWithText("Try again").performClick(); assertEquals(1, refreshed) }
    @Test fun `offline shows downloads and plays them`() { show(HomeUiState(false, series, online = false, downloads = listOf(track))); rule.onNodeWithText("These are saved on this phone.").assertExists(); rule.onNodeWithText("On Fasting").performClick(); assertEquals("t", played) }
    @Test fun `a failed first sync can be retried`() { show(HomeUiState(false, syncError = "No source")); rule.onNodeWithText("No source").assertExists(); rule.onNodeWithText("Try again").performClick(); assertEquals(1, refreshed) }
    private fun source(on: Boolean, health: ProviderHealth) = ProviderState(ProviderInfo("x", "Archive", "", "", null), on, health)
    @Test fun `no source is said plainly`() { show(HomeUiState(sourcesKnown = true, sources = listOf(source(false, ProviderHealth.OFF)))); rule.onNodeWithText("No audio source is connected.").assertExists(); rule.onNodeWithText("Try again").assertDoesNotExist(); rule.onNodeWithText("Audio sources").performClick(); assertEquals(listOf<Route>(Route.Sources), nav.went) }
    @Test fun `a failed source is named while the rest stays`() { show(HomeUiState(false, series, sourcesKnown = true, sources = listOf(source(true, ProviderHealth.FAILED)))); rule.onNodeWithText("Archive can't be reached").assertExists(); rule.onAllNodesWithText("The Mustard Seed").onFirst().assertExists() }
    @Test fun `content opens series`() { show(HomeUiState(false, series, mapOf("hindi" to series.take(1), "english" to series.drop(1)))); rule.onAllNodesWithText("गीता दर्शन").onFirst().performClick(); assertEquals(listOf<Route>(Route.Series("h")), nav.went) }
    /** Found on a real phone: closing the welcome page was quicker than storing the answer, which was lost. */
    @Test fun `the welcome page waits until the answer is stored`() {
        val slow = object : SettingsRepository { override val settings = kotlinx.coroutines.flow.MutableStateFlow(UserSettings(welcomePending = true)); override suspend fun update(transform: (UserSettings) -> UserSettings) { kotlinx.coroutines.delay(500); settings.value = transform(settings.value) } }
        val store = androidx.lifecycle.ViewModelStore(); val vm = WelcomeViewModel(slow); store.put("page", vm)
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        vm.answer(setOf(LanguageFilter.HINDI)); vm.answer(emptySet()); looper.idleFor(100, java.util.concurrent.TimeUnit.MILLISECONDS); assertFalse("still open", vm.stored.value); store.clear()
        looper.idleFor(2, java.util.concurrent.TimeUnit.SECONDS); assertTrue(vm.stored.value); slow.settings.value.let { assertEquals(setOf("HINDI"), it.languages); assertTrue(it.welcomed); assertFalse(it.welcomePending) }
    }
    @Test fun `languages are only offered where both exist`() {
        val both = HomeUiState(false, series.map { it.copy(kind = SeriesKind.AUDIOBOOK) }); assertEquals(listOf(LanguageFilter.HINDI, LanguageFilter.ENGLISH), languages(both, HomePage.AUDIOBOOKS, HomeVideos()))
        assertTrue(languages(both.copy(series = both.series.take(1)), HomePage.AUDIOBOOKS, HomeVideos()).isEmpty()); assertTrue(languages(both, HomePage.RADIO, HomeVideos()).isEmpty())
    }
    @Test fun `every section says what is missing`() { show(HomeUiState(false, series), HomePage.RADIO); rule.onNodeWithText("No stations yet").assertExists(); rule.onNodeWithText("Audio sources").performClick(); assertEquals(listOf<Route>(Route.Sources), nav.went) }
    @Test fun `sections without content stay away`() { val s = HomeUiState(false, series); assertEquals(listOf(HomePage.FOR_YOU, HomePage.PODCASTS), sections(s, HomePage.FOR_YOU, HomeVideos())); assertTrue(HomePage.RADIO in sections(s, HomePage.RADIO, HomeVideos())); assertTrue(HomePage.VIDEOS in sections(s, HomePage.FOR_YOU, HomeVideos(VideoAccess.ASK))) }
    @Test fun `tiles beside and below each other differ`() { (0..20).forEach { i -> assertNotEquals("$i", tileTone(i), tileTone(i + 1)); assertNotEquals("$i below", tileTone(i), tileTone(i + 2)) } }
    @Test fun `chosen languages come first in audio too`() { val s = UserSettings(languages = setOf("ENGLISH", "TAMIL")); assertEquals(listOf("e", "h"), preferredFirst(series, s).map { it.id }); assertEquals(listOf("h", "e"), preferredFirst(series, UserSettings()).map { it.id }); assertEquals("e", HomeUiState(series = series, settings = s, today = 0).story()!!.id) }
    @Test @Config(qualifiers = "w800dp-h1200dp") fun `the cover story keeps its height on tablets`() { show(HomeUiState(false, series)); val b = rule.onNodeWithTag("cover").fetchSemanticsNode().boundsInRoot; val button = rule.onNodeWithContentDescription("Play", substring = true).fetchSemanticsNode().boundsInRoot; assertTrue("$b", b.height <= with(rule.density) { 445 * density }); assertTrue("$button in $b", button.bottom <= b.bottom && button.top >= b.top) }
    @Test @Config(qualifiers = "w740dp-h360dp-land") fun `empty pages keep their button in landscape`() { show(HomeUiState(false, series), HomePage.RADIO); rule.onNodeWithTag("home").performScrollToNode(hasText("Audio sources")); rule.onNodeWithText("Audio sources").performClick(); assertEquals(1, nav.went.size) }
    @Test fun `numbers up to three digits are whole and titles stay aligned`() {
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { androidx.compose.foundation.layout.Column { listOf(1, 10, 180).forEach { n -> TrackRow(track.copy(id = "$n", title = "T$n"), {}, showArt = false, number = n) } } } } }
        assertEquals(1, listOf(1, 10, 180).map { rule.onNodeWithText("T$it", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x }.distinct().size); val n = rule.onNodeWithText("180", useUnmergedTree = true).fetchSemanticsNode(); val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(l); assertFalse(l[0].hasVisualOverflow)
    }
    @Test fun `music and meditation never share a shelf`() { val calm = AudioSeries("c", "Calm", artistId = "a", artistName = "A", kind = SeriesKind.ALBUM); val loud = calm.copy(id = "l"); val s = HomeUiState(false, listOf(calm, loud), mapOf("meditation" to listOf(calm))); assertEquals(listOf("l"), s.music.map { it.id }); assertEquals(listOf("c"), s.of(HomePage.MEDITATION).map { it.id }) }
    @Test fun `the cover story changes daily and is never a station`() { val l = (1..3).map { AudioSeries("$it", "T$it", artistId = "a", artistName = "A", artworkUrl = "https://p") } + AudioSeries("r", "Radio", artistId = "a", artistName = "A", kind = SeriesKind.STATION); assertEquals(setOf("1", "2", "3"), (0L..5L).map { HomeUiState(series = l, today = it).story()!!.id }.toSet()); assertNull(HomeUiState(series = l.drop(3)).story()) }
    @Test fun `recommendations come from what was played`() {
        val l = listOf(AudioSeries("a", "A", artistId = "x", artistName = "X", language = ContentLanguage.HINDI), AudioSeries("b", "B", artistId = "x", artistName = "X", language = ContentLanguage.HINDI), AudioSeries("c", "C", artistId = "y", artistName = "Y", language = ContentLanguage.HINDI), AudioSeries("d", "D", artistId = "z", artistName = "Z", kind = SeriesKind.ALBUM))
        val heard = HistoryItem(track.copy(seriesId = "a", artistId = "x", language = ContentLanguage.HINDI), 1, 1, false); assertEquals(listOf("b", "c"), Recommend.from(l, listOf(heard)).map { it.id }); assertTrue(Recommend.from(l, emptyList()).isEmpty())
    }

    /** Reported by the owner: gestures did nothing. */
    @Test fun `a swipe turns to the next section and back`() {
        val opened = mutableListOf<HomePage>(); val s = HomeUiState(false, series + AudioSeries("m", "Album", artistId = "a", artistName = "A", kind = SeriesKind.ALBUM)); var page by androidx.compose.runtime.mutableStateOf(HomePage.FOR_YOU)
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { HomeContent(s, page, null, PlayerState(), HomeActions(open = { opened += it; page = it })) } } }
        rule.onNodeWithTag("home").performTouchInput { swipeRight() }; assertTrue("nothing before the first", opened.isEmpty())
        rule.onNodeWithTag("home").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .8f, height * .97f), androidx.compose.ui.geometry.Offset(width * .2f, height * .97f), 200) }; assertEquals(listOf(HomePage.MUSIC), opened)
        rule.onNodeWithTag("home").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .2f, height * .15f), androidx.compose.ui.geometry.Offset(width * .8f, height * .15f), 200) }; assertEquals(listOf(HomePage.MUSIC, HomePage.FOR_YOU), opened)
    }
    @Test fun `the search page starts with something to tap`() {
        val done = mutableListOf<String>(); var start by androidx.compose.runtime.mutableStateOf(SearchStart(listOf("Kabir"), series, listOf(AudioCategory("jazz", "Jazz"))))
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { StartPage(start, { done += "search $it" }, { done += "fill $it" }, { done += "clear" }) } } }
        rule.onNodeWithText("Kabir").performClick(); rule.onNodeWithContentDescription("Use", substring = true).performClick(); rule.onNodeWithText("Clear").performClick(); assertEquals(listOf("search Kabir", "fill Kabir", "clear"), done)
        rule.onNodeWithText("Jazz").performClick(); rule.onNodeWithText("The Mustard Seed").performClick(); assertEquals(listOf<Route>(Route.Category("jazz"), Route.Series("e")), nav.went)
        start = SearchStart(); rule.waitForIdle(); rule.onNodeWithText("Recent searches").assertDoesNotExist(); rule.onNodeWithText("transliterated", substring = true).assertExists()
    }
    @Test fun `a finger that stops the way to another tab decides`() {
        val s = HomeUiState(false, series + AudioSeries("m", "Album", artistId = "a", artistName = "A", kind = SeriesKind.ALBUM)); var page by androidx.compose.runtime.mutableStateOf(HomePage.FOR_YOU)
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { HomeContent(s, page, null, PlayerState(), HomeActions(open = { page = it })) } } }
        rule.mainClock.autoAdvance = false; rule.onNode(hasText("Music") and isSelectable()).performClick(); rule.mainClock.advanceTimeBy(64); assertEquals(HomePage.MUSIC, page)
        rule.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .1f, height * .3f), androidx.compose.ui.geometry.Offset(width * .95f, height * .3f), 100) }; rule.mainClock.autoAdvance = true; rule.waitForIdle(); assertEquals(HomePage.FOR_YOU, page)
        rule.onNode(hasText("Music") and isSelectable()).performClick(); rule.waitForIdle(); assertEquals("the tab still works", HomePage.MUSIC, page); rule.onNode(hasText("Music") and isSelectable()).assertIsSelected()
    }
    @Test fun `a section that appears on the way doesn't leave the pages half way`() {
        fun x(id: String, k: SeriesKind) = AudioSeries(id, "Title $id", artistId = "a", artistName = "A", kind = k)
        var s by androidx.compose.runtime.mutableStateOf(HomeUiState(false, series + x("m", SeriesKind.ALBUM)))
        var page by androidx.compose.runtime.mutableStateOf(HomePage.FOR_YOU)
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { HomeContent(s, page, null, PlayerState(), HomeActions(open = { page = it })) } } }
        for (ms in listOf(64L, 160L, 240L)) {
            page = HomePage.FOR_YOU; s = HomeUiState(false, series + x("m", SeriesKind.ALBUM)); rule.waitForIdle(); rule.mainClock.autoAdvance = false
            rule.onNode(hasText("Music") and isSelectable()).performClick(); rule.mainClock.advanceTimeBy(ms); s = s.copy(series = s.series + x("b", SeriesKind.AUDIOBOOK) + x("r", SeriesKind.STATION)); rule.mainClock.autoAdvance = true; rule.waitForIdle()
            assertEquals(HomePage.MUSIC, page); val b = rule.onNodeWithTag("home").fetchSemanticsNode().boundsInRoot; assertEquals("after $ms ms", 0f, b.left, 1f)
        }
    }
    @Test fun `every tab leads all the way, however far`() {
        fun x(id: String, k: SeriesKind) = AudioSeries(id, "Title $id", artistId = "a", artistName = "A", kind = k)
        val s = HomeUiState(false, series + x("m", SeriesKind.ALBUM) + x("b", SeriesKind.AUDIOBOOK) + x("r", SeriesKind.STATION)); val video = HomeVideos(VideoAccess.ON)
        var page by androidx.compose.runtime.mutableStateOf(HomePage.FOR_YOU)
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { HomeContent(s, page, null, PlayerState(), HomeActions(open = { page = it }), video) } } }
        for ((name, to) in listOf("Videos" to HomePage.VIDEOS, "For you" to HomePage.FOR_YOU, "Podcasts" to HomePage.PODCASTS, "Radio" to HomePage.RADIO, "Music" to HomePage.MUSIC, "Audiobooks" to HomePage.AUDIOBOOKS)) {
            rule.onNode(hasText(name) and isSelectable()).performScrollTo().performClick(); rule.waitForIdle(); assertEquals(to, page)
            assertEquals(name, listOf(0f), rule.onAllNodesWithTag("home").fetchSemanticsNodes().map { it.positionInRoot.x })
        }
    }
}
