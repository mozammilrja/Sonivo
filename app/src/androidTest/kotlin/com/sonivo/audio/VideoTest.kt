package com.sonivo.audio

import android.content.Context
import android.media.AudioManager
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import com.sonivo.feature.video.PlayerReport
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The answers of the Data API are prepared here, because it needs the owner's key. The player is the real one from youtube.com, with the
 * video that Google uses in the documentation of the IFrame Player API.
 */
private class PreparedVideos : VideoSource {
    val asked = CopyOnWriteArrayList<String>()
    override val access = ProviderAccess.Ready
    override val topics = listOf(VideoTopic("Rock", "rock songs", 0xFF1E3264))
    override fun query(section: HomeSectionType) = "more"
    private fun v(id: String, title: String) = Video(id, title, "UCtest", "Test channel", null, 200_000, 1_700_000_000_000)
    override suspend fun section(type: HomeSectionType, region: String, page: String?): VideoPage { asked += type.name; if (type == HomeSectionType.HINDI) throw VideoException(VideoProblem.QUOTA); return VideoPage(listOf(v(SAMPLE, "Player sample $type"), v("${type.ordinal.toString().padStart(2, '0')}aaaaaaaaa", "Second $type"))) }
    override suspend fun artists() = listOf(VideoChannel("UCtest", "Test channel", null, "", "UUtest"))
    override suspend fun search(query: String, region: String, language: String?, page: String?): VideoPage { asked += "search $query ${page ?: 1}"; return VideoPage(listOf(v(if (page == null) SAMPLE else "bbbbbbbbbbb", "Found $query ${page ?: 1}")), if (page == null) "2" else null) }
    override suspend fun videos(ids: List<String>) = ids.map { if (it == "blockedaaaa") v(it, "Blocked").copy(embeddable = false) else v(it, "Player sample") }
    override suspend fun channel(id: String) = artists().first()
    override suspend fun uploads(channel: VideoChannel, page: String?) = VideoPage(listOf(v(SAMPLE, "Upload")))
    override suspend fun playlists(channelId: String) = listOf(VideoPlaylist("PLx", "Best of", "Test channel", null, 1))
    override suspend fun labelPlaylists() = playlists("")
    override suspend fun searchChannels(query: String): List<VideoChannel> { asked += "channels $query"; return artists() }
    override suspend fun searchPlaylists(query: String): List<VideoPlaylist> { asked += "playlists $query"; return playlists("") }
    override suspend fun playlist(id: String, page: String?) = VideoPage(listOf(v(SAMPLE, "In the playlist")))
    companion object { const val SAMPLE = "M7lc1UVf-VE" }
}

class VideoTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val source = PreparedVideos()
    private val audio get() = ApplicationProvider.getApplicationContext<Context>().getSystemService(AudioManager::class.java)

    @Before fun setUp() { device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset(); app.videoSource().fake = source; runBlocking { app.videos().switchOff(); app.settings().update { it.copy(providerChoices = emptyMap()) } } }
    @After fun stop() { onMain { if (app.player().state.value.isPlaying) app.player().togglePlay() }; runBlocking { app.videos().saved().first().forEach { app.videos().setSaved(it.first, false) }; app.videos().switchOff() }; app.videoSource().fake = null }

    private fun agree() = runBlocking { app.videos().agree() }
    private fun web(v: View = rule.activity.window.decorView): WebView? = when (v) { is WebView -> v; is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { web(v.getChildAt(it)) }; else -> null }
    private fun report(w: WebView?): PlayerReport? { val done = CountDownLatch(1); var r: PlayerReport? = null; onMain { w?.evaluateJavascript("sonivoReport()") { r = PlayerReport.parse(it); done.countDown() } ?: done.countDown() }; done.await(3, TimeUnit.SECONDS); return r }
    private fun report(): PlayerReport? { var w: WebView? = null; onMain { w = web() }; return report(w) }
    private fun home(text: String) { rule.waitFor(hasTestTag("home")); rule.onNodeWithTag("home").performScrollToNode(hasText(text)); rule.waitForIdle() }
    /** Old virtual devices have a WebView that YouTube no longer supports. */
    private fun webViewVersion() = WebView.getCurrentWebViewPackage()?.versionName.orEmpty().substringBefore('.').toIntOrNull() ?: 0

    @Test fun homeAsksFirstThenShowsShelves() {
        rule.go(Route.Home); home("Add music videos from YouTube?"); Thread.sleep(800); assertTrue("asked before agreeing: ${source.asked}", source.asked.isEmpty()); shot("v01_consent")
        rule.onNodeWithTag("home").performScrollToNode(hasText("Agree and continue")); rule.onNodeWithText("Agree and continue").performClick(); home("Popular music videos in India"); rule.waitFor(hasText("Player sample POPULAR")); shot("v02_home")
        // Home shows a few languages; the others wait in the Videos section.
        assertFalse("MARATHI" in source.asked); rule.onNodeWithTag("home").performScrollToIndex(0); rule.section("Videos"); rule.waitFor(hasText("Player sample POPULAR")); shot("v03_videos"); home("Hindi music"); rule.waitFor(hasText(VideoProblem.QUOTA.message)); home("Punjabi music"); rule.waitFor(hasText("Player sample PUNJABI"))
        rule.onNodeWithTag("home").performScrollToIndex(0); rule.section("Tamil"); rule.waitFor(hasText("Player sample TAMIL")); rule.onNodeWithText("Player sample POPULAR").assertDoesNotExist(); shot("v04_tamil")
        val before = source.asked.size; rule.section("Punjabi"); rule.waitFor(hasText("Player sample PUNJABI")); assertEquals("filtering costs nothing", before, source.asked.size)
    }

    @Test fun searchKeepsYouTubeApart() {
        agree(); rule.go(Route.SearchQuery()); rule.onNodeWithTag("search_field").performTextInput("ashtavakra"); rule.waitFor(hasText("ashtavakra mahageeta")); assertTrue("typing must not search YouTube", source.asked.none { it.startsWith("search") })
        rule.onNodeWithTag("search_field").performImeAction(); rule.waitFor(hasText("YouTube videos")); rule.waitFor(hasText("Found ashtavakra 1")); rule.onNodeWithTag("search_results").performScrollToNode(hasText("Top result")); shot("v05_search")
        rule.onNode(hasText("Artists") and isSelectable()).performScrollTo().performClick(); assertTrue("channels cost a search, so nobody asked yet", source.asked.none { it.startsWith("channels") }); rule.onNodeWithTag("search_results").performScrollToNode(hasText("Search YouTube for channels")); rule.onNodeWithText("Search YouTube for channels").performClick(); rule.waitFor(hasText("Test channel"))
        rule.onNode(hasText("Videos") and isSelectable()).performScrollTo().performClick(); rule.onNodeWithText("Show more").performClick(); rule.waitFor(hasText("Found ashtavakra 2")); assertEquals(listOf("search ashtavakra 1", "search ashtavakra 2"), source.asked.filter { it.startsWith("search") })
        rule.onNodeWithTag("search_field").performTextReplacement("xyz123"); rule.onNodeWithTag("search_field").performImeAction(); rule.waitFor(hasText("Found xyz123 1")); rule.waitFor(hasText("Nothing found in your audio sources."))
    }

    @Test fun pagesAndSavedVideos() {
        agree(); rule.go(Route.Channel("UCtest")); rule.waitFor(hasText("Upload")); rule.waitFor(hasText("Best of")); shot("v06_channel"); rule.onNodeWithText("Best of").performClick(); rule.waitFor(hasText("In the playlist"))
        rule.go(Route.Video("blockedaaaa")); rule.waitFor(hasText("The owner doesn't allow this video in other apps.")); assertNull(onUi { web() }); rule.onNodeWithText("Save video").performClick(); rule.waitFor(hasText("Saved"))
        rule.go(Route.Library); rule.waitFor(hasText("Saved videos") or hasText("Saved Videos")); rule.onAllNodes(hasText("Saved videos") or hasText("Saved Videos")).onFirst().performClick(); rule.waitFor(hasText("Blocked")); rule.onNodeWithContentDescription("Remove Blocked").performClick(); rule.waitFor(hasText("No saved videos"))
        rule.go(Route.Sources); rule.waitFor(hasText("YouTube music videos")); rule.onNodeWithText("YouTube music videos").performScrollTo(); shot("v07_sources")
        // Withdrawing the agreement removes the player's data as well.
        rule.onNodeWithText("YouTube music videos").performClick(); until("switched off") { runBlocking { app.videos().access.first() } == VideoAccess.OFF }; val cache = java.io.File(rule.activity.cacheDir, "WebView/Default/HTTP Cache/Cache_Data"); until("player cache cleared", 10_000) { cache.walk().filter { it.isFile }.sumOf { it.length() } < 300_000 }
    }
    private fun <T> onUi(f: () -> T): T { var r: T? = null; onMain { r = f() }; @Suppress("UNCHECKED_CAST") return r as T }

    @Test fun officialPlayerPlaysAndNeverUnseen() {
        assumeTrue("WebView ${webViewVersion()} is too old for YouTube", webViewVersion() >= 100)
        val tracks = runBlocking { app.catalog().ensureTracks("bamboo-silence").getOrThrow(); app.catalog().tracks("bamboo-silence").first() }
        onMain { app.player().play(tracks, 0, "Music") }; until("audio plays") { app.player().state.value.isPlaying }
        agree(); rule.go(Route.Video(PreparedVideos.SAMPLE)); until("the player is ready", 40_000) { report()?.ready == true }
        val r = report()!!; if (r.error != 0) shot("v08_player_error"); assertEquals("error of the player", 0, r.error)
        until("the video runs", 40_000) { (report()?.seconds ?: 0) >= 2 }; shot("v08_player"); assertFalse("audio and video at once", app.player().state.value.isPlaying); assertTrue("no video in the audio queue", app.player().state.value.queue.all { it.providerId != "youtube" }); assertEquals(tracks[0].id, app.player().state.value.current?.id)
        rule.onAllNodesWithTag("mini_player").assertCountEquals(0)

        // Turning the phone neither restarts the video nor shrinks it.
        val w = onUi { web() }!!; val at = report()!!.seconds; device.setOrientationLeft(); until("sideways") { onUi { rule.activity.resources.configuration.orientation } == 2 }; Thread.sleep(1_500); assertSame("the same player", w, onUi { web() }); assertTrue(report()!!.seconds >= at); shot("v09_sideways")
        assertTrue(onUi { w.height / rule.activity.resources.displayMetrics.density } >= 200); device.setOrientationNatural(); until("upright") { onUi { rule.activity.resources.configuration.orientation } == 1 }

        // Unseen means silent.
        until("still running") { report()?.playing == true }; device.pressHome(); until("activity stopped") { rule.activity.lifecycle.currentState < Lifecycle.State.STARTED }; until("silent in the background", 5_000) { !audio.isMusicActive }
        val stopped = report(w)!!.seconds; Thread.sleep(3_000); assertFalse(audio.isMusicActive); assertTrue("goes on unseen", report(w)!!.seconds - stopped <= 1)
        rule.activity.startActivity(rule.activity.packageManager.getLaunchIntentForPackage(rule.activity.packageName)); until("back") { rule.activity.lifecycle.currentState == Lifecycle.State.RESUMED }; Thread.sleep(1_000); assertFalse("doesn't start by itself", report()!!.state == 1)

        // Audio of Sonivo stops the video, and leaving the page removes the player.
        onMain { w.evaluateJavascript("p.playVideo()", null) }; until("runs again", 15_000) { report()?.state == 1 }; Thread.sleep(500); onMain { app.player().togglePlay() }; until("the video gives way") { report()?.playing == false }; until("audio goes on") { app.player().state.value.isPlaying }
        rule.go(Route.Home); until("player gone") { onUi { web() } == null }; assertTrue(app.player().state.value.isPlaying)
    }

    /** Presses YouTube's own button. The player keeps its place in the video on the way there and back. */
    @Test fun fullScreenAndBack() {
        assumeTrue("WebView ${webViewVersion()} is too old for YouTube", webViewVersion() >= 100)
        agree(); rule.go(Route.Video(PreparedVideos.SAMPLE)); until("the video runs", 40_000) { (report()?.seconds ?: 0) >= 2 }; val w = onUi { web() }!!; onMain { w.evaluateJavascript("sonivoPause()", null) }; until("paused") { report()?.state == 2 }
        // The button lies inside YouTube's page, where test tools can't look, so its place is pressed. The first press only shows the controls.
        val at = report()!!.seconds; val spot = IntArray(2).also { onMain { w.getLocationOnScreen(it) } }; fun sideways() = onUi { rule.activity.resources.configuration.orientation } == 2
        fun press(x: Float, y: Float) { device.click(spot[0] + (w.width * x).toInt(), spot[1] + (w.height * y).toInt()); Thread.sleep(900) }
        shot("v10_paused"); press(.895f, .605f); if (!sideways()) { shot("v10_pressed"); press(.895f, .605f) }
        until("landscape", 8_000) { onUi { rule.activity.resources.configuration.orientation } == 2 }; Thread.sleep(1_000); shot("v10_full_screen")
        assertFalse("system bars stay away", onUi { androidx.core.view.ViewCompat.getRootWindowInsets(rule.activity.window.decorView)!!.isVisible(androidx.core.view.WindowInsetsCompat.Type.statusBars()) })
        // Android explains full screen once, on top of everything.
        device.findObject(androidx.test.uiautomator.By.text("Got it"))?.click(); Thread.sleep(500)
        device.pressBack(); until("back on the page", 8_000) { onUi { rule.activity.requestedOrientation } == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }; Thread.sleep(1_000); rule.waitFor(hasText("Save video"), 8_000); assertSame(w, onUi { web() }); assertTrue(report()!!.seconds >= at)
    }
}
