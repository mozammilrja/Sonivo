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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.sonivo.core.model.SearchText

/** Text with Hindi passages in the Noto face that belongs to the style, whose taller letters also get a taller line. */
@Composable
fun SText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = Type.body, color: Color = Color.Unspecified, weight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null, bold: String? = null,
) {
    val devanagari = if (style.fontFamily == Display) DevanagariDisplay else Devanagari
    val hindi = remember(text) { SearchText.hasDevanagari(text) }
    val content = remember(text, bold, devanagari) {
        buildAnnotatedString {
            var i = 0
            while (i < text.length) {
                val dev = SearchText.isDevanagari(text[i])
                var j = i + 1
                while (j < text.length && (SearchText.isDevanagari(text[j]) == dev || (dev && text[j] == ' ' && text.getOrNull(j + 1)?.let(SearchText::isDevanagari) == true))) j++
                if (dev) withStyle(SpanStyle(fontFamily = devanagari)) { append(text, i, j) } else append(text, i, j)
                i = j
            }
            bold?.takeIf { it.isNotBlank() }?.let { b -> text.indexOf(b, ignoreCase = true).takeIf { it >= 0 }?.let { addStyle(SpanStyle(fontWeight = FontWeight.Bold), it, it + b.length) } }
        }
    }
    val line = if (hindi) (style.fontSize.value * 1.4f).coerceAtLeast(style.lineHeight.value).sp else style.lineHeight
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

/** Half as high as its cover, whatever size that has. Drawn, not laid out, so it works in every kind of row. */
@Composable
private fun BoxScope.Initial(letter: String) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val color = Sonivo.colors.textMuted
    val style = Type.numeral.copy(fontFamily = if (SearchText.hasDevanagari(letter)) DevanagariDisplay else Display, color = color)
    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
        val t = measurer.measure(letter, style.copy(fontSize = (minOf(size.width, size.height) * .5f).toSp(), lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified), softWrap = false)
        drawText(t, topLeft = androidx.compose.ui.geometry.Offset((size.width - t.size.width) / 2, (size.height - t.size.height) / 2))
    }
}

/** A picture from a source, never tinted. Without one: the tone of the content with its initial. */
@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, shape: Shape = AlbumShape, description: String? = null, alignment: Alignment = Alignment.Center, name: String = "", tone: Tone = Tone.PLAIN, /** Shows the whole picture on its tone instead of cutting it to the shape. */ whole: Boolean = false) {
    val c = Sonivo.colors
    Box(modifier.clip(shape).background(if (tone == Tone.PLAIN) c.elevated else tone.field(c)), Alignment.Center) {
        val res = Art.res(url)
        if (res != null) Image(painterResource(res), description, Modifier.matchParentSize(), contentScale = if (whole) ContentScale.FillWidth else ContentScale.Crop, alignment = alignment)
        else {
            val initial = name.trim().firstOrNull()?.uppercase()
            if (initial != null) Initial(initial) else SIcon(R.drawable.ic_graphic_eq, null, Modifier.fillMaxSize(.36f), tint = c.textMuted)
            if (url != null && !url.startsWith("art:")) AsyncImage(if (ImageCache.fromYouTube(url)) coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(url).diskCachePolicy(coil3.request.CachePolicy.DISABLED).build() else url, description, Modifier.matchParentSize(), contentScale = if (whole) ContentScale.FillWidth else ContentScale.Crop, alignment = alignment)
        }
    }
}

/** A word to choose, with the bar of the logo under the chosen one. No box around it. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Sonivo.colors
    Box(Modifier.heightIn(min = Space.touch).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 6.dp), Alignment.Center) {
        SText(label, style = Type.body, weight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = if (selected) c.textPrimary else c.textSecondary, maxLines = 1)
        if (selected) Box(Modifier.align(Alignment.BottomStart).padding(bottom = 7.dp).size(18.dp, 3.dp).background(c.primary))
    }
}

/** A suggestion that starts something, such as an earlier search. */
@Composable
fun Tag(label: String, onClick: () -> Unit) = Box(Modifier.heightIn(min = Space.touch).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
    Box(Modifier.border(1.dp, Sonivo.colors.selected, RoundedCornerShape(4.dp)).padding(horizontal = 14.dp, vertical = 9.dp)) { SText(label, style = Type.label, maxLines = 1) }
}

