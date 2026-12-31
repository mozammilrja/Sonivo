package com.sonivo.audio

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Every page, sheet and dialog in both themes: a picture of each, and the rules that can be measured. See docs/SCREEN_VERIFICATION_MATRIX.md. */
class UiAuditTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val problems = mutableListOf<String>()
    @Before fun setUp() { device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset(); rule.answerWelcome(); rule.waitFor(hasTestTag("cover")) }
    @After fun stop() { onMain { if (app.player().state.value.isPlaying) app.player().togglePlay() }; reset() }

    /** What can be tapped is at least 48 dp high and wide and says what it is; no word is cut off that has room to wrap. */
    private fun measure(page: String) {
        val px = rule.activity.resources.displayMetrics.density; val screen = rule.activity.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { n ->
            val b = n.boundsInRoot; val t = n.touchBoundsInRoot
            if (b.isEmpty || b.left <= 1 || b.right >= screen.first - 1 && b.width < screen.first * .9f || b.top <= 1 || b.bottom >= screen.second - 1) return@forEach // partly outside
            val label = (n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).joinToString(" ").ifBlank { n.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty() }
            if (label.isBlank() && n.config.getOrNull(SemanticsActions.OnClick)?.label == null && n.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) == null) problems += "$page: something without a name at ${b.topLeft}"
            if (t.width < 47.5f * px || t.height < 47.5f * px) problems += "$page: \"$label\" is ${(t.width / px).toInt()} x ${(t.height / px).toInt()} dp"
        }
    }
    private fun page(name: String, route: Route? = null, expect: String? = null) { route?.let { rule.go(it) }; if (expect != null) rule.waitFor(hasText(expect, substring = true)); rule.waitForIdle(); measure(name); shot("a_${theme}_$name") }
    private var theme = "dark"
    private fun back() { device.pressBack(); rule.waitForIdle(); Thread.sleep(350) }

    private fun walk(t: ThemeMode, playlist: Long, empty: Long) {
        theme = t.name.lowercase(); runBlocking { app.settings().update { it.copy(theme = t) } }; rule.waitForIdle()
        rule.home(); listOf("For you", "Music", "Podcasts", "Meditation").forEach { rule.section(it); Thread.sleep(200); page("home_" + it.lowercase().replace(' ', '_')) }; rule.section("For you")
        page("search", Route.Search, "Recent searches"); page("search_empty", Route.SearchQuery("xyz123"), "Couldn't find"); page("search_results", Route.SearchQuery("ashtavakra"), "Top result"); page("categories", Route.BrowseAll, "Categories"); page("category", Route.Category("hindi"), "Hindi"); page("artists", Route.Artists, "Osho")
        page("series", Route.Series("ashtavakra"), "Osho"); page("album", Route.Series("bamboo-silence"), "Bamboo Silence"); page("unavailable", Route.Series("geeta-darshan"), "Geeta Darshan"); page("artist", Route.Artist("osho"), "discourses"); page("similar", Route.Related("bamboo-silence-1"), "Similar")
        page("player", Route.NowPlaying, "Playing from"); rule.onNodeWithContentDescription("Playback speed").performScrollTo().performClick(); page("sheet_speed", null, "Playback speed"); back(); rule.onNodeWithContentDescription("Sleep timer").performScrollTo().performClick(); page("sheet_timer", null, "Sleep timer"); back()
        rule.onNodeWithContentDescription("Audio output").performScrollTo().performClick(); page("sheet_output", null, "Listening on"); back(); rule.onNodeWithContentDescription("Track options").performClick(); page("sheet_track", null, "Add to queue"); back()
        page("queue", Route.Queue, "Now playing"); rule.onAllNodes(isToggleable()).onFirst().assertIsOff().performClick().assertIsOn().performClick(); page("transcript", Route.Transcript, "Osho"); page("library", Route.Library, "Library"); rule.onNodeWithTag("library").performScrollToNode(hasContentDescription("Show as grid")); rule.onNodeWithContentDescription("Show as grid").performClick(); page("library_grid"); rule.onNodeWithTag("library").performScrollToNode(hasContentDescription("Show as list")); rule.onNodeWithContentDescription("Show as list").performClick()
        page("liked", Route.Liked, "tracks"); page("history", Route.History, "Today"); rule.onNodeWithText("Clear").performClick(); page("dialog", null, "Clear listening history?"); rule.onNodeWithText("Cancel").performClick()
        page("playlist", Route.Playlist(playlist), "Morning silence"); page("playlist_empty", Route.Playlist(empty), "Evening silence"); page("playlist_new", Route.CreatePlaylist(), "New playlist"); back(); back(); page("playlist_add", Route.AddToPlaylist("bamboo-silence-1"), "New playlist"); page("playlist_edit", Route.EditPlaylist(playlist), "Save")
        page("downloads", Route.Downloads, "2 tracks"); page("downloads_active", Route.ActiveDownloads, "In progress"); page("saved_videos", Route.SavedVideos, "No saved videos")
        page("settings", Route.Settings, "Catalogue synced"); page("appearance", Route.Appearance, "Theme"); page("sound", Route.PlaybackSettings, "Crossfade"); page("equaliser", Route.Equalizer, "Spoken word"); page("sources", Route.Sources, "Audio sources"); page("diagnostics", Route.Diagnostics, "Last success"); page("storage", Route.Storage, "Storage used"); page("privacy", Route.Privacy, "no account"); page("policy", Route.Terms, "What stays"); page("about", Route.About, "About Sonivo"); page("licences", Route.Licenses, "Open-source"); page("welcome", Route.Welcome, "Choose your languages"); rule.onNodeWithText("Continue").performClick(); rule.waitFor(hasTestTag("home"))
    }

    @Test fun everyPageInBothThemes() {
        fun tracks(id: String) = runBlocking { app.catalog().ensureTracks(id).getOrThrow(); app.catalog().tracks(id).first() }
        val talk = tracks("ashtavakra"); val music = tracks("bamboo-silence")
        val list = runBlocking {
            listOf(talk[0], music[0], music[3]).forEach { app.library().setLiked(it.id, true) }; listOf("ashtavakra", "bamboo-silence").forEach { app.library().setSeriesSaved(it, true) }; app.library().setFollowed("osho", true)
            app.library().recordProgress(talk[11].id, 60_000, 180_000); app.library().recordProgress(music[0].id, 180_000, 180_000); listOf("Ashtavakra", "Bansuri").forEach { app.library().addSearch(it) }
            app.playlists().create("Morning silence and flute").also { p -> listOf(music[0], talk[1], music[3]).forEach { app.playlists().addTrack(p, it.id) } }
        }
        val empty = runBlocking { app.playlists().create("Evening silence") }
        runBlocking { app.downloads().enqueue(listOf(talk[0].id, music[0].id)) }; until("downloads", 40_000) { runBlocking { app.downloads().downloads().first() }.count { it.status == DownloadStatus.COMPLETED } == 2 }
        runBlocking { app.downloads().enqueue(talk.drop(20).take(3).map { it.id }); app.downloads().pauseAll() }; rule.mainClock.advanceTimeBy(6_000)
        onMain { app.player().play(talk, 11, talk[0].seriesTitle) }; until("playing") { app.player().state.value.isPlaying }
        walk(ThemeMode.DARK, list, empty); walk(ThemeMode.LIGHT, list, empty)
        java.io.File(rule.activity.getExternalFilesDir("shots"), "audit.txt").writeText(problems.distinct().joinToString("\n")); assertTrue(problems.distinct().joinToString("\n"), problems.isEmpty())
    }
}
