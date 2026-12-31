package com.sonivo.audio

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** What version 1.3.0 added: welcome page, privacy page, sections of Home with real content, large text. */
class EditorialTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @Before fun setUp() { device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset() }
    @After fun restore() { reset() }
    private fun settings() = runBlocking { app.settings().settings.first() }

    @Test fun welcomeRemembersTheLanguages() {
        rule.go(Route.Welcome); rule.waitFor(hasText("Choose what you listen to")); rule.onNodeWithText("Hindi").performClick(); rule.onNodeWithTag("welcome").performScrollToNode(hasText("Bhojpuri")); rule.onNodeWithText("Bhojpuri").performClick(); shot("e01_welcome")
        rule.onNodeWithText("Continue").performClick(); rule.waitFor(hasTestTag("home")); until("saved") { settings().languages == setOf("HINDI", "BHOJPURI") && settings().welcomed }
        rule.go(Route.Appearance); rule.onAllNodesWithText("Tamil").onFirst().performScrollTo().performClick(); until("added") { "TAMIL" in settings().languages }
    }

    @Test fun privacyPageDeletesWhatItSays() {
        val t = runBlocking { app.catalog().ensureTracks("bamboo-silence").getOrThrow(); app.catalog().tracks("bamboo-silence").first() }
        runBlocking { app.library().setLiked(t[0].id, true); app.library().recordProgress(t[0].id, 60_000, 180_000); app.library().addSearch("words"); app.playlists().create("Mine"); app.videos().setSaved("abcdefghijk", true); assertTrue(app.videos().isSaved("abcdefghijk").first()) }
        rule.go(Route.Settings); rule.onNodeWithText("Privacy").performScrollTo().performClick(); rule.waitFor(hasText("Clear listening history")); shot("e02_privacy")
        rule.onNodeWithText("Clear searches").performClick(); until("searches") { runBlocking { app.library().recentSearches().first() }.isEmpty() }
        rule.onNodeWithText("Clear listening history").performClick(); assertTrue("asks first", runBlocking { app.library().history().first() }.isNotEmpty()); rule.onNodeWithText("Clear").performClick(); until("history") { runBlocking { app.library().history().first() }.isEmpty() }
        rule.onNodeWithText("Clear likes and playlists").performScrollTo().performClick(); rule.onNodeWithText("Clear").performClick()
        until("library") { runBlocking { app.library().liked().first().isEmpty() && app.playlists().playlists().first().isEmpty() && !app.videos().isSaved("abcdefghijk").first() } }
    }

    @Test fun sectionsWithRealContent() {
        runBlocking { app.settings().update { it.copy(providerChoices = mapOf("mock" to false, "archive" to true, "radio" to true)) }; app.catalog().refresh() }
        rule.go(Route.Home); rule.waitFor(hasTestTag("cover"), 40_000); Thread.sleep(2_500); shot("e03_home_real")
        rule.section("Audiobooks"); rule.waitFor(hasText("Book of the day"), 20_000); Thread.sleep(2_500); shot("e04_audiobooks"); rule.section("Radio"); rule.waitFor(hasText("Stations"), 20_000); Thread.sleep(1_000); shot("e05_radio"); rule.section("Music"); rule.waitFor(hasTestTag("cover")); Thread.sleep(2_500); shot("e06_music")
        val station = runBlocking { app.catalog().series().first() }.first { it.kind == SeriesKind.STATION }; runBlocking { app.catalog().ensureTracks(station.id) }; val t = runBlocking { app.catalog().tracks(station.id).first() }
        onMain { app.player().play(t, 0, station.title) }; rule.go(Route.NowPlaying); rule.waitFor(hasText("Live", substring = true)); Thread.sleep(4_000); shot("e07_radio_player"); onMain { if (app.player().state.value.isPlaying) app.player().togglePlay() }
    }

    /** With the largest text nothing may be cut off that is needed to play. */
    @Test fun largestTextKeepsTheControls() {
        device.executeShellCommand("settings put system font_scale 2.0"); Thread.sleep(2_500)
        try {
            val t = runBlocking { app.catalog().ensureTracks("bamboo-silence").getOrThrow(); app.catalog().tracks("bamboo-silence").first() }; onMain { app.player().play(t, 0, "Bamboo Silence") }; until("plays") { app.player().state.value.isPlaying }
            rule.go(Route.NowPlaying); rule.waitFor(hasTestTag("play_pause")); rule.onNodeWithTag("play_pause").performScrollTo().assertIsDisplayed(); shot("e08_large_player"); rule.go(Route.Home); rule.waitFor(hasTestTag("cover")); shot("e09_large_home"); rule.go(Route.Library); rule.waitFor(hasText("Your Library")); shot("e10_large_library")
        } finally { device.executeShellCommand("settings put system font_scale 1.0"); onMain { if (app.player().state.value.isPlaying) app.player().togglePlay() }; Thread.sleep(1_500) }
    }
}
