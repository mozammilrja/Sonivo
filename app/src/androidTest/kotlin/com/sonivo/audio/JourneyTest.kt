package com.sonivo.audio

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class JourneyTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val player get() = app.player()
    private val state get() = player.state.value

    @Before fun setUp() { device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset(); rule.answerWelcome(); rule.waitFor(hasTestTag("cover")) }
    @After fun stop() { app.provider().failStreams = false; onMain { player.togglePlay().takeIf { state.isPlaying } } }

    private fun position(): Long { var p = 0L; runBlocking { p = player.position.first() }; return p }
    private fun series(id: String): List<AudioTrack> = runBlocking { app.catalog().ensureTracks(id).getOrThrow(); app.catalog().tracks(id).first() }
    private fun play(id: String, index: Int = 0) { val t = series(id); onMain { player.play(t, index, t[0].seriesTitle) }; until("playing $id") { state.isPlaying && state.current?.id == t[index].id } }

    /** The critical journey of the specification, including the lock screen. */
    @Test fun criticalJourney() {
        rule.onNodeWithText("Search").performClick(); rule.waitFor(hasText("Categories")); rule.onNodeWithText("Hindi discourses").performClick()
        rule.waitFor(hasText("To discover")); rule.onAllNodesWithText("अष्टावक्र महागीता").onFirst().performClick()
        rule.waitFor(hasText("साक्षी भाव ही धर्म है")); rule.onAllNodesWithText("साक्षी भाव ही धर्म है").onFirst().performClick()
        until("playback") { state.isPlaying && state.current?.id == "ashtavakra-2" }
        rule.onNode(hasText("Home") and isSelectable()).performClick(); rule.waitFor(hasTestTag("home")); rule.onNodeWithTag("home").performScrollToNode(hasText("Recently played"))
        rule.onNodeWithTag("mini_player").assertIsDisplayed(); rule.onNodeWithContentDescription("Pause").performClick(); until("paused by mini player") { !state.isPlaying }
        rule.onNodeWithContentDescription("Play").performClick(); until("resumed") { state.isPlaying }
        // Lock the device: playback must go on without the activity, and the media notification must control it.
        device.sleep(); until("activity stopped") { rule.activity.lifecycle.currentState < Lifecycle.State.STARTED }
        until("widgets and lock screen know it plays", 5_000) { app.bridge().nowPlaying.value?.isPlaying == true }; Thread.sleep(1500)
        // Android 11 and 12 play a click when they lock and ask for silence meanwhile. Speech pauses for it, as Android recommends, and must come back alone.
        until("sound goes on with the screen off", 8_000) { audioActive() && app.bridge().nowPlaying.value?.isPlaying == true }; repeat(6) { Thread.sleep(500); assertTrue("sound stays on with the screen off", audioActive()) }
        device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); device.pressHome(); device.openNotification()
        val pause = device.wait(Until.findObject(By.desc("Pause")), 8_000); assertNotNull("media notification with a pause button", pause); shot("s12_notification")
        device.findObject(By.desc("Pause")).click(); // looked up again: the system redraws the panel while it opens
        until("paused from the notification") { app.bridge().nowPlaying.value?.isPlaying == false }
        device.pressBack(); rule.activity.startActivity(rule.activity.packageManager.getLaunchIntentForPackage(rule.activity.packageName))
        until("activity resumed") { rule.activity.lifecycle.currentState == Lifecycle.State.RESUMED }; until("reconnected") { state.current?.id == "ashtavakra-2" }
        rule.onNodeWithContentDescription("Play").performClick(); until("resumed after reopening") { state.isPlaying }; assertTrue(position() > 500)
    }
    private fun audioActive() = ApplicationProvider.getApplicationContext<Context>().getSystemService(AudioManager::class.java).isMusicActive

    @Test fun seekSpeedAndTransport() {
        play("ashtavakra"); onMain { player.seekTo(60_000) }; until("seek") { position() in 60_000..65_000 }
        onMain { player.seekBy(PlaybackRules.FORWARD_MS) }; until("forward") { position() in 90_000..96_000 }; onMain { player.seekBy(-PlaybackRules.REWIND_MS) }; until("rewind") { position() in 75_000..82_000 }
        onMain { player.setSpeed(2f) }; until("speed") { state.speed == 2f }; val a = position(); Thread.sleep(2_000); assertTrue("moves twice as fast", position() - a > 3_000)
        onMain { player.next() }; until("next") { state.current?.number == 2 }; onMain { player.previous() }; until("previous") { state.current?.number == 1 }
        play("bamboo-silence"); assertEquals("music ignores the discourse speed", 1f, state.speed)
        device.executeShellCommand("input keyevent ${KeyEvent.KEYCODE_MEDIA_PAUSE}"); until("headset pause") { !state.isPlaying }
        device.executeShellCommand("input keyevent ${KeyEvent.KEYCODE_MEDIA_PLAY}"); until("headset play") { state.isPlaying }
    }

    @Test fun queueAndAutomaticAdvance() {
        play("dynamic", 2); onMain { player.addToQueue(series("bamboo-silence").take(1)) }; until("queued") { state.upNext.firstOrNull()?.id == "bamboo-silence-1" }
        onMain { player.moveQueueItem(3, 4) }; until("moved") { state.queue[4].id == "bamboo-silence-1" }; onMain { player.moveQueueItem(4, 3) }; until("moved back") { state.queue[3].id == "bamboo-silence-1" }
        onMain { player.seekTo(28_500) }; until("advanced by itself", 10_000) { state.current?.id == "bamboo-silence-1" && state.isPlaying }
        assertTrue(runBlocking { app.library().history().first() }.first { it.track.id == "dynamic-3" }.completed)
        onMain { player.clearUpNext() }; until("cleared") { state.upNext.isEmpty() }; onMain { player.cycleRepeat() }; until("repeat") { state.repeat == RepeatSetting.ALL }
        onMain { player.cycleRepeat(); player.cycleRepeat(); player.toggleShuffle() }; until("shuffle") { state.shuffle && state.repeat == RepeatSetting.OFF }; onMain { player.toggleShuffle() }
    }

    @Test fun crossfadeOverlapsMusicButNotDiscourses() {
        runBlocking { app.settings().update { it.copy(crossfadeSec = 4) } }; play("bamboo-silence", 1); val length = state.durationMs
        onMain { player.seekTo(length - 9_000) }; until("both audible", 12_000) { app.bridge().crossfading.value }
        until("already on the next track") { state.current?.id == "bamboo-silence-3" && state.isPlaying }; Thread.sleep(1_000); assertTrue("still overlapping", app.bridge().crossfading.value)
        val streams = ApplicationProvider.getApplicationContext<Context>().getSystemService(AudioManager::class.java).activePlaybackConfigurations.count { it.audioAttributes.usage == android.media.AudioAttributes.USAGE_MEDIA }; assertTrue("Android plays $streams streams", streams >= 2); assertTrue(position() in 500..3_000)
        assertTrue(runBlocking { app.library().history().first() }.first { it.track.id == "bamboo-silence-2" }.completed)
        until("over", 6_000) { !app.bridge().crossfading.value }; assertTrue(state.isPlaying); assertEquals("bamboo-silence-3", state.current?.id)
        // Pausing in the middle must silence both.
        onMain { player.skipToQueueIndex(1); player.seekTo(length - 9_000) }; until("again", 12_000) { app.bridge().crossfading.value }; onMain { player.togglePlay() }; until("both stopped") { !state.isPlaying && !app.bridge().crossfading.value }
        play("ashtavakra", 2); onMain { player.seekTo(24_000) }; until("next discourse", 12_000) { assertFalse(app.bridge().crossfading.value); state.current?.number == 4 }
    }

    @Test fun catalogLanguagesCanBeSwitched() {
        rule.go(Route.Appearance); rule.onNodeWithText("Hindi (हिन्दी)").performScrollTo().performClick(); rule.go(Route.Home); rule.section("Podcasts"); rule.waitUntil(5_000) { rule.onAllNodesWithText("In Hindi").fetchSemanticsNodes().isEmpty() }; assertTrue(runBlocking { app.catalog().search("गीता", 5) }.getOrThrow().series.isEmpty())
        rule.go(Route.Appearance); rule.onNodeWithText("English titles of your audio sources").performScrollTo().performClick(); assertTrue("one language always stays on", runBlocking { app.settings().settings.first() }.showEnglish)
        rule.onNodeWithText("Hindi (हिन्दी)").performScrollTo().performClick(); rule.go(Route.Home); rule.waitFor(hasText("In Hindi"))
    }

    @Test fun sleepTimers() {
        play("dynamic", 2); onMain { player.sleepAtEndOfTrack(); player.seekTo(28_500) }; until("stops at the end") { !state.isPlaying && position() > 29_500 }; until("timer used up") { player.sleepTimer.value == SleepTimerState.Off }; assertEquals("dynamic-3", state.current?.id); assertEquals(SleepTimerState.Off, player.sleepTimer.value)
        play("dynamic"); onMain { app.bridge().sleepTimer.value = SleepTimerState.Until(System.currentTimeMillis() + 2_000, 5) }; until("stops by the clock", 6_000) { !state.isPlaying }; assertEquals(SleepTimerState.Off, player.sleepTimer.value)
    }

    @Test fun autoplayOffStopsAfterTheTrack() { runBlocking { app.settings().update { it.copy(autoplayNext = false) } }; play("dynamic", 2); onMain { player.seekTo(28_500) }; until("stopped") { !state.isPlaying && position() > 29_500 }; Thread.sleep(1_500); assertFalse(state.isPlaying); assertEquals("dynamic-3", state.current?.id) }

    @Test fun brokenStreamShowsErrorAndRecovers() {
        app.provider().failStreams = true; val t = series("zen-manifesto"); onMain { player.play(t, 0, "Zen") }; rule.go(Route.NowPlaying)
        until("buffering while retrying") { state.isBuffering }; rule.waitFor(hasText("Buffering", substring = true)); rule.onNodeWithTag("play_pause").assert(hasContentDescription("Buffering")); shot("s05_buffering"); until("error", 40_000) { state.error != null }; rule.waitFor(hasText("Couldn't play this track")); shot("s06_error")
        app.provider().failStreams = false; rule.onNodeWithText("Try again").performClick(); until("recovered") { state.isPlaying }
    }

    @Test fun downloadsPlayWithoutTheProvider() {
        val t = series("kundalini").first(); runBlocking { app.downloads().enqueue(listOf(t.id)) }; until("downloaded", 40_000) { runBlocking { app.downloads().status(t.id).first() }?.status == DownloadStatus.COMPLETED }
        rule.waitFor(hasText("is downloaded", substring = true)); shot("s08_download_completed")
        assertTrue(File(runBlocking { app.downloads().localPath(t.id) }!!).length() > 100_000); app.provider().failStreams = true; play("kundalini"); Thread.sleep(1_500); assertNull(state.error); assertTrue(position() > 500)
    }

    @Test fun searchLikeAndPlaylist() {
        rule.go(Route.SearchQuery()); rule.onNodeWithTag("search_field").performTextInput("ashtavakra"); rule.waitFor(hasText("ashtavakra mahageeta")); shot("008_suggestions"); rule.onNodeWithTag("search_field").performImeAction(); rule.waitFor(hasText("Top result")); shot("009_results")
        rule.onNodeWithTag("search_field").performTextReplacement("xyz123"); rule.onNodeWithTag("search_field").performImeAction(); rule.waitFor(hasText("Couldn't find \"xyz123\"")); shot("s03_no_results")
        rule.go(Route.CreatePlaylist("bamboo-silence-1")); rule.onNodeWithContentDescription("Playlist name").performTextInput("Evening Silence"); shot("030_create"); rule.onNodeWithText("Create").performClick(); rule.waitFor(hasText("Playlist \"Evening Silence\" created"))
        val p = runBlocking { app.playlists().playlists().first() }.single(); assertEquals(1, p.trackCount)
        rule.go(Route.EditPlaylist(p.id)); rule.onNodeWithContentDescription("Playlist name").performTextReplacement("Night"); rule.onNodeWithText("Save").performClick(); until("renamed") { runBlocking { app.playlists().playlist(p.id).first() }?.name == "Night" }
    }

    /** Reported by the owner: gestures did nothing. */
    @Test fun gesturesInPlayerAndHome() {
        val t = runBlocking { app.catalog().ensureTracks("bamboo-silence").getOrThrow(); app.catalog().tracks("bamboo-silence").first() }; onMain { app.player().play(t, 1, "Bamboo Silence") }; until("plays") { state.isPlaying }
        rule.go(Route.NowPlaying); rule.onNodeWithTag("player_cover").performTouchInput { swipeLeft() }; rule.waitForIdle(); until("next track") { state.current?.id == t[2].id }; rule.onNodeWithTag("player_cover").performTouchInput { swipeRight() }; rule.waitForIdle(); until("previous track") { state.current?.id == t[1].id }
        // Pulled down a little, the page behind shows; let go, the player returns.
        rule.onNodeWithTag("player_cover").performTouchInput { down(center); repeat(6) { moveBy(androidx.compose.ui.geometry.Offset(0f, 40f), 30) } }; shot("g01_pulled"); rule.onNodeWithTag("player_cover").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, -180f), 200); up() }; rule.waitForIdle(); rule.onNodeWithTag("player_cover").assertIsDisplayed()
        rule.onNodeWithTag("player_cover").performTouchInput { down(center); repeat(5) { moveBy(androidx.compose.ui.geometry.Offset(-60f, 0f), 30) } }; shot("g02_cover"); rule.onNodeWithTag("player_cover").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(280f, 0f), 300); up() }; rule.waitForIdle(); assertEquals(t[1].id, state.current?.id)
        rule.onNodeWithTag("player_cover").performTouchInput { swipeDown() }; rule.waitFor(hasTestTag("mini_player")); rule.onNodeWithTag("mini_player").performTouchInput { swipeUp(startY = bottom, endY = bottom - 400f) }; rule.waitFor(hasTestTag("player_cover")); device.pressBack()
        // The bars below a page over the whole screen feel nothing: a tap between two buttons of the queue stays in the queue.
        rule.go(Route.Queue); rule.waitFor(hasText("Now playing")); val d = device; for (x in listOf(.17f, .34f, .66f, .83f)) { d.click((d.displayWidth * x).toInt(), (d.displayHeight * .945f).toInt()); rule.waitForIdle() }; rule.onNodeWithText("Now playing").assertIsDisplayed()
        // A flick on a player that is leaving doesn't take another page with it, and "back" still works.
        rule.go(Route.Library); rule.go(Route.Liked); rule.go(Route.NowPlaying); rule.onNodeWithTag("player_cover").performTouchInput { swipeDown(durationMillis = 120) }; d.swipe(d.displayWidth / 2, d.displayHeight / 2, d.displayWidth / 2, d.displayHeight * 3 / 4, 8); rule.waitForIdle(); Thread.sleep(500); rule.onNodeWithTag("player_cover").assertDoesNotExist(); assertTrue(rule.texts().contains("Liked")); device.pressBack(); rule.waitFor(hasTestTag("library"))
        rule.home(); rule.onNodeWithTag("home").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .8f, height * .15f), androidx.compose.ui.geometry.Offset(width * .2f, height * .15f), 200) }; rule.waitForIdle(); rule.onNode(hasText("Music") and isSelectable()).assertIsSelected()
    }
}
