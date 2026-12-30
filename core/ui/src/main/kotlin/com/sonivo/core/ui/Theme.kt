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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonivo.core.model.ThemeMode

/** Colour tokens of the frozen design (docs/design/sonivo_immersive_audio_design_system.md). */
@Immutable
data class SonivoColors(
    val background: Color, val deepBg: Color, val surface: Color, val elevated: Color, val selected: Color, val primary: Color, val onPrimary: Color,
    val textPrimary: Color, val textSecondary: Color, val textMuted: Color, val divider: Color, val error: Color, val downloadTile: Color, val isDark: Boolean,
)

val DarkColors = SonivoColors(
    Color(0xFF121212), Color(0xFF000000), Color(0xFF181818), Color(0xFF242424), Color(0xFF303030), Color(0xFF1ED760), Color(0xFF000000),
    Color(0xFFFFFFFF), Color(0xFFB3B3B3), Color(0xFF727272), Color(0xFF282828), Color(0xFFEF5350), Color(0xFF0E4A2E), true,
)
val LightColors = SonivoColors(
    Color(0xFFFFFFFF), Color(0xFFF5F5F5), Color(0xFFF5F5F5), Color(0xFFEAEAEA), Color(0xFFE0E0E0), Color(0xFF14833B), Color(0xFFFFFFFF),
    Color(0xFF121212), Color(0xFF5E5E5E), Color(0xFF6E6E6E), Color(0xFFE5E5E5), Color(0xFFC62828), Color(0xFFE4F4EA), false,
)

/** Artwork-derived gradients: warm amber for Hindi, indigo for English, emerald for music, lake blue for playlists and meditation. */
enum class Tone(private val top: Color, private val via: Color, private val playerVia: Color, val mini: Color, private val lightTop: Color) {
    HINDI(Color(0xFF6B3E1B), Color(0xFF3A2212), Color(0xFF341E0E), Color(0xFF3D2514), Color(0xFFE8D5C4)),
    ENGLISH(Color(0xFF1E3B5A), Color(0xFF152538), Color(0xFF122033), Color(0xFF16293F), Color(0xFFCFDCEA)),
    MUSIC(Color(0xFF245C46), Color(0xFF163327), Color(0xFF132920), Color(0xFF1B3A2D), Color(0xFFCBE3D8)),
    LAKE(Color(0xFF2B4E5C), Color(0xFF192A33), Color(0xFF16252D), Color(0xFF1D333D), Color(0xFFCDDFE6)),
    LIKED(Color(0xFF4D3494), Color(0xFF2B1F52), Color(0xFF2B1F52), Color(0xFF2B1F52), Color(0xFFDCD3F2)),
    ERROR(Color(0xFF3A1E1E), Color(0xFF121212), Color(0xFF121212), Color(0xFF3A1E1E), Color(0xFFF1D6D6)),
    CREATED(Color(0xFF253B2E), Color(0xFF121212), Color(0xFF121212), Color(0xFF253B2E), Color(0xFFD6E8DC));

    fun header(c: SonivoColors) = if (c.isDark) listOf(top, via, c.background) else listOf(lightTop, lerp(lightTop, c.background, .5f), c.background)
    fun player(c: SonivoColors) = if (c.isDark) listOf(top, playerVia, c.deepBg) else listOf(lightTop, lerp(lightTop, c.background, .6f), c.background)
    fun top(c: SonivoColors) = if (c.isDark) top else lightTop
}

val Inter = FontFamily(Font(R.font.inter_400, FontWeight.Normal), Font(R.font.inter_500, FontWeight.Medium), Font(R.font.inter_600, FontWeight.SemiBold), Font(R.font.inter_700, FontWeight.Bold))
val Devanagari = FontFamily(
    Font(R.font.noto_sans_devanagari_400, FontWeight.Normal), Font(R.font.noto_sans_devanagari_500, FontWeight.Medium),
    Font(R.font.noto_sans_devanagari_600, FontWeight.SemiBold), Font(R.font.noto_sans_devanagari_700, FontWeight.Bold),
)

object Type {
    private fun s(size: Int, line: Int, w: FontWeight, spacing: Double = 0.0) = TextStyle(
        fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = spacing.sp, platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val display = s(32, 38, FontWeight.Bold, -.5)
    val headlineLg = s(26, 32, FontWeight.Bold, -.3)
    val headlineMd = s(22, 28, FontWeight.Bold, -.2)
    val titleLg = s(18, 24, FontWeight.Bold, -.1)
    val titleMd = s(16, 22, FontWeight.Medium)
    val body = s(14, 20, FontWeight.Normal)
    val label = s(12, 16, FontWeight.Medium, .1).copy(fontFeatureSettings = "tnum")
    val overline = s(10, 14, FontWeight.Medium, 1.0)
}

object Space { val xs = 4.dp; val sm = 8.dp; val s12 = 12.dp; val md = 16.dp; val lg = 24.dp; val xl = 32.dp; val touch = 48.dp }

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
