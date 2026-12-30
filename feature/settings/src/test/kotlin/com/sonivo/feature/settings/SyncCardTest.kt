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
}
