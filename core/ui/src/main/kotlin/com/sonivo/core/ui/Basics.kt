package com.sonivo.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.sonivo.core.model.SearchText

/** Text in Inter with Hindi passages in Noto Sans Devanagari, whose taller letters also get a taller line. */
@Composable
fun SText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = Type.body, color: Color = Color.Unspecified, weight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null, bold: String? = null,
) {
    val hindi = remember(text) { SearchText.hasDevanagari(text) }
    val content = remember(text, bold) {
        buildAnnotatedString {
            var i = 0
            while (i < text.length) {
                val dev = SearchText.isDevanagari(text[i])
                var j = i + 1
                while (j < text.length && (SearchText.isDevanagari(text[j]) == dev || (dev && text[j] == ' ' && text.getOrNull(j + 1)?.let(SearchText::isDevanagari) == true))) j++
                if (dev) withStyle(SpanStyle(fontFamily = Devanagari)) { append(text, i, j) } else append(text, i, j)
                i = j
            }
            bold?.takeIf { it.isNotBlank() }?.let { b -> text.indexOf(b, ignoreCase = true).takeIf { it >= 0 }?.let { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it, it + b.length) } }
        }
    }
    val line = if (hindi) (style.fontSize.value * 1.45f).coerceAtLeast(style.lineHeight.value).sp else style.lineHeight
    Text(content, modifier, color = color, style = style.copy(lineHeight = line, fontWeight = weight ?: style.fontWeight), maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align)
}

@Composable
fun SIcon(@DrawableRes id: Int, description: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), description, modifier.size(size), tint)

/** 48 dp touch target around an icon. */
@Composable
fun IconBtn(@DrawableRes id: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current, enabled: Boolean = true) =
    Box(modifier.size(Space.touch).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        SIcon(id, description, size = size, tint = if (enabled) tint else tint.copy(alpha = .35f))
    }

object Art {
    /** Pictures of the sample catalog, addressed as `art:<name>`. Only debug builds fill this in: their usage rights are not confirmed. */
    var bundled: Map<String, Int> = emptyMap()
    fun res(url: String?): Int? = url?.takeIf { it.startsWith("art:") }?.let { bundled[it.removePrefix("art:")] }
}

@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(4.dp), description: String? = null, alignment: Alignment = Alignment.Center) {
    val c = Sonivo.colors
    Box(modifier.clip(shape).background(c.elevated), Alignment.Center) {
        val res = Art.res(url)
        if (res != null) Image(painterResource(res), description, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = alignment)
        else {
            SIcon(R.drawable.ic_queue_music, null, Modifier.fillMaxSize(.4f), tint = c.textMuted)
            if (url != null && !url.startsWith("art:")) AsyncImage(if (ImageCache.fromYouTube(url)) coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(url).diskCachePolicy(coil3.request.CachePolicy.DISABLED).build() else url, description, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = alignment)
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, height: Dp = 32.dp) {
    val c = Sonivo.colors
    // 32 dp to look at, 48 dp to touch.
    Box(Modifier.height(Space.touch).clip(CircleShape).selectable(selected, role = Role.Tab, onClick = onClick), Alignment.Center) {
        Box(Modifier.height(height).background(if (selected) c.primary else c.elevated, CircleShape).padding(horizontal = Space.md), Alignment.Center) {
            SText(label, style = Type.label, weight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = if (selected) c.onPrimary else c.textPrimary, maxLines = 1)
        }
    }
}

enum class PillStyle { PRIMARY, WHITE, ELEVATED, OUTLINE }

@Composable
fun Pill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, style: PillStyle = PillStyle.PRIMARY, enabled: Boolean = true, height: Dp = 48.dp, padding: Dp = 28.dp) {
    val c = Sonivo.colors
    val (bg, fg) = when (style) {
        PillStyle.PRIMARY -> c.primary to c.onPrimary; PillStyle.WHITE -> c.textPrimary to c.background; PillStyle.ELEVATED -> c.elevated to c.textPrimary; PillStyle.OUTLINE -> Color.Transparent to c.textPrimary
    }
    Box(
        modifier.heightIn(min = height).clip(CircleShape).background(if (enabled) bg else bg.copy(alpha = .4f)).then(if (style == PillStyle.OUTLINE) Modifier.border(1.dp, c.selected, CircleShape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = padding, vertical = 6.dp),
        Alignment.Center,
    ) { SText(label, style = Type.body, weight = FontWeight.Bold, color = fg, maxLines = 1) }
}

/** The green play button of detail pages. */
@Composable
fun PlayFab(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 56.dp, enabled: Boolean = true) {
    val c = Sonivo.colors
    Box(modifier.size(size).shadow(8.dp, CircleShape).background(if (enabled) c.primary else c.selected, CircleShape).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        SIcon(if (playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (playing) "Pause" else "Play", size = size * .54f, tint = c.onPrimary)
    }
}

@Composable
fun SSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, label: String = "") {
    val c = Sonivo.colors
    val m = if (onChange != null) modifier.size(Space.touch).toggleable(checked, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = label } else modifier
    Box(m, Alignment.Center) {
        Box(Modifier.requiredSize(44.dp, 24.dp).background(if (checked) c.primary else c.selected, CircleShape).then(if (!checked && !c.isDark) Modifier.border(1.dp, c.textMuted, CircleShape) else Modifier).padding(2.dp), if (checked) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(20.dp).background(if (checked) c.onPrimary else c.textSecondary, CircleShape))
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.headlineMd, action: String? = null, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(horizontal = Space.md), verticalAlignment = Alignment.CenterVertically) {
        SText(text, Modifier.weight(1f).semantics { heading() }, style, maxLines = 2)
        if (action != null) TextAction(action, onAction)
    }

@Composable
fun TextAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Sonivo.colors.textSecondary) =
    Box(modifier.heightIn(min = Space.touch).clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), Alignment.Center) { SText(label, style = Type.label, color = color, maxLines = 1) }

/** Green circle with the S: opens the settings. */
@Composable
fun HeaderBadge(onClick: () -> Unit) {
    val c = Sonivo.colors
    Box(Modifier.size(Space.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Sonivo profile and settings" }, Alignment.Center) {
        Box(Modifier.size(36.dp).background(c.primary, CircleShape), Alignment.Center) { SText("S", weight = FontWeight.Bold, color = c.onPrimary) }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, style: TextStyle = Type.headlineMd, trailing: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().background(Sonivo.colors.background).padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(R.drawable.ic_arrow_back, "Back", onBack)
        Spacer(Modifier.width(Space.sm))
        SText(title, Modifier.weight(1f).semantics { heading() }, style, maxLines = 1)
        trailing()
    }

@Composable
fun Logo(size: Dp, circle: Boolean = true) {
    val c = Sonivo.colors
    Box(Modifier.size(size).then(if (circle) Modifier.background(if (c.isDark) c.surface else DarkColors.background, CircleShape) else Modifier), Alignment.Center) {
        Image(painterResource(R.drawable.logo_wave), "Sonivo logo", Modifier.fillMaxSize(.74f))
    }
}

fun Modifier.vertical(colors: List<Color>) = background(Brush.verticalGradient(colors))
