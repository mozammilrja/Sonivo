package com.sonivo.audio

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Opens every screen with realistic data and saves a picture of it for the comparison with the design. */
class ScreenTourTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @Before fun setUp() { device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset(); rule.waitFor(hasText("Popular in Hindi")) }

    private fun tracks(id: String): List<AudioTrack> = runBlocking { app.catalog().ensureTracks(id).getOrThrow(); app.catalog().tracks(id).first() }
    private fun screen(name: String, route: Route? = null, expect: String) { route?.let { rule.go(it) }; rule.waitFor(hasText(expect, substring = true)); shot(name) }
    private fun tap(label: String) { rule.onNodeWithContentDescription(label).performClick(); rule.waitForIdle() }

    @Test fun everyScreen() {
        rule.go(Route.Library); if (runBlocking { app.library().liked().first() + app.library().savedSeries().first() }.isEmpty()) screen("s02_empty_library", null, "Your library is empty")
        val hindi = tracks("ashtavakra"); val music = tracks("bamboo-silence")
        val list = runBlocking {
            listOf(hindi[0], music[0], music[3]).forEach { app.library().setLiked(it.id, true) }; app.library().setSeriesSaved("ashtavakra", true); app.library().setSeriesSaved("bamboo-silence", true); app.library().setFollowed("osho", true)
            app.library().recordProgress(hindi[11].id, 60_000, 180_000); app.library().recordProgress(music[0].id, 180_000, 180_000); listOf("Ashtavakra", "गीता दर्शन", "Bansuri").forEach { app.library().addSearch(it) }
            app.playlists().create("Morning Silence & Flute").also { p -> listOf(music[0], hindi[1], music[3]).forEach { app.playlists().addTrack(p, it.id) } }
        }
        val empty = runBlocking { app.playlists().create("Evening Silence") }
        runBlocking { app.downloads().enqueue(listOf(hindi[0].id, music[0].id)) }
        until("downloads", 40_000) { runBlocking { app.downloads().downloads().first() }.count { it.status == DownloadStatus.COMPLETED } == 2 }; rule.mainClock.advanceTimeBy(6_000); rule.waitForIdle() // the message about it is over
        onMain { app.player().play(hindi, 11, hindi[0].seriesTitle) }; until("playing") { app.player().state.value.isPlaying }
        screen("002_home", Route.Home, "What do you want"); listOf("Hindi" to "003", "English" to "004", "Music" to "005", "Meditation" to "006").forEach { (l, n) -> rule.onNode(hasText(l) and isSelectable()).performScrollTo().performClick(); rule.waitForIdle(); Thread.sleep(200); shot("${n}_home_${l.lowercase()}") }
        rule.onNode(hasText("All") and isSelectable()).performScrollTo().performClick()
        screen("007_search", Route.Search, "Recent searches"); screen("010_browse", Route.BrowseAll, "Browse all"); screen("011_category", Route.Category("hindi"), "Popular series"); screen("012_hindi_series", Route.Series("ashtavakra"), "02."); screen("s07_unavailable", Route.Series("geeta-darshan"), "Some tracks")
        screen("013_english_series", Route.Series("book-of-secrets"), "02."); screen("014_album", Route.Series("bamboo-silence"), "Monsoon"); screen("015_artist", Route.Artist("osho"), "Popular"); screen("017_playing_discourse", Route.NowPlaying, "PLAYING FROM SERIES"); rule.onNodeWithContentDescription("Track options").performClick(); screen("025_track_options", null, "Add to queue"); device.pressBack(); rule.waitForIdle()
        screen("019_queue", Route.Queue, "Next from"); screen("021_transcript", Route.Transcript, "Silence is not"); screen("020_related", Route.Related("bamboo-silence-1"), "Similar"); screen("026_library", Route.Library, "Listening History"); screen("027_liked", Route.Liked, "3 tracks"); screen("028_history", Route.History, "Today")
        screen("029_playlist", Route.Playlist(list), "Add to this playlist"); screen("s10_playlist_empty", Route.Playlist(empty), "Add Audio"); screen("031_add_to_playlist", Route.AddToPlaylist(music[0].id), "Find playlist"); screen("032_edit_playlist", Route.EditPlaylist(list), "Save")
        until("downloads", 40_000) { runBlocking { app.downloads().downloads().first() }.count { it.status == DownloadStatus.COMPLETED } == 2 }
        screen("033_downloads", Route.Downloads, "2 tracks"); runBlocking { app.downloads().enqueue(hindi.drop(20).take(5).map { it.id }); app.downloads().pauseAll() }; screen("034_active_downloads", Route.ActiveDownloads, "Completed")
        screen("035_settings", Route.Settings, "Catalog synced"); screen("036_appearance", Route.Appearance, "Follow system"); screen("037_playback", Route.PlaybackSettings, "Crossfade"); screen("038_equalizer", Route.Equalizer, "Spoken Word"); screen("039_storage", Route.Storage, "Last synced"); screen("040_about", Route.About, "Content attribution"); screen("041_licenses", Route.Licenses, "Inter"); screen("042_terms", Route.Terms, "Audio rights"); screen("043_developer", Route.Developer, "Playback service")
        onMain { app.player().play(music, 0, "Bamboo Silence") }; until("music") { app.player().state.value.current?.kind == TrackKind.MUSIC && app.player().state.value.isPlaying }
        screen("016_playing_music", Route.NowPlaying, "Evening Bansuri"); tap("Audio output"); screen("024_output", null, "Listening on"); device.pressBack(); rule.waitForIdle()
        runBlocking { app.settings().update { it.copy(theme = ThemeMode.LIGHT) } }; rule.waitForIdle(); shot("l016_light"); screen("l002_light", Route.Home, "What do you want"); screen("l007_light", Route.Search, "Browse all"); screen("l012_light", Route.Series("ashtavakra"), "02."); screen("l026_light", Route.Library, "Liked Audio"); screen("l035_light", Route.Settings, "Playback")
        runBlocking { app.settings().update { it.copy(theme = ThemeMode.DARK) } }
        rule.go(Route.NowPlaying); device.setOrientationLeft(); until("landscape") { rule.runOnIdle { rule.activity.resources.configuration.orientation == 2 } }; Thread.sleep(800); shot("s16_landscape"); device.setOrientationNatural(); device.unfreezeRotation()
        onMain { if (app.player().state.value.isPlaying) app.player().togglePlay() }; assertTrue(true)
    }
}
