package com.sonivo.feature.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.*
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tabs and the choice of languages on every width and with large letters: nothing cut off, everything large enough to touch. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w360dp-h640dp-xhdpi")
class TabsAndLanguagesTest {
    @get:Rule val rule = createComposeRule()

    private fun check(font: Float, dark: Boolean = true) {
        var chosen by mutableStateOf(setOf("HINDI")); var page by mutableStateOf(HomePage.VIDEOS)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font)) { SonivoTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                Column(Modifier.fillMaxSize().background(Sonivo.colors.background)) {
                    Masthead(HomePage.entries.map { it to it.name.lowercase().replaceFirstChar(Char::uppercase) }, page, { page = it })
                    ChipRow { Chip("All", true, {}); LanguageFilter.entries.take(6).forEach { Chip(it.name.lowercase().replaceFirstChar(Char::uppercase), false, {}) } }
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.page)) { LanguageGrid(chosen, { l -> chosen = if (l.name in chosen) chosen - l.name else chosen + l.name }) }
                }
            } }
        }
        rule.waitForIdle()
        System.getenv("SONIVO_PICTURES")?.let { dir -> java.io.FileOutputStream("$dir/tabs_${rule.onRoot().fetchSemanticsNode().size.width}_${font}_$dark.png").use { rule.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } }
        val tiles = rule.onAllNodes(isToggleable()); assertEquals(LanguageFilter.entries.size, tiles.fetchSemanticsNodes().size)
        rule.onAllNodes(isToggleable() or SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().forEach { n ->
            val name = n.config[SemanticsProperties.Text].joinToString(); assertTrue("$name is ${n.size}", with(rule.density) { n.size.height >= 47.5f.dp.toPx() && n.size.width >= 47.5f.dp.toPx() })
            assertFalse("a letter is read aloud: $name", "," in name)
        }
        rule.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val r = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!(r); val l = r[0]
            assertFalse("cut off at $font: ${l.layoutInput.text}", (0 until l.lineCount).any { l.isLineEllipsized(it) })
        }
        val right = LanguageFilter.entries.indices.map { tiles[it].getUnclippedBoundsInRoot().right }; assertEquals("the last tile ends where the others do", right.max().value, right.last().value, 1f)
        rule.onNode(isToggleable() and hasText("Tamil")).performScrollTo().assertIsOff().performClick().assertIsOn(); rule.onNode(isToggleable() and hasText("Hindi")).performScrollTo().assertIsOn().performClick().assertIsOff()
    }

    @Test fun `small phone`() = check(1f)
    @Test fun `small phone in light`() = check(1f, dark = false)
    @Test fun `small phone with larger letters`() = check(1.3f)
    @Test fun `small phone with the largest letters`() = check(2f)
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun `very small phone`() = check(1f)
    @Test @Config(qualifiers = "w740dp-h360dp-land-xhdpi") fun landscape() = check(1f)
    @Test @Config(qualifiers = "w480dp-h1067dp-xhdpi") fun `large phone`() = check(1f)
}
