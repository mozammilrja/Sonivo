package com.sonivo.feature.library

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
class DownloadStatesTest {
    @get:Rule val rule = createComposeRule()
    private val nav = FakeNavigator()
    private fun d(id: String, s: DownloadStatus, done: Long = 0, e: DownloadError? = null) = DownloadItem(AudioTrack(id, "s", "S", 1, "Track $id", "", "o", "Osho", kind = TrackKind.MUSIC), s, done, 68_000_000, e)
    private val calls = mutableListOf<String>()
    private fun show(vararg items: DownloadItem, online: Boolean = true) = rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { ActiveDownloadsContent(items.toList(), online, 85_000_000, { calls += "pause $it" }, { calls += "resume $it" }, { calls += "remove $it" }, { calls += "pauseAll" }, { calls += "resumeAll" }, { calls += "retryAll" }) } } }

    @Test fun `progress, pause and cancel`() { show(d("a", DownloadStatus.RUNNING, 44_000_000), d("b", DownloadStatus.QUEUED)); rule.onNodeWithText("64% · 44 MB / 68 MB").assertExists(); rule.onNodeWithText("Pause all").performClick(); rule.onAllNodesWithContentDescription("Cancel download").onFirst().performClick(); assertEquals(listOf("pauseAll", "remove a"), calls) }
    @Test fun `failures explain themselves`() {
        show(d("a", DownloadStatus.FAILED, 28_560_000, DownloadError.NETWORK), d("b", DownloadStatus.FAILED, 0, DownloadError.STORAGE_FULL)); rule.onNodeWithText("2 downloads failed").assertExists(); rule.onNodeWithText("Failed at 42% · Connection lost").assertExists(); rule.onNodeWithText("Failed · Storage full (85 MB free)").assertExists()
        rule.onNodeWithText("Try again").performClick(); rule.onNodeWithText("Free up space").performClick(); rule.onNodeWithText("Try all again").performClick(); assertEquals(listOf("resume a", "retryAll"), calls); assertEquals(listOf<Route>(Route.Storage), nav.went)
    }
    @Test fun `offline queue says so`() { show(d("a", DownloadStatus.QUEUED), online = false); rule.onNodeWithText("Waiting for a connection").assertExists() }
}
