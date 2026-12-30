package com.sonivo.feature.settings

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
class SyncCardTest {
    @get:Rule val rule = createComposeRule()
    @Test fun `sync shows its progress`() { rule.setContent { SonivoTheme { SyncCard(SyncState(true, 312, 410), "Osho World") } }; rule.onNodeWithText("Syncing Osho World…").assertExists(); rule.onNodeWithText("312 of 410 series indexed").assertExists(); assertTrue(FakeNavigator().went.isEmpty()) }

    @Test fun `sources show their real state and radio asks first`() {
        val nav = FakeNavigator(); val calls = mutableListOf<String>()
        fun p(id: String, on: Boolean, h: ProviderHealth, d: String = "", notice: String = "") = ProviderState(ProviderInfo(id, id, "", "", null, notice = notice), on, h, d)
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { SourcesContent(listOf(p("Archive", true, ProviderHealth.CONNECTED, "77 titles loaded"), p("Radio", false, ProviderHealth.OFF, notice = "Independent stations"), p("Osho", false, ProviderHealth.BLOCKED, "Needs permission")), emptyList(), false, "Bad address", { id, on -> calls += "$id $on" }, { calls += "add $it" }, {}) } } }
        rule.onNodeWithText("Connected · 77 titles loaded").assertExists(); rule.onNodeWithText("Not available: Needs permission").assertExists(); rule.onNodeWithText("Bad address").assertExists()
        rule.onNodeWithText("Radio").performClick(); assertTrue(calls.isEmpty()); rule.onNodeWithText("Independent stations").assertExists(); rule.onNodeWithText("Switch on").performClick(); assertEquals(listOf("Radio true"), calls)
        rule.onNodeWithText("Osho").performClick(); assertEquals(1, calls.size); rule.onNodeWithContentDescription("Podcast address").performScrollTo().performTextInput("https://a.org/f"); rule.onNodeWithText("Add").performClick(); assertEquals("add https://a.org/f", calls.last())
    }
}
