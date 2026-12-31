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
fun Rule.waitFor(m: SemanticsMatcher, ms: Long = 15_000) = try { waitUntil(ms) { onAllNodes(m).fetchSemanticsNodes().isNotEmpty() } } catch (e: ComposeTimeoutException) { shot("timeout"); snapshot(); throw AssertionError("Not shown after ${ms / 1000} s: ${m.description}. The page says: ${texts()}", e) }
fun Rule.texts(): String = onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().flatMap { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() } }.joinToString(" | ")
fun Rule.go(r: Route) { activity.requested.value = r; waitForIdle(); Thread.sleep(250); waitForIdle() }
fun shot(name: String): Bitmap { Thread.sleep(450); val f = File(ApplicationProvider.getApplicationContext<Context>().getExternalFilesDir("shots"), "$name.png"); device.takeScreenshot(f, .4f, 90); return android.graphics.BitmapFactory.decodeFile(f.path) }
/** Runs any test in the light theme: `-e theme light`. */
private val light get() = InstrumentationRegistry.getArguments().getString("theme") == "light"
/** Tests know the sample catalogue; the real sources are off unless a test asks for them. */
val SAMPLE_ONLY = mapOf("mock" to true, "archive" to false, "podcast" to false, "directory" to false)
fun reset() = runBlocking {
    onMain { app.player().cancelSleepTimer() }
    app.provider().failStreams = false; app.provider().failCatalog = false; app.provider().streams.clear(); app.videoSource().fake = null
    app.downloads().removeAll(); app.videos().clearSaved(); app.library().clearHistory(); app.library().clearSearches(); app.playlists().let { p -> p.playlists().first().forEach { p.delete(it.id) } }
    val real = app.settings().settings.first().providerChoices != SAMPLE_ONLY; app.settings().update { UserSettings(lastSyncAt = it.lastSyncAt, welcomed = true, providerChoices = SAMPLE_ONLY).let { s -> if (light) s.copy(theme = ThemeMode.LIGHT) else s } }; if (real) app.catalog().refresh()
}

/** What the app was doing when a test waited in vain. */
private fun snapshot() {
    val db = app.db().openHelper.readableDatabase
    db.query("SELECT s.id, s.trackCount, (SELECT COUNT(*) FROM track t WHERE t.seriesId = s.id) FROM series s WHERE s.trackCount > 0 LIMIT 40").use { c -> while (c.moveToNext()) android.util.Log.i("SonivoStuck", "${c.getString(0)} says ${c.getInt(1)}, has ${c.getInt(2)}") }
    Thread.getAllStackTraces().forEach { (t, st) -> if (st.any { "sonivo" in it.className || "room" in it.className } || "Dispatcher" in t.name) android.util.Log.i("SonivoStuck", "${t.name} ${t.state}: " + st.take(14).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName }) }
}

/** A new installation asks for the languages first and holds every other page until then. */
fun Rule.answerWelcome() { waitFor(hasTestTag("home") or hasText("Continue")); if (onAllNodesWithText("Continue").fetchSemanticsNodes().isNotEmpty()) { onNodeWithText("Continue").performClick(); waitFor(hasTestTag("home")) } }

/** Taps something in Android's own panels, which may redraw it at that very moment, until [done]. A widget behind the panel has the same buttons. */
fun tapSystem(description: String, done: () -> Boolean) {
    val end = System.currentTimeMillis() + 15_000
    while (!done()) {
        if (System.currentTimeMillis() > end) throw AssertionError("\"$description\" isn't there, or did nothing")
        try { device.wait(androidx.test.uiautomator.Until.findObject(androidx.test.uiautomator.By.pkg("com.android.systemui").desc(java.util.regex.Pattern.compile("(?i)($description)"))), 5_000)?.click() } catch (_: androidx.test.uiautomator.StaleObjectException) { }
        val wait = System.currentTimeMillis() + 2_500; while (!done() && System.currentTimeMillis() < wait) Thread.sleep(50)
    }
}

/** Home shows its content: the cover story of the sample catalog. */
fun Rule.home() { go(Route.Home); waitFor(hasTestTag("home")); waitFor(hasTestTag("cover")) }
fun Rule.section(name: String) { onNode(hasText(name) and isSelectable()).performScrollTo().performClick(); waitForIdle() }
