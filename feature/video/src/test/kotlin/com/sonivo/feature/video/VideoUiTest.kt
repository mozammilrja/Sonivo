package com.sonivo.feature.video

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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

private class Nav : Navigator {
    val went = mutableListOf<Route>()
    override fun go(route: Route) { went += route }
    override fun back() = Unit
    override fun trackOptions(track: AudioTrack) = Unit
    override fun audioOutput() = Unit
    override fun message(text: String, action: String?, onAction: () -> Unit) = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h851dp")
class VideoUiTest {
    @get:Rule val rule = createComposeRule()
    private val nav = Nav()
    private val id = "M7lc1UVf-VE"
    private val video = Video(id, "Tum Hi Ho | Aashiqui 2 (Official Video) - Arijit Singh", "UC1", "Label Music", null, 253_000, 1)
    private var retried = 0; private val saves = mutableListOf<Boolean>(); private var starts = mutableListOf<Int>()
    private var available = true
    private var report: (PlayerReport) -> Unit = {}; private var gone: () -> Unit = {}
    private fun show(u: VideoUi) = rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { VideoContent(id, u, false, { retried++ }, { saves += it }, { available }) { s, r, g, m -> report = r; gone = g; SideEffect { starts += s }; Box(m.testTag("youtube")) } } } }

    @Test fun `shows the player with the details below it and nothing on top`() {
        show(VideoUi(video, loading = false)); val p = rule.onNodeWithTag("youtube").assertExists().fetchSemanticsNode().boundsInRoot
        assertTrue("at least 200 x 200", with(rule.density) { p.width >= 200 * density && p.height >= 200 * density })
        rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().forEach { n -> assertFalse("${n.config}", n.boundsInRoot.overlaps(p)) }
        rule.onNodeWithText("Label Music").performClick(); assertEquals(Route.Channel("UC1"), nav.went.single()); rule.onNodeWithText("Save video").performClick(); assertEquals(listOf(true), saves); rule.onNodeWithText("Open in YouTube").assertExists()
    }
    @Test @Config(qualifiers = "w851dp-h393dp-land") fun `sideways the player takes the page`() { show(VideoUi(video, loading = false)); val p = rule.onNodeWithTag("youtube").fetchSemanticsNode().boundsInRoot; assertTrue(p.height > with(rule.density) { 380 * density }) }
    private fun size() = rule.onNodeWithTag("youtube").fetchSemanticsNode().boundsInRoot.let { b -> with(rule.density) { b.width / density to b.height / density } }
    @Test @Config(qualifiers = "w320dp-h640dp") fun `narrow phones keep the minimum height`() { show(VideoUi(video, loading = false)); assertTrue("${size()}", size().second >= 199.9f) }
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun `tablets keep the details`() { show(VideoUi(video, loading = false)); rule.onNodeWithText("Save video").assertIsDisplayed(); assertTrue("${size()}", size().second >= 200 && size().second < 500) }
    @Test @Config(qualifiers = "w600dp-h190dp-land") fun `too small a window shows no player`() { show(VideoUi(video, loading = false)); rule.onNodeWithTag("youtube").assertDoesNotExist(); rule.onNodeWithText("Window too small").assertExists() }
    @Test fun `without a web view the app says so`() { available = false; show(VideoUi(video, loading = false)); rule.onNodeWithTag("youtube").assertDoesNotExist(); rule.onNodeWithText("Android System WebView is missing or switched off.").assertExists() }
    @Test fun `obstacles are told instead of opening the player`() {
        val u = mutableStateOf(VideoUi(video, VideoObstacle.EMBEDDING_OFF, loading = false)); rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { VideoContent(id, u.value, false, { retried++ }, {}, { true }) { _, _, _, m -> Box(m.testTag("youtube")) } } } }
        rule.onNodeWithText("The owner doesn't allow this video in other apps.").assertExists(); rule.onNodeWithTag("youtube").assertDoesNotExist()
        u.value = VideoUi(video, VideoObstacle.REGION, loading = false); rule.onNodeWithText("Not in your country").assertExists(); u.value = VideoUi(video, VideoObstacle.AGE_RESTRICTED, loading = false); rule.onNodeWithText("Age-restricted").assertExists()
        u.value = VideoUi(problem = VideoProblem.QUOTA, loading = false); rule.onNodeWithText(org.robolectric.RuntimeEnvironment.getApplication().getString(VideoProblem.QUOTA.message)).assertExists(); rule.onNodeWithText("Try again").performClick(); assertEquals(1, retried); rule.onNodeWithTag("youtube").assertDoesNotExist()
    }
    @Test fun `errors of the player replace it and it goes on where it was`() {
        show(VideoUi(video, loading = false)); rule.runOnIdle { report(PlayerReport(true, 1, 0, 42)) }; rule.waitForIdle(); rule.runOnIdle { report(PlayerReport(true, -1, 150, 42)) }
        rule.onNodeWithText("Only on YouTube").assertExists(); rule.onNodeWithTag("youtube").assertDoesNotExist(); rule.onNodeWithText("Try again").performClick(); rule.onNodeWithTag("youtube").assertExists(); assertEquals(42, starts.last())
        rule.runOnIdle { gone() }; rule.onNodeWithText("The player stopped").assertExists()
    }
    @Test fun `made for kids is shown`() { show(VideoUi(video.copy(madeForKids = true), loading = false)); rule.onNodeWithText("Made for kids", substring = true).assertExists() }

    @Test fun `the page is YouTube's own player and takes no foreign input`() {
        val h = YouTubePage.html(id, 42); assertTrue("https://www.youtube.com/iframe_api" in h); assertTrue("videoId:'$id'" in h); assertTrue("start:42" in h)
        listOf("controls:0", "googlevideo", "nocookie", "Android.", "position:absolute").forEach { assertFalse(it, it in h) }
        listOf("", "abc", "M7lc1UVf-VE'", "');alert(1)//", "M7lc1UVf VE").forEach { bad -> assertFalse(YouTubePage.isId(bad)); assertThrows(IllegalArgumentException::class.java) { YouTubePage.html(bad, 0) } }
        assertEquals("https://com.sonivo.audio", YouTubePage.origin("com.sonivo.audio"))
    }
    @Test fun `reports of the page are read strictly`() {
        assertEquals(PlayerReport(true, 1, 0, 12), PlayerReport.parse("\"1,1,0,12,0\"")); assertTrue(PlayerReport.parse("\"0,-1,0,0,1\"")!!.failedToLoad); assertEquals(101, PlayerReport.parse("\"1,-1,101,0,0\"")!!.error)
        listOf(null, "null", "\"\"", "\"1,2\"", "\"a,b,c,d,e\"").forEach { assertNull(PlayerReport.parse(it)) }
    }
    @Test fun `words of a title become searches`() { assertEquals(listOf("Tum Hi Ho", "Aashiqui 2", "Arijit Singh", "Label"), suggestions(video)); assertTrue(suggestions(video.copy(title = "", channelTitle = "")).isEmpty()) }
}
