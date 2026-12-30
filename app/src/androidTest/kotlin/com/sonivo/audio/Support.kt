package com.sonivo.audio

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.sonivo.core.ui.Route
import com.sonivo.core.model.*
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking


typealias Rule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

val device: UiDevice get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
val app: TestEntryPoint get() = EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext<Context>(), TestEntryPoint::class.java)
fun grantNotifications() { InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("pm grant com.sonivo.audio.debug android.permission.POST_NOTIFICATIONS").close(); Thread.sleep(300) }
fun until(what: String, ms: Long = 15_000, check: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!check()) { if (System.currentTimeMillis() > end) throw AssertionError("Timed out: $what"); Thread.sleep(50) } }
fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
fun Rule.waitFor(m: SemanticsMatcher, ms: Long = 15_000) = waitUntil(ms) { onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
fun Rule.go(r: Route) { activity.requested.value = r; waitForIdle(); Thread.sleep(250); waitForIdle() }
fun shot(name: String): Bitmap { Thread.sleep(450); val f = File(ApplicationProvider.getApplicationContext<Context>().getExternalFilesDir("shots"), "$name.png"); device.takeScreenshot(f, .4f, 90); return android.graphics.BitmapFactory.decodeFile(f.path) }
fun reset() = runBlocking {
    onMain { app.player().cancelSleepTimer() }
    app.provider().failStreams = false
    app.downloads().removeAll(); app.library().clearHistory(); app.library().clearSearches(); app.playlists().let { p -> p.playlists().first().forEach { p.delete(it.id) } }
    val real = app.settings().settings.first().providerChoices.isNotEmpty(); app.settings().update { UserSettings(lastSyncAt = it.lastSyncAt) }; if (real) app.catalog().refresh()
}
