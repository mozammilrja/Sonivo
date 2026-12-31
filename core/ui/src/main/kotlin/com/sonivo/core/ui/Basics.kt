package com.sonivo.core.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.stringResource
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.sonivo.core.model.LanguageFilter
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

/** The listener reads with much larger letters: things stand below each other instead of beside, so that no word is broken. */
@Composable
fun largeText() = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f

/** What a screen reader says for something without words. */
fun Modifier.described(text: String) = semantics { contentDescription = text }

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

/** A filter: quiet outline, filled when chosen. Second to the tabs of [Masthead]. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Sonivo.colors
    Box(Modifier.heightIn(min = Space.touch).selectable(selected, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick), Alignment.Center) {
        Box(Modifier.sizeIn(Space.touch, Sizing.chip).clip(CircleShape).background(if (selected) c.selected else Color.Transparent).border(1.dp, if (selected) c.primary else c.divider, CircleShape).padding(horizontal = Space.gap, vertical = Space.s6), Alignment.Center) {
            SText(label, style = Type.label, weight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = if (selected) c.textPrimary else c.textSecondary, maxLines = 1)
        }
    }
}

/** Filters in one line that scrolls. The first one stands at the page margin. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.page), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically, content)

/** A suggestion that starts something, such as an earlier search. */
@Composable
fun Tag(label: String, onClick: () -> Unit) = Box(Modifier.heightIn(min = Space.touch).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
    Box(Modifier.border(1.dp, Sonivo.colors.selected, ControlShape).padding(horizontal = 14.dp, vertical = 9.dp)) { SText(label, style = Type.label, maxLines = 1) }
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
fun PlayFab(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = Sizing.play, enabled: Boolean = true) {
    val c = Sonivo.colors
    Box(modifier.size(size).clip(CircleShape).background(if (enabled) c.primary else c.selected).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        SIcon(if (playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (playing) stringResource(R.string.pause) else stringResource(R.string.play), size = size * .5f, tint = if (enabled) c.onPrimary else c.textMuted)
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
            if (note != null) SText(note, Modifier.padding(top = Space.line), Type.label, Sonivo.colors.textMuted)
        }
        if (action != null) TextAction(action, onAction, Modifier.offset(x = 8.dp).semantics { contentDescription = "$action: $text" })
    }

@Composable
fun TextAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Sonivo.colors.textSecondary) =
    Box(modifier.heightIn(min = Space.touch).clip(ControlShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), Alignment.Center) { SText(label, style = Type.label, weight = FontWeight.SemiBold, color = color, maxLines = 1) }

/** The initial of Sonivo: opens the settings. */
@Composable
fun HeaderBadge(onClick: () -> Unit) {
    val c = Sonivo.colors
    Box(Modifier.size(Space.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).described(stringResource(R.string.settings)), Alignment.Center) {
        Box(Modifier.size(34.dp).border(1.dp, c.textMuted, CircleShape), Alignment.Center) { SText("S", style = Type.titleLg.copy(fontFamily = Display)) }
    }
}

/** A word at the end of a [TopBar]. Its last letter stands at the page margin, like everything below it. */
@Composable
fun TopAction(label: String, onClick: () -> Unit, color: Color = Sonivo.colors.primary) = TextAction(label, onClick, Modifier.padding(end = Space.xs), color)

/** Light icons in the status bar for a page that is dark in both themes. */
@Composable
fun DarkPageBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        val bars = (view.context as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }; val status = bars?.isAppearanceLightStatusBars; val navigation = bars?.isAppearanceLightNavigationBars
        bars?.isAppearanceLightStatusBars = false; bars?.isAppearanceLightNavigationBars = false
        onDispose { if (status != null) bars.isAppearanceLightStatusBars = status; if (navigation != null) bars.isAppearanceLightNavigationBars = navigation }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) = Column(Modifier.fillMaxWidth().background(Sonivo.colors.background)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.sm, vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) { IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack); Spacer(Modifier.weight(1f)); trailing() }
    if (title.isNotEmpty()) SText(title, Modifier.padding(horizontal = Space.page).padding(bottom = Space.md).semantics { heading() }, Type.headline, maxLines = 2)
}

