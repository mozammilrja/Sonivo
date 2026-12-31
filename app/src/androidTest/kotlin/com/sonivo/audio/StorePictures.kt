package com.sonivo.audio

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sonivo.core.model.*
import com.sonivo.core.ui.Route
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** No test: takes the pictures for the store with podcasts made for them. Runs only with `-e pictures http://127.0.0.1:8788`. */
class StorePictures {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val feeds get() = InstrumentationRegistry.getArguments().getString("pictures").orEmpty()
    @Before fun setUp() { assumeTrue("only on request", feeds.isNotEmpty()); device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset() }

    @Test fun take() {
        runBlocking { app.settings().update { it.copy(providerChoices = mapOf("mock" to false, "podcast" to true)) } }
        rule.answerWelcome(); rule.go(Route.Sources); listOf("a", "b", "c").forEach { f -> rule.onNodeWithContentDescription("Podcast address").performScrollTo().performTextReplacement("$feeds/$f.xml"); rule.onNodeWithText("Add").performScrollTo().performClick(); until("feed $f", 20_000) { runBlocking { app.catalog().series().first() }.count { it.kind == SeriesKind.PODCAST } >= "abc".indexOf(f) + 1 } }
        val s = runBlocking { app.catalog().series().first() }.filter { it.kind == SeriesKind.PODCAST }; s.forEach { runBlocking { app.catalog().ensureTracks(it.id).getOrThrow() } }
        val t = s.map { x -> runBlocking { app.catalog().tracks(x.id).first() } }; runBlocking { t.forEachIndexed { i, l -> app.library().recordProgress(l[1].id, 400_000L + i * 90_000, l[1].durationMs) }; app.library().setLiked(t[0][0].id, true); app.library().setLiked(t[1][0].id, true); s.forEach { app.library().setSeriesSaved(it.id, true) }; app.playlists().create("Evening walk").let { p -> t.forEach { l -> app.playlists().addTrack(p, l[0].id) } } }
        onMain { app.player().play(t[0], 0, s[0].title) }; until("plays") { app.player().state.value.isPlaying }; onMain { app.player().seekTo(420_000) }; Thread.sleep(6_000)
        rule.mainClock.advanceTimeBy(8_000)
        fun picture(n: Int, r: Route, expect: String) { rule.go(r); rule.waitFor(hasText(expect, substring = true)); Thread.sleep(1_800); device.takeScreenshot(java.io.File(rule.activity.getExternalFilesDir("shots"), "store_$n.png")) }
        picture(1, Route.Home, "For you"); picture(2, Route.NowPlaying, "Playing from"); rule.go(Route.Home); rule.section("Podcasts"); picture(3, Route.Home, "New episodes"); picture(4, Route.Series(s[1].id), s[1].title); picture(5, Route.Library, "History")
        runBlocking { app.settings().update { it.copy(theme = ThemeMode.LIGHT) } }; rule.go(Route.Home); rule.section("For you"); picture(6, Route.Home, "For you"); onMain { app.player().togglePlay() }
    }
}
