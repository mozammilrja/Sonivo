package com.sonivo.audio

import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Real audio from the real internet, through the app's own screens. Needs a connection; results are logged under "SonivoOnline". */
class OnlineTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val player get() = app.player()
    private val state get() = player.state.value
    private fun say(s: String) = Log.i("SonivoOnline", s)
    private fun position(): Long = runBlocking { player.position.first() }

    private fun use(vararg on: String) = runBlocking {
        app.settings().update { it.copy(providerChoices = SAMPLE_ONLY + ("mock" to false) + on.associateWith { true }) }
        val began = System.currentTimeMillis(); app.catalog().refresh().getOrThrow()
        // The Archive is sometimes too slow for one of its shelves, which the app then leaves out until the next sync.
        repeat(3) { if ("archive" in on && app.catalog().seriesInCategory("english").first().none { it.providerId == "archive" }) { say("English shelf missing, again"); app.catalog().refresh() } }
        if ("archive" in on) say("shelves after ${System.currentTimeMillis() - began} ms: " + listOf("hindi", "english", "music", "meditation", "philosophy").map { c -> c to app.catalog().seriesInCategory(c).first().count { it.providerId == "archive" } }); say("sources: " + app.catalog().sources.first().filter { it.enabled }.joinToString { "${it.info.name} ${it.health} ${it.detail}" })
    }
    @Before fun setUp() { device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset() }
    @After fun tearDown() { onMain { if (state.isPlaying) player.togglePlay() }; reset() }

    private fun hear(what: String, ms: Long = 40_000) { until("$what plays", ms) { state.error?.let { throw AssertionError("$what: $it") }; state.isPlaying && position() > 2_000 }; say("playing: $what · ${state.current!!.title} at ${position()} ms of ${state.durationMs}") }

    @Test fun archiveFromSearchToBackground() {
        use("archive"); rule.go(Route.Home); rule.waitFor(hasTestTag("cover"), 30_000); assertTrue(runBlocking { app.catalog().series().first() }.none { it.providerId == "mock" }); Thread.sleep(2_500); shot("online_home")
        rule.go(Route.SearchQuery()); rule.onNodeWithTag("search_field").performTextInput("sherlock holmes"); rule.onNodeWithTag("search_field").performImeAction(); rule.waitFor(hasText("Top result"), 30_000); Thread.sleep(1_500); shot("online_search")
        rule.waitFor(hasText("Internet Archive", substring = true)); rule.onAllNodesWithText("The Adventures of Sherlock Holmes").onFirst().performClick()
        rule.waitFor(hasText("A Scandal in Bohemia"), 30_000); Thread.sleep(1_500); shot("online_series"); rule.onAllNodesWithText("A Scandal in Bohemia").onFirst().performClick(); hear("Archive audiobook")
        rule.go(Route.NowPlaying); rule.waitFor(hasText("Internet Archive", substring = true)); shot("online_player"); assertEquals("archive", state.current!!.providerId); assertTrue(state.durationMs > 60_000)
        onMain { player.seekTo(120_000) }; until("seeks in the stream", 30_000) { state.isPlaying && position() in 120_000..135_000 }; onMain { player.next() }; until("next chapter", 30_000) { state.current!!.number == 2 && state.isPlaying }
        device.pressHome(); Thread.sleep(4_000); until("sound in the background", 30_000) { app.bridge().nowPlaying.value!!.isPlaying }; val files = rule.activity.filesDir.walk().filter { it.isFile && it.length() > 1_000_000 }.toList(); assertTrue("audio on disk: $files", files.isEmpty()); val kept = rule.activity.cacheDir.walk().filter { it.isFile && "coil3_disk_cache" !in it.path /* covers; its client refuses audio */ && "/WebView/" !in it.path /* the script of YouTube's player */ }.filter { it.length() > 1_000_000 }.map { it.path }.toList(); assertTrue("audio in the cache: $kept", kept.isEmpty()); assertFalse(java.io.File(rule.activity.cacheDir, "stream").exists())
    }

    @Test fun archiveMusicWithLicence() {
        use("archive"); val album = runBlocking { app.catalog().seriesInCategory("music").first() }.first(); rule.go(Route.Series(album.id)); rule.waitFor(hasContentDescription("Play") and hasClickAction(), 30_000)
        val tracks = runBlocking { app.catalog().ensureTracks(album.id).getOrThrow(); app.catalog().tracks(album.id).first() }; onMain { player.play(tracks, 0, album.title) }; hear("Archive music")
        assertTrue(state.current!!.rights.licence, state.current!!.rights.licence.startsWith("CC ") || "Public" in state.current!!.rights.licence); until("history") { runBlocking { app.library().history().first() }.isNotEmpty() }; assertFalse(state.current!!.downloadable)
    }

    /** What a new listener sees: real releases of the last days, songs that sound, and the same again without another download. */
    @Test fun newMusicAppearsAndPlays() {
        use("archive", "radio"); rule.go(Route.Home); rule.home(); val new = runBlocking { app.catalog().seriesInCategory(CategoryIds.NEW).first() }; val age = (System.currentTimeMillis() - new.first().publishedAt) / 86_400_000
        say("new releases ${new.size}, newest $age days old: ${new.take(3).map { it.title }}"); assertTrue(new.size >= 10 && age <= 7); assertTrue(new.none { it.providerId == "mock" })
        rule.onNodeWithTag("home").performScrollToNode(hasText("New releases")); shot("d01_new_releases"); until("songs", 60_000) { runBlocking { app.catalog().firstTracks(CategoryIds.NEW, 8).first() }.size >= 3 }
        rule.onNodeWithTag("home").performScrollToNode(hasText("New songs")); shot("d02_new_songs"); val songs = runBlocking { app.catalog().firstTracks(CategoryIds.NEW, 8).first() }; assertTrue(songs.all { it.durationMs in 1..900_000 })
        val albums = new.map { it.title }.toSet(); val song = songs.first { it.title !in albums } // an album may have the name of its first song
        rule.onNodeWithTag("home").performScrollToNode(hasText(song.title)); rule.onNodeWithText(song.title).performClick(); until("the tapped song", 5_000) { state.current?.id == song.id }; hear("New song"); rule.go(Route.NowPlaying); rule.waitFor(hasText("Internet Archive", substring = true)); shot("d03_new_song"); onMain { player.togglePlay() }
        rule.go(Route.Home); rule.onNodeWithTag("home").performScrollToNode(hasText("Discover by language")); shot("d04_languages"); val before = runBlocking { app.settings().settings.first().lastSyncAt }
        assertFalse("asked again at once", runBlocking { app.catalog().refreshIfOlder(60_000) }); runBlocking { app.catalog().refresh().getOrThrow() }; assertTrue(runBlocking { app.settings().settings.first().lastSyncAt } > before)
    }
    @Test fun languagesHaveStations() {
        use("radio"); rule.go(Route.Category("tamil")); rule.waitFor(hasText("Tamil")); until("stations", 30_000) { runBlocking { app.catalog().seriesInCategory("tamil").first() }.size > 5 }; rule.waitFor(hasText("Live", substring = true)); shot("d05_tamil")
        assertTrue(runBlocking { app.catalog().seriesInCategory("tamil").first() }.all { it.language == ContentLanguage.TAMIL }); val s = runBlocking { app.catalog().seriesInCategory("tamil").first() }
        var ok = false; for (x in s.take(4)) { runBlocking { app.catalog().ensureTracks(x.id) }; val t = runBlocking { app.catalog().tracks(x.id).first() }; if (t.isEmpty()) continue; onMain { player.play(t, 0, x.title) }; try { hear("Tamil radio", 20_000); ok = true; break } catch (e: AssertionError) { say("${x.title}: ${e.message}") } }; assertTrue(ok)
    }
    @Test fun podcastFoundByName() {
        use("directory"); rule.go(Route.SearchQuery()); rule.onNodeWithTag("search_field").performTextInput("ranveer show"); rule.onNodeWithTag("search_field").performImeAction(); rule.waitFor(hasText("Top result"), 30_000); Thread.sleep(1_500); rule.waitForIdle(); shot("d07_podcast_search")
        val s = runBlocking { app.catalog().search(SearchRequest("ranveer show")) }.results.series.first { it.providerId == "directory" }; rule.go(Route.Series(s.id)); runBlocking { app.catalog().ensureTracks(s.id).getOrThrow() }; val t = runBlocking { app.catalog().tracks(s.id).first() }
        say("found by name: ${s.title}, ${t.size} episodes, newest ${(System.currentTimeMillis() - t.first().publishedAt) / 86_400_000} days old"); rule.waitForIdle(); shot("d08_podcast"); onMain { player.play(t, 0, s.title) }; hear("Found podcast")
    }
    @Test fun diagnosticsNameTheReason() { use("archive"); rule.go(Route.Diagnostics); rule.waitFor(hasText("Internet Archive", substring = true)); rule.waitFor(hasText("Needs an app registration at Jamendo", substring = true)); shot("d06_diagnostics"); assertFalse(rule.texts().contains("https://")) }

    @Test fun categoryLoadsFurtherPages() { use("archive"); rule.go(Route.Category("philosophy")); rule.waitFor(hasText("All in Philosophy"), 30_000); val before = runBlocking { app.catalog().seriesInCategory("philosophy").first() }.size; runBlocking { app.catalog().loadMore("philosophy", 1).getOrThrow() }; val after = runBlocking { app.catalog().seriesInCategory("philosophy").first() }.size; say("philosophy: $before then $after titles"); assertTrue(after > before) }

    @Test fun podcastFromAddress() {
        // Left over when an earlier run was stopped.
        runBlocking { app.db().feeds().feeds().first().forEach { app.db().feeds().remove(it.url) } }
        rule.go(Route.Sources); rule.onNodeWithContentDescription("Podcast address").performScrollTo().performTextInput("feeds.npr.org/510289/podcast.xml"); rule.waitUntil(5_000) { rule.onNodeWithText("Add").isDisplayed() }; Thread.sleep(1_000); rule.onNodeWithText("Add").assertIsDisplayed().performClick(); try { until("feed added", 70_000) { runBlocking { app.db().feeds().feeds().first() }.isNotEmpty() } } catch (e: AssertionError) { rule.waitForIdle(); shot("feed_not_added"); throw AssertionError("feed not added, the page says: " + rule.texts().substringAfter("Add a podcast")) }; Thread.sleep(1_500); shot("online_sources")
        try { until("episodes listed", 45_000) { runBlocking { app.catalog().seriesInCategory("podcasts").first() }.isNotEmpty() } } catch (e: AssertionError) { shot("podcast_missing"); throw AssertionError("no podcast, the page says: " + rule.texts()) }
        val s = runBlocking { app.catalog().seriesInCategory("podcasts").first() }.first(); say("podcast: ${s.title}, ${s.trackCount} episodes"); val t = runBlocking { app.catalog().ensureTracks(s.id).getOrThrow(); app.catalog().tracks(s.id).first() }; rule.go(Route.Series(s.id)); Thread.sleep(2_000); shot("online_podcast"); onMain { player.play(t, 0, s.title) }; hear("Podcast")
        runBlocking { app.db().feeds().feeds().first().forEach { app.db().feeds().remove(it.url) } }
    }

    /** Two stations of each kind have to deliver sound that really advances. */
    @Test fun liveRadio() {
        use("radio"); runBlocking { app.catalog().loadMore("hindi", 0); app.catalog().loadMore("hindi", 1); app.catalog().loadMore("hindi", 2) }; val heard = mutableMapOf<StreamType, Int>()
        for (s in runBlocking { app.catalog().seriesInCategory("hindi").first() }.take(70)) {
            if (StreamType.HLS in heard && heard.values.all { it >= 2 } && heard.size == 2) break
            val t = runBlocking { app.catalog().ensureTracks(s.id); app.catalog().tracks(s.id).first() }.firstOrNull() ?: continue
            if ((heard[t.streamType] ?: 0) >= 2 || !t.available) continue
            onMain { player.play(listOf(t), 0, s.title) }
            val ok = runCatching { until(s.title, 15_000) { state.error == null && state.current?.id == t.id && state.isPlaying }; val from = position(); Thread.sleep(3_000); check(position() - from > 1_500) }.isSuccess
            say("station '${s.title}' ${t.streamType}: ${if (ok) "plays" else state.error ?: "no sound"}"); if (ok) { if (heard.isEmpty()) { rule.go(Route.NowPlaying); rule.waitFor(hasText("Live")); Thread.sleep(1_500); shot("online_radio") }; heard.merge(t.streamType, 1, Int::plus) }
        }
        say("stations heard: $heard"); assertTrue("$heard", (heard[StreamType.PROGRESSIVE] ?: 0) >= 2 && (heard[StreamType.HLS] ?: 0) >= 2)
    }

    /** Jumps to a part that isn't loaded while there is no network, so the player really runs dry. */
    @Test fun networkLossInTheMiddleOfAStream() {
        use("archive"); val book = runBlocking { app.catalog().seriesInCategory("english").first() }.first { "Sherlock" in it.title }; val t = runBlocking { app.catalog().ensureTracks(book.id).getOrThrow(); app.catalog().tracks(book.id).first() }; assertTrue(t[0].durationMs > 1_200_000)
        onMain { player.play(t, 0, book.title) }; hear("before the cut")
        try { device.executeShellCommand("svc wifi disable"); device.executeShellCommand("svc data disable"); Thread.sleep(2_000); onMain { player.seekTo(800_000) }; until("runs dry", 30_000) { !state.isPlaying }; assertNull("waits instead of giving up", state.error); Thread.sleep((InstrumentationRegistry.getArguments().getString("offline") ?: "3").toLong() * 1_000) }
        finally { device.executeShellCommand("svc wifi enable"); device.executeShellCommand("svc data enable") }
        val back = System.currentTimeMillis(); try { until("continues by itself", 90_000) { state.isPlaying && position() in 800_000..900_000 } } catch (e: AssertionError) { throw AssertionError("${e.message}; buffering ${state.isBuffering}, error ${state.error}, position ${position()}") }; say("continued ${(System.currentTimeMillis() - back) / 1000} s after switching on"); say("recovered at ${position()} ms")
    }

    @Test fun oneBrokenSourceDoesNotStopTheOthers() {
        app.provider().failCatalog = true; use("mock", "archive"); val states = runBlocking { app.catalog().sources.first() }.associate { it.info.id to it.health }; assertEquals(ProviderHealth.FAILED, states["mock"]); assertEquals(ProviderHealth.CONNECTED, states["archive"])
        rule.go(Route.Home); rule.waitFor(hasText("can't be reached", substring = true)); rule.go(Route.SearchQuery()); rule.onNodeWithTag("search_field").performTextInput("philosophy"); rule.onNodeWithTag("search_field").performImeAction(); rule.waitFor(hasText("didn't answer", substring = true), 30_000); rule.waitFor(hasText("Internet Archive", substring = true))
    }

    /** Neither titles nor addresses of real sources may appear in the log. */
    @Test fun logsStaySilentAboutListening() {
        device.executeShellCommand("logcat -c"); Log.i("SonivoMarker", "log is readable"); app.settings().let { runBlocking { it.update { s -> s.copy(providerChoices = mapOf("mock" to false, "archive" to true)) } } }; runBlocking { app.catalog().refresh().getOrThrow(); app.catalog().search(SearchRequest("sherlock")) }
        val book = runBlocking { app.catalog().seriesInCategory("english").first() }.first(); val t = runBlocking { app.catalog().ensureTracks(book.id).getOrThrow(); app.catalog().tracks(book.id).first() }; onMain { player.play(t, 0, book.title) }; until("plays", 40_000) { state.isPlaying && position() > 2_000 }
        val own = device.executeShellCommand("logcat -d --pid=${android.os.Process.myPid()}").lines(); assertTrue(own.any { "SonivoMarker" in it }); val leaks = own.filter { l -> "TestRunner" !in l && listOf("archive.org", "sherlock", t[0].title, book.title).any { l.contains(it, true) } }; assertTrue("$leaks", leaks.isEmpty())
    }
}