/** The S engraved in bars, in the accent of the theme. */
@Composable
fun Logo(size: Dp) = Image(painterResource(R.drawable.logo_wave), stringResource(R.string.sonivo_logo), Modifier.size(size), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Sonivo.colors.primary))

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Sonivo.colors.divider))

/** All languages as tiles, each with a letter of its script. The same on every page that asks for languages. */
@Composable
fun LanguageGrid(chosen: Collection<String>, onToggle: (LanguageFilter) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val all = LanguageFilter.entries
    // Three beside each other on a phone, fewer when the letters are large, more when the phone is turned.
    val columns = if (largeText()) 1 else (maxWidth / (104.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale)).toInt().coerceIn(1, if (maxWidth < 560.dp) 3 else 6)
    val cell = (maxWidth - Space.s12 * (columns - 1)) / columns
    Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
        all.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s12)) {
                // The last tile fills its line, so the block ends in a straight edge.
                row.forEach { l -> val span = if (l == all.last()) columns - row.size + 1 else 1; LanguageTile(l, l.name in chosen, { onToggle(l) }, Modifier.width(cell * span + Space.s12 * (span - 1))) }
            }
        }
    }
}

@Composable
private fun LanguageTile(l: LanguageFilter, on: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = Sonivo.colors
    Box(modifier.clip(PanelShape).background(if (on) Tone.LIKED.field(c) else c.surface).border(if (on) 2.dp else 1.dp, if (on) c.primary else c.divider, PanelShape).toggleable(on, role = Role.Checkbox) { onClick() }.padding(Space.s12)) {
        Column {
            // A picture, not text: it keeps its size with large letters and is never shortened. High enough for Devanagari, so all names stand on one line.
            Box(Modifier.height(Space.touch).clearAndSetSemantics { }, Alignment.CenterStart) {
                val tint = if (on) c.primary else c.textSecondary
                val size = with(androidx.compose.ui.platform.LocalDensity.current) { Sizing.iconSkip.toSp() }
                l.letter?.let { Text(it, Modifier.wrapContentSize(unbounded = true), tint, style = Type.numeral.copy(fontSize = size, lineHeight = size * 1.4f, fontFamily = if (SearchText.hasDevanagari(it)) DevanagariDisplay else Display), overflow = TextOverflow.Visible, softWrap = false) } ?: SIcon(R.drawable.ic_globe, null, size = Sizing.iconSkip, tint = tint)
            }
            SText(stringResource(l.label), Modifier.padding(top = Space.xs), Type.body, c.textPrimary, FontWeight.Medium, 1)
        }
        SIcon(if (on) R.drawable.ic_check_circle_fill else R.drawable.ic_radio_button_unchecked, null, Modifier.align(Alignment.TopEnd), Sizing.icon, if (on) c.primary else c.textMuted)
    }
}

/** The field to type into, or to tap for a page where one can. Round like the tabs; its edge lights up while typing. A search field starts with [icon]. */
@Composable
fun FieldBox(modifier: Modifier = Modifier, active: Boolean = false, @DrawableRes icon: Int? = null, content: @Composable RowScope.() -> Unit) {
    val c = Sonivo.colors
    Row(modifier.heightIn(min = Sizing.field).clip(CircleShape).background(c.elevated).border(if (active) 2.dp else 1.dp, if (active) c.primary else c.divider, CircleShape).padding(start = if (icon != null) 18.dp else Space.page), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
        if (icon != null) SIcon(icon, null, size = 22.dp, tint = c.primary)
        content()
    }
}

/** The one kind of question the app asks: title, consequence, what happens, way out. */
@Composable
fun Confirm(title: String, body: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit) = Dialog(title, action, onClose, { onConfirm(); onClose() }) { SText(body, color = Sonivo.colors.textSecondary) }

@Composable
fun Dialog(title: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit, body: @Composable () -> Unit) = androidx.compose.material3.AlertDialog(
    onClose, containerColor = Sonivo.colors.elevated, shape = PanelShape, title = { SText(title, style = Type.section) }, text = body,
    confirmButton = { TextAction(action, onConfirm, color = Sonivo.colors.primary) }, dismissButton = { TextAction(stringResource(R.string.cancel), onClose) },
)
