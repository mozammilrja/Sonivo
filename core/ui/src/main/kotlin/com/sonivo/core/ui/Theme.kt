package com.sonivo.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonivo.core.model.ThemeMode

/** Colour tokens of "Immersive Editorial Audio" (docs/DESIGN_SYSTEM.md). */
@Immutable
data class SonivoColors(
    val background: Color, val deepBg: Color, val surface: Color, val elevated: Color, val selected: Color, val primary: Color, val onPrimary: Color,
    /** Marigold for bars and numerals. In light it is too pale for small text. */
    val highlight: Color,
    val textPrimary: Color, val textSecondary: Color, val textMuted: Color, val divider: Color, val error: Color, val isDark: Boolean,
)

val DarkColors = SonivoColors(
    Color(0xFF150F1A), Color(0xFF0E0912), Color(0xFF1F1726), Color(0xFF2A2033), Color(0xFF3B2F46), Color(0xFFFFB52E), Color(0xFF20120A), Color(0xFFFFB52E),
    Color(0xFFF6EFF5), Color(0xFFBDB0C2), Color(0xFF968AA0), Color(0xFF33283D), Color(0xFFFF8A7A), true,
)
val LightColors = SonivoColors(
    Color(0xFFF7F4F8), Color(0xFFEEE8F1), Color(0xFFFFFFFF), Color(0xFFE9E1EE), Color(0xFFDCD0E3), Color(0xFF5B2A72), Color(0xFFFFFFFF), Color(0xFFB86B00),
    Color(0xFF1E1425), Color(0xFF5D4F66), Color(0xFF6F6178), Color(0xFFDDD3E3), Color(0xFFB3261E), false,
)

/** Flat field behind a header, chosen by what is shown. No gradients. */
enum class Tone(private val dark: Color, private val light: Color) {
    HINDI(Color(0xFF48231A), Color(0xFFF1DDD2)), ENGLISH(Color(0xFF232A55), Color(0xFFDEE1F2)), MUSIC(Color(0xFF153D3A), Color(0xFFD3E8E4)), LAKE(Color(0xFF1B394B), Color(0xFFD6E5EE)),
    LIKED(Color(0xFF472560), Color(0xFFE9DAF2)), PLAIN(Color(0xFF1F1726), Color(0xFFEEE8F1));

    fun field(c: SonivoColors) = if (c.isDark) dark else light
}

/** Editorial serif for titles and numerals. */
val Display = FontFamily(Font(R.font.newsreader_500, FontWeight.Medium), Font(R.font.newsreader_600, FontWeight.SemiBold))
val Sans = FontFamily(Font(R.font.hanken_400, FontWeight.Normal), Font(R.font.hanken_500, FontWeight.Medium), Font(R.font.hanken_600, FontWeight.SemiBold), Font(R.font.hanken_700, FontWeight.Bold))
val DevanagariDisplay = FontFamily(Font(R.font.noto_serif_devanagari_600, FontWeight.SemiBold))
val Devanagari = FontFamily(
    Font(R.font.noto_sans_devanagari_400, FontWeight.Normal), Font(R.font.noto_sans_devanagari_500, FontWeight.Medium),
    Font(R.font.noto_sans_devanagari_600, FontWeight.SemiBold), Font(R.font.noto_sans_devanagari_700, FontWeight.Bold),
)

/** The only transparent colours: under words on a picture. Always dark, because the words are light in both themes. */
object Shade { private val ink = Color(0xFF0E0912); val soft = ink.copy(alpha = .66f); val deep = ink.copy(alpha = .9f); val cover = ink.copy(alpha = .92f); val label = ink.copy(alpha = .8f) }

object Type {
    private fun s(size: Int, line: Int, w: FontWeight, spacing: Double = 0.0, family: FontFamily = Sans) = TextStyle(
        fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = spacing.sp, platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    /** One per page at most. */
    val cover = s(40, 42, FontWeight.SemiBold, -.6, Display)
    val headline = s(30, 34, FontWeight.SemiBold, -.4, Display)
    val section = s(23, 28, FontWeight.SemiBold, -.2, Display)
    val numeral = s(34, 36, FontWeight.Medium, -.4, Display)
    val time = s(17, 20, FontWeight.Medium, 0.0, Display).copy(fontFeatureSettings = "lnum, tnum")
    val titleLg = s(18, 23, FontWeight.SemiBold)
    val titleMd = s(16, 21, FontWeight.SemiBold)
    /** Words on a coloured tile. */
    val tile = s(17, 21, FontWeight.SemiBold, -.3, Display)
    /** A figure that stands where a cover would. */
    val figure = s(88, 88, FontWeight.Medium, -1.0, Display)
    val body = s(15, 21, FontWeight.Normal)
    val label = s(13, 17, FontWeight.Medium).copy(fontFeatureSettings = "tnum")
    val small = s(11, 14, FontWeight.Medium).copy(fontFeatureSettings = "tnum")
    /** The number inside an icon. */
    val glyph = s(8, 10, FontWeight.SemiBold)
}

object Space {
    /** Between the two lines of a row. */
    val line = 2.dp; val xs = 4.dp; val s6 = 6.dp; val sm = 8.dp; val s12 = 12.dp
    /** Between cards on a shelf, and between a picture and its text. */
    val gap = 14.dp; val md = 16.dp
    /** Margin of every page. */
    val page = 20.dp; val lg = 24.dp
    /** Above a new section. */
    val xl = 32.dp
    val touch = 48.dp
}

/** Sizes that occur on more than one page. */
object Sizing {
    val iconSmall = 16.dp; val icon = 20.dp; val iconLarge = 24.dp; /** Closing a player page, playing in a row. */ val iconHead = 28.dp; val iconSkip = 32.dp
    /** Covers: in a track row, in a list of titles, on a shelf, at the head of a page. */
    val mini = 44.dp; val track = 48.dp; val thumb = 56.dp; val card = 152.dp; val book = 116.dp; val person = 120.dp; val video = 224.dp; val station = 232.dp; val head = 200.dp; val headBook = 150.dp
    /** Fields and buttons across the page. */
    val chip = 34.dp; val tab = 40.dp; val field = 52.dp; val row = 60.dp; /** A setting with its second line. */ val setting = 68.dp; val play = 56.dp; val playLarge = 64.dp
}

val LocalColors = staticCompositionLocalOf { DarkColors }
object Sonivo { val colors: SonivoColors @Composable get() = LocalColors.current }

@Composable
fun isDark(mode: ThemeMode) = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }

@Composable
fun SonivoTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    val c = if (dark) DarkColors else LightColors
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.primary, onPrimary = c.onPrimary, background = c.background, onBackground = c.textPrimary, surface = c.background, onSurface = c.textPrimary,
        surfaceVariant = c.elevated, onSurfaceVariant = c.textSecondary, surfaceContainer = c.elevated, surfaceContainerHigh = c.elevated, surfaceContainerLow = c.elevated,
        outline = c.textMuted, outlineVariant = c.divider, error = c.error, secondaryContainer = c.selected, onSecondaryContainer = c.textPrimary,
    )
    CompositionLocalProvider(LocalColors provides c, LocalContentColor provides c.textPrimary) { MaterialTheme(colorScheme = scheme, content = content) }
}
