package com.sonivo.feature.browse

import androidx.compose.runtime.CompositionLocalProvider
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
    private fun show(s: HomeState, f: HomeFilter = HomeFilter.ALL) = rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { HomeContent(s, f, null, {}, { refreshed++ }, {}, { l, i, _ -> played = l[i].id }) } } }

    @Test fun `first launch without internet`() { show(HomeState(online = false)); rule.onNodeWithText("You're offline").assertExists(); rule.onNodeWithText("Try Again").performClick(); assertEquals(1, refreshed) }
    @Test fun `offline shows downloads and plays them`() { show(HomeState(false, series, online = false, downloads = listOf(track))); rule.onNodeWithText("Available offline").assertExists(); rule.onNodeWithText("On Fasting").performClick(); assertEquals("t", played); rule.onNodeWithText("Downloads").performClick(); assertEquals(listOf<Route>(Route.Downloads), nav.went) }
    @Test fun `a failed first sync can be retried`() { show(HomeState(false, syncError = "No source")); rule.onNodeWithText("No source").assertExists(); rule.onNodeWithText("Try Again").performClick(); assertEquals(1, refreshed) }
    private fun source(on: Boolean, health: ProviderHealth) = ProviderState(ProviderInfo("x", "Archive", "", "", null), on, health)
    @Test fun `no source is said plainly`() { show(HomeState(sourcesKnown = true, sources = listOf(source(false, ProviderHealth.OFF)))); rule.onNodeWithText("No audio source is connected.").assertExists(); rule.onNodeWithText("Try Again").assertDoesNotExist(); rule.onNodeWithText("Audio sources").performClick(); assertEquals(listOf<Route>(Route.Sources), nav.went) }
    @Test fun `a failed source is named while the rest stays`() { show(HomeState(false, series, sourcesKnown = true, sources = listOf(source(true, ProviderHealth.FAILED)))); rule.onNodeWithText("Archive can't be reached").assertExists(); rule.onAllNodesWithText("The Mustard Seed").onFirst().assertExists() }
    @Test fun `content opens series`() { show(HomeState(false, series, mapOf("hindi" to series.take(1), "english" to series.drop(1)))); rule.onAllNodesWithText("गीता दर्शन").onFirst().performClick(); assertEquals(listOf<Route>(Route.Series("h")), nav.went) }
    @Test fun `hidden language has no chip`() { show(HomeState(false, series, settings = UserSettings(showHindi = false))); rule.onNodeWithText("Hindi").assertDoesNotExist(); rule.onNodeWithText("English").assertExists() }
}
