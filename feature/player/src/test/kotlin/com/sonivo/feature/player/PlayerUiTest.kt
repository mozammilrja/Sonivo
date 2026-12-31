package com.sonivo.feature.player

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
        val l = listOf("a", "b", "c").map { track.copy(id = it, title = "Title $it") }; var s by mutableStateOf(PlayerState(l[1], queue = l, index = 1)); var changes = 0
        fun go(by: Int) { changes++; s = s.copy(current = l[s.index + by], index = s.index + by, following = (s.index + by + 1 until 3).toList(), before = s.index + by - 1, after = if (s.index + by < 2) s.index + by + 1 else -1) }
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { MiniPlayerBar(s, s.current!!, 0, null, { opened++ }, { toggled++ }, {}, { go(-1) }, { go(1) }) } } }
        val m = rule.onNodeWithTag("mini_player"); fun left(t: String) = rule.onNodeWithText(t, useUnmergedTree = true).getUnclippedBoundsInRoot().left
        val rest = left("Title b"); m.performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(-60f, 0f)); moveBy(androidx.compose.ui.geometry.Offset(-60f, 0f)) }; assertTrue("moves along", left("Title b") < rest); rule.onNodeWithText("Title b", useUnmergedTree = true).assertExists()
        m.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(110f, 0f)); up() }; rule.waitForIdle(); assertEquals("let go halfway", 0, changes); assertEquals(rest.value, left("Title b").value, 1f)
        m.performTouchInput { swipeLeft() }; rule.waitForIdle(); assertEquals("c", s.current!!.id); assertEquals("in its place at once", rest.value, left("Title c").value, 1f)
        m.performTouchInput { swipeLeft() }; rule.waitForIdle(); assertEquals("nothing after the last", 1, changes); assertEquals(rest.value, left("Title c").value, 1f); m.performTouchInput { swipeRight() }; rule.waitForIdle(); assertEquals("b", s.current!!.id)
        m.performTouchInput { swipeUp(startY = bottom, endY = bottom - 300f) }; assertEquals(1, opened); assertEquals("a swipe is no tap", 0, toggled)
    }
    private fun swiping(l: List<AudioTrack>, at: Int): () -> PlayerState {
        fun state(i: Int) = PlayerState(l[i], queue = l, index = i, following = (i + 1 until l.size).toList())
        var s by mutableStateOf(state(at))
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { MiniPlayerBar(s, s.current!!, 0, null, {}, {}, {}, { s = state(s.index - 1) }, { s = state(s.index + 1) }) } } }
        return { s }
    }
    @Test fun `two quick swipes skip two tracks`() {
        val state = swiping(List(4) { track.copy(id = "$it", title = "T$it") }, 0); val m = rule.onNodeWithTag("mini_player"); rule.mainClock.autoAdvance = false
        m.performTouchInput { swipeLeft(durationMillis = 60) }; rule.mainClock.advanceTimeBy(48); assertEquals("still settling", 0, state().index); m.performTouchInput { swipeLeft(durationMillis = 100) }; rule.mainClock.autoAdvance = true; rule.waitForIdle(); assertEquals(2, state().index)
    }
    @Test fun `a track that ends during the swipe isn't skipped twice`() {
        var s by mutableStateOf(PlayerState(track.copy(id = "0", title = "T0"), queue = List(4) { track.copy(id = "$it", title = "T$it") }, index = 0)); var next = 0
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav) { MiniPlayerBar(s, s.current!!, 0, null, {}, {}, {}, {}, { next++ }) } } }; rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("mini_player").performTouchInput { swipeLeft(durationMillis = 60) }; rule.mainClock.advanceTimeBy(32); s = s.copy(current = s.queue[1], index = 1, following = listOf(2, 3), before = 0, after = 2); rule.mainClock.autoAdvance = true; rule.waitForIdle(); assertEquals(0, next)
    }
    @Test fun `the same track twice in a row stays in the middle`() {
        val l = listOf(track, track, track.copy(id = "b", title = "B")); val state = swiping(l, 0); val left = { rule.onNodeWithText("विषाद", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value }; val rest = left()
        rule.onNodeWithTag("mini_player").performTouchInput { swipeLeft() }; rule.waitForIdle(); assertEquals(1, state().index); assertEquals(rest, left(), 1f); rule.onNodeWithText("B", useUnmergedTree = true).assertDoesNotExist()
    }
    @Test fun `in right-to-left layouts the title still follows the finger`() {
        val l = List(3) { track.copy(id = "$it", title = "T$it") }
        rule.setContent { SonivoTheme { CompositionLocalProvider(LocalNavigator provides nav, androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) { MiniPlayerBar(PlayerState(l[1], queue = l, index = 1), l[1], 0, null, {}, {}, {}, {}, {}) } } }
        val rest = rule.onNodeWithText("T1", useUnmergedTree = true).getUnclippedBoundsInRoot().left; rule.onNodeWithTag("mini_player").performTouchInput { down(center); repeat(3) { moveBy(androidx.compose.ui.geometry.Offset(40f, 0f)) } }; assertTrue(rule.onNodeWithText("T1", useUnmergedTree = true).getUnclippedBoundsInRoot().left > rest)
    }
    @Test fun `repeat all leads from the last track to the first`() { val l = List(2) { track.copy(id = "$it") }; assertEquals("0", PlayerState(l[1], queue = l, index = 1, following = emptyList(), after = 0).next!!.id); assertNull(PlayerState(l[0], queue = l.take(1), index = 0, before = 0, after = 0).previous) }
}
