package com.sonivo.feature.player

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
class PlayerUiTest {
    @get:Rule val rule = createComposeRule()
    private val nav = FakeNavigator()
    private val track = AudioTrack("t", "e", "गीता दर्शन", 4, "विषाद", "", "o", "Osho", 100_000)
    private var toggled = 0; private var opened = 0
    private fun mini(s: PlayerState, o: OutputDevice? = null) = rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { MiniPlayerBar(s, track, 5_000, o, { opened++ }, { toggled++ }, nav::audioOutput) } } }

    @Test fun `mini player controls`() { mini(PlayerState(track, isPlaying = true, durationMs = 100_000)); rule.onNodeWithContentDescription("Pause").performClick(); rule.onNodeWithText("विषाद").performClick(); assertEquals(1, toggled); assertEquals(1, opened) }
    @Test fun `mini player shows the connected device`() { mini(PlayerState(track), OutputDevice(1, "Pixel Buds Pro", OutputKind.BLUETOOTH, true)); rule.onNodeWithText("Osho · Pixel Buds Pro").assertExists(); rule.onNodeWithContentDescription("Audio output").performClick(); assertTrue(nav.output); rule.onNodeWithContentDescription("Play").assertExists() }
    @Test fun `mini player error and buffering`() { mini(PlayerState(track, isBuffering = true, error = "x")); rule.onNodeWithText("Couldn't play this track").assertExists(); rule.onNodeWithContentDescription("Buffering").assertExists() }
    @Test fun `scrubber seeks by touch and by accessibility action`() {
        var to = -1L
        rule.setContent { SonivoTheme { ScrubberBar(25_000, 100_000, true) { to = it } } }
        rule.onNodeWithText("0:25").assertExists(); rule.onNodeWithText("-1:15").assertExists()
        rule.onNodeWithTag("scrubber").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(.5f) }; assertEquals(50_000, to)
        rule.onNodeWithTag("scrubber").performTouchInput { click(centerLeft) }; assertTrue(to < 2_000)
    }
    @Test fun `mini player follows the finger`() {
        var way = 0; rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { MiniPlayerBar(PlayerState(track), track, 0, null, { opened++ }, { toggled++ }, {}, { way-- }, { way++ }) } } }
        val m = rule.onNodeWithTag("mini_player"); m.performTouchInput { swipeLeft() }; assertEquals(1, way); m.performTouchInput { swipeRight() }; assertEquals(0, way); m.performTouchInput { swipeUp(startY = bottom, endY = bottom - 300f) }; assertEquals(1, opened); assertEquals("a swipe is no tap", 0, toggled)
        m.performTouchInput { swipe(center, center.copy(x = center.x + 20f), 100) }; assertEquals("a short slip does nothing", 0, way)
    }
}