enum class PillStyle { PRIMARY, ELEVATED, OUTLINE }

/** One filled button per page; the others are outlined. */
@Composable
fun Pill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, style: PillStyle = PillStyle.PRIMARY, enabled: Boolean = true, height: Dp = 48.dp, padding: Dp = 24.dp) {
    val c = Sonivo.colors
    val filled = style == PillStyle.PRIMARY
    Box(
        modifier.heightIn(min = height).clip(CircleShape).background(if (!filled) Color.Transparent else if (enabled) c.primary else c.selected).then(if (filled) Modifier else Modifier.border(1.dp, if (enabled) c.textMuted else c.selected, CircleShape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = padding, vertical = 6.dp),
        Alignment.Center,
    ) { SText(label, style = Type.body, weight = FontWeight.SemiBold, color = if (!enabled) c.textMuted else if (filled) c.onPrimary else c.textPrimary, maxLines = 1) }
}

@Composable
fun PlayFab(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 56.dp, enabled: Boolean = true) {
    val c = Sonivo.colors
    Box(modifier.size(size).clip(CircleShape).background(if (enabled) c.primary else c.selected).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        SIcon(if (playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (playing) "Pause" else "Play", size = size * .5f, tint = if (enabled) c.onPrimary else c.textMuted)
    }
}

@Composable
fun SSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, label: String = "") {
    val c = Sonivo.colors
    val m = if (onChange != null) modifier.size(Space.touch).toggleable(checked, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = label } else modifier
    Box(m, Alignment.Center) {
        Box(Modifier.requiredSize(46.dp, 26.dp).background(if (checked) c.primary else Color.Transparent, CircleShape).border(1.5.dp, if (checked) c.primary else c.textMuted, CircleShape).padding(4.dp), if (checked) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(18.dp).background(if (checked) c.onPrimary else c.textMuted, CircleShape))
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.section, action: String? = null, note: String? = null, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(horizontal = Space.page), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SText(text, Modifier.semantics { heading() }, style, maxLines = 2)
            if (note != null) SText(note, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textMuted)
        }
        if (action != null) TextAction(action, onAction, Modifier.offset(x = 8.dp).semantics { contentDescription = "$action: $text" })
    }

@Composable
fun TextAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Sonivo.colors.textSecondary) =
    Box(modifier.heightIn(min = Space.touch).clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), Alignment.Center) { SText(label, style = Type.label, weight = FontWeight.SemiBold, color = color, maxLines = 1) }

/** The initial of Sonivo: opens the settings. */
@Composable
fun HeaderBadge(onClick: () -> Unit) {
    val c = Sonivo.colors
    Box(Modifier.size(Space.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Sonivo profile and settings" }, Alignment.Center) {
        Box(Modifier.size(34.dp).border(1.dp, c.textMuted, CircleShape), Alignment.Center) { SText("S", style = Type.titleLg.copy(fontFamily = Display)) }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) = Column(Modifier.fillMaxWidth().background(Sonivo.colors.background)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) { IconBtn(R.drawable.ic_arrow_back, "Back", onBack); Spacer(Modifier.weight(1f)); trailing() }
    if (title.isNotEmpty()) SText(title, Modifier.padding(horizontal = Space.page).padding(bottom = Space.s12).semantics { heading() }, Type.headline, maxLines = 2)
}

/** The S engraved in bars, in the accent of the theme. */
@Composable
fun Logo(size: Dp) = Image(painterResource(R.drawable.logo_wave), "Sonivo logo", Modifier.size(size), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Sonivo.colors.primary))

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Sonivo.colors.divider))
