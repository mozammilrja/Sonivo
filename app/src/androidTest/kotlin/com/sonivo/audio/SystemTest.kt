package com.sonivo.audio

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import com.sonivo.service.playback.PlaybackService
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The parts that live outside the app's own window. */
class SystemTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    @Before fun setUp() { device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset(); rule.waitFor(hasTestTag("cover")) }
    private fun playSeries(id: String) { val t = runBlocking { app.catalog().ensureTracks(id).getOrThrow(); app.catalog().tracks(id).first() }; onMain { app.player().play(t, 0, t[0].seriesTitle) }; until("playing") { app.bridge().nowPlaying.value?.let { it.isPlaying && it.track.seriesId == id } == true } }

    /** Speaks to the service like Android Auto does. */
    @Test fun androidAutoBrowsesSearchesAndPlays() {
        fun <T> main(f: () -> T): T { var r: T? = null; onMain { r = f() }; return r!! }
        val browser = main { MediaBrowser.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync() }.get(10, TimeUnit.SECONDS)
        fun children(id: String): List<MediaItem> = main { browser.getChildren(id, 0, 100, null) }.get(10, TimeUnit.SECONDS).value!!
        try {
            val root = main { browser.getLibraryRoot(null) }.get(10, TimeUnit.SECONDS).value!!
            assertEquals(listOf("Home", "Hindi", "English", "Library"), children(root.mediaId).map { it.mediaMetadata.title.toString() })
            assertTrue(children("home").size > 5); assertTrue(children("library").size >= 3)
            val episodes = children(children("hindi").first().mediaId); assertTrue(episodes.size > 50); assertNotNull(episodes[0].mediaMetadata.artworkUri)
            onMain { browser.setMediaItem(episodes[1]); browser.prepare(); browser.play() }; until("plays the chosen episode in its series") { main { browser.isPlaying && browser.mediaItemCount == 91 && browser.currentMediaItemIndex == 1 } }
            main { browser.search("bamboo", null) }.get(10, TimeUnit.SECONDS); assertTrue(main { browser.getSearchResult("bamboo", 0, 20, null) }.get(10, TimeUnit.SECONDS).value!!.isNotEmpty())
            // "Play … on Sonivo" by voice
            onMain { browser.setMediaItem(MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery("whirling heart").build()).build()); browser.prepare(); browser.play() }
            until("voice request") { app.bridge().nowPlaying.value?.let { it.isPlaying && it.track.seriesId == "whirling-heart" } == true }
        } finally { onMain { browser.pause(); browser.release() } }
    }

    @Test fun offlineShowsDownloads() {
        val t = runBlocking { app.catalog().ensureTracks("bamboo-silence"); app.catalog().tracks("bamboo-silence").first().first() }
        runBlocking { app.downloads().enqueue(listOf(t.id)) }; until("downloaded", 40_000) { runBlocking { app.downloads().status(t.id).first() }?.status == DownloadStatus.COMPLETED }
        try {
            device.executeShellCommand("svc wifi disable"); device.executeShellCommand("svc data disable"); rule.go(Route.Home); rule.waitFor(hasText("These are saved on this phone."), 30_000); shot("s04_offline")
            rule.onAllNodesWithText(t.title).onFirst().performClick(); until("plays offline") { app.player().state.value.isPlaying }
        } finally { device.executeShellCommand("svc wifi enable"); device.executeShellCommand("svc data enable") }
        rule.waitFor(hasTestTag("cover"), 40_000)
        onMain { app.player().togglePlay() }
    }

    /** Real taps on the lock screen, which must stay locked. */
    @Test fun lockScreenButtons() {
        playSeries("bamboo-silence"); val keyguard = context.getSystemService(android.app.KeyguardManager::class.java)
        device.sleep(); Thread.sleep(1_500); device.wakeUp(); until("locked", 5_000) { keyguard.isKeyguardLocked }
        // Android 10 shows the notification's own labels ("Seek to next item").
        fun button(name: String) = device.wait(Until.findObject(By.desc(java.util.regex.Pattern.compile("(?i)($name|seek to $name item)"))), 8_000) ?: throw AssertionError("No $name button on the lock screen")
        val pause = button("Pause"); shot("s13_lock_screen"); pause.click(); until("paused") { app.bridge().nowPlaying.value?.isPlaying == false }
        button("Play").click(); until("plays") { app.bridge().nowPlaying.value?.isPlaying == true }
        val first = app.bridge().nowPlaying.value!!.track.id; button("Next( track)?|seek to next item").click(); until("next") { app.bridge().nowPlaying.value!!.track.id != first }
        assertTrue("still locked", keyguard.isKeyguardLocked); button("Pause").click(); device.executeShellCommand("wm dismiss-keyguard")
    }

    /** What anyone with log access could read. */
    /** Unlike the test with the lock screen, this one can also run on somebody's phone. */
    @Test fun notificationControls() {
        playSeries("ashtavakra"); device.pressHome(); device.openNotification(); fun button(d: String) = device.wait(Until.findObject(By.desc(d)), 10_000) ?: throw AssertionError("no button \"$d\" in the notification")
        try { button("Pause").click(); until("paused") { app.bridge().nowPlaying.value?.isPlaying == false }; button("Play").click(); until("plays") { app.bridge().nowPlaying.value?.isPlaying == true } } finally { device.pressBack(); device.pressHome() }
    }

    @Test fun logsContainNoTitles() {
        device.executeShellCommand("logcat -c"); playSeries("ashtavakra"); runBlocking { app.library().addSearch("geheimsuche"); app.catalog().search("geheimsuche", 5) }; Thread.sleep(1_500); onMain { app.player().togglePlay() }
        val own = device.executeShellCommand("logcat -d --pid=${android.os.Process.myPid()}").lines()
        val leaks = own.filter { l -> listOf("महाक्रांति", "Mahakranti", "ashtavakra", "geheimsuche").any { it in l } && "TestRunner" !in l }
        assertTrue("log lines with listening data: $leaks", leaks.isEmpty())
    }

    /** Asks Android's audio server which effects really run. */
    @Test fun equalizerAndLevellingReachTheAudioServer() {
        // Only running effects: Android also lists what is merely loaded, and, with a dash in front, what ran earlier.
        fun active(type: String) = Regex("Effect ID \\d+:(?:(?!Effect ID)[\\s\\S]){0,900}?$type", RegexOption.IGNORE_CASE).containsMatchIn(device.executeShellCommand("dumpsys media.audio_flinger").lines().filterNot { it.startsWith("-") }.joinToString("\n"))
        val eq = "0bed4300-ddd6-11db-8f34-0002a5d5c51b"; val dynamics = "7261676f-6d75-7369-6364-28e2fd3ac39e"
        playSeries("ashtavakra"); runBlocking { app.settings().update { it.copy(eqEnabled = true, normalizeVolume = true) } }
        until("equalizer active", 8_000) { active(eq) }
        until("levelling active", 8_000) { active(dynamics) }
        Thread.sleep(1_000); assertTrue("still plays with effects", app.bridge().nowPlaying.value!!.isPlaying)
        runBlocking { app.settings().update { it.copy(eqEnabled = false, normalizeVolume = false) } }; until("effects gone", 8_000) { !active(dynamics) && !active(eq) }; assertTrue(app.bridge().nowPlaying.value!!.isPlaying); onMain { app.player().togglePlay() }
    }

    @Test fun widgetsShowAndControlPlayback() {
        org.junit.Assume.assumeTrue("the launcher of Android 10 doesn't finish the placement in this test", android.os.Build.VERSION.SDK_INT >= 30)
        val manager = AppWidgetManager.getInstance(context)
        playSeries("ashtavakra")
        for (r in listOf("CompactWidgetReceiver", "LargeWidgetReceiver")) {
            val name = ComponentName(context, "com.sonivo.service.widget.$r")
            if (manager.getAppWidgetIds(name).isEmpty()) {
                onMain { rule.activity.let { manager.requestPinAppWidget(name, null, null) } }
                val add = device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("Add (to home screen|automatically)", java.util.regex.Pattern.CASE_INSENSITIVE))), 8_000); assertNotNull("launcher offers to add the widget", add); add.click()
                until("widget placed") { manager.getAppWidgetIds(name).isNotEmpty() }
            }
        }
        device.pressHome(); device.waitForIdle(); 
        // The launcher may have put them on its second page.
        if (!device.wait(Until.hasObject(By.text("NOW PLAYING")), 3_000)) device.swipe(device.displayWidth * 9 / 10, device.displayHeight / 2, device.displayWidth / 10, device.displayHeight / 2, 20)
        assertTrue(device.wait(Until.hasObject(By.text("NOW PLAYING")), 10_000)); Thread.sleep(1500); shot("s14_s15_widgets")
        device.findObject(By.desc("Pause")).click(); until("paused by the widget") { app.bridge().nowPlaying.value?.isPlaying == false }
        assertTrue(device.wait(Until.hasObject(By.text("SONIVO")), 8_000))
    }
}
