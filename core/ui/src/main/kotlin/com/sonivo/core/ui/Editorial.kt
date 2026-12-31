package com.sonivo.core.ui

import androidx.compose.ui.res.stringResource
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sonivo.core.model.*

// Fields, tags, messages; then boxes that hold several things; then sheets.
val ControlShape = RoundedCornerShape(4.dp)
val PanelShape = RoundedCornerShape(8.dp)
val SheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
// The shape tells what something is.
val AlbumShape = RoundedCornerShape(2.dp)
val PodcastShape = RoundedCornerShape(20)
/** The same podcast corner at the size of the player, where a fifth of the side would be far too round. */
val PlayerCoverShape = RoundedCornerShape(20.dp)
val VideoShape = RoundedCornerShape(4.dp)
val BookShape = RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 6.dp, bottomEnd = 6.dp)
/** A round arch over straight sides, like a window of a haveli. For people. */
val ArchShape = GenericShape { size, _ ->
    val r = size.width / 2
    moveTo(0f, size.height); lineTo(0f, r); arcTo(Rect(0f, 0f, size.width, size.width), 180f, 180f, false); lineTo(size.width, size.height); close()
}

/** Android's switch for animations. When it is off, the bars stand still. */
@Composable
fun animationsOn(): Boolean { val r = LocalContext.current.contentResolver; return remember { Settings.Global.getFloat(r, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f } }

private fun DrawScope.bar(x: Float, w: Float, h: Float, color: Color) = drawRoundRect(color, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))

/** The engraving of the logo as a small moving mark beside what is playing. */
@Composable
fun PlayingBars(modifier: Modifier = Modifier, playing: Boolean = true, color: Color = Sonivo.colors.primary, description: String? = stringResource(R.string.playing_now)) {
    val move = if (playing && animationsOn()) rememberInfiniteTransition(label = "bars").animateFloat(0f, 1f, infiniteRepeatable(tween(1_400, easing = LinearEasing), RepeatMode.Restart), label = "bars").value else .2f
    Canvas(modifier.size(16.dp, 14.dp).then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)) {
        repeat(4) { i -> bar(i * size.width / 4 + 1.dp.toPx(), 2.dp.toPx(), size.height * (.45f + .5f * kotlin.math.abs(kotlin.math.sin((move + i * .23f) * 2 * Math.PI)).toFloat()), color) }
    }
}

/** Progress as a row of bars: the played ones are taller and lit. */
@Composable
fun SeekBars(fraction: Float, modifier: Modifier = Modifier, lit: Color = Sonivo.colors.highlight, rest: Color = Sonivo.colors.textMuted) = Canvas(modifier.fillMaxWidth().height(28.dp)) {
    val step = 6.dp.toPx(); val w = 2.dp.toPx(); val n = (size.width / step).toInt(); val at = (n * fraction.coerceIn(0f, 1f))
    for (i in 0 until n) { val on = i < at; val head = i == at.toInt().coerceAtMost(n - 1); bar(i * step, w, if (head) size.height else if (on) size.height * .72f else size.height * .36f, if (on || head) lit else rest.copy(alpha = .6f)) }
}

/** The scale of a tuning dial. [seed] sets the needle, so that every station has its own place. */
@Composable
fun Dial(seed: String, modifier: Modifier = Modifier, needle: Boolean = true) {
    val c = Sonivo.colors
    Canvas(modifier) {
        val step = 7.dp.toPx(); val w = 1.5.dp.toPx(); val n = (size.width / step).toInt().coerceAtLeast(1); val at = 1 + (seed.hashCode() and 0x7fffffff) % (n - 2).coerceAtLeast(1)
        for (i in 0 until n) if (needle && i == at) bar(i * step, 3.dp.toPx(), size.height, c.highlight) else bar(i * step, w, size.height * (if (i % 5 == 0) .62f else .34f), c.textMuted.copy(alpha = .8f))
    }
}

/** Two edges above the cover: a playlist holds several things. */
@Composable
fun Stack(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Column(modifier) {
    val c = Sonivo.colors
    Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(.76f).height(2.dp).background(c.textMuted.copy(alpha = .55f))); Spacer(Modifier.height(2.dp))
    Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(.88f).height(2.dp).background(c.textMuted)); Spacer(Modifier.height(2.dp))
    Box(Modifier.weight(1f).fillMaxWidth(), content = content)
}

fun AudioSeries.tone() = when (kind) {
    SeriesKind.STATION, SeriesKind.MEDITATION -> Tone.LAKE; SeriesKind.ALBUM, SeriesKind.SINGLE, SeriesKind.KEERTAN -> Tone.MUSIC
    else -> if (language == ContentLanguage.ENGLISH) Tone.ENGLISH else Tone.HINDI
}
fun AudioTrack.tone() = when (kind) { TrackKind.RADIO, TrackKind.MEDITATION -> Tone.LAKE; TrackKind.MUSIC -> Tone.MUSIC; TrackKind.DISCOURSE -> if (language == ContentLanguage.ENGLISH) Tone.ENGLISH else Tone.HINDI }
val SeriesKind.shape get() = when (this) { SeriesKind.PODCAST, SeriesKind.SERIES -> PodcastShape; SeriesKind.AUDIOBOOK -> BookShape; else -> AlbumShape }
val SeriesKind.ratio get() = if (this == SeriesKind.AUDIOBOOK) 2 / 3f else 1f

/** The cover of a series in the shape of its kind. [modifier] sets the width. */
@Composable
fun SeriesCover(s: AudioSeries, modifier: Modifier = Modifier) =
    if (s.kind == SeriesKind.STATION) StationTile(s.id, modifier.aspectRatio(1f)) else Artwork(s.artworkUrl, modifier.aspectRatio(s.kind.ratio), s.kind.shape, name = s.title, tone = s.tone(), whole = s.kind == SeriesKind.AUDIOBOOK, alignment = if (s.kind == SeriesKind.AUDIOBOOK) Alignment.BottomCenter else Alignment.Center)

@Composable
private fun StationTile(id: String, modifier: Modifier) = Box(modifier.clip(AlbumShape).background(Tone.LAKE.field(Sonivo.colors)), Alignment.Center) { Dial(id, Modifier.fillMaxWidth(.78f).fillMaxHeight(.5f)) }

/** The same inside a square of [size], for lists that mix kinds. */
@Composable
fun SeriesThumb(s: AudioSeries, size: Dp = Sizing.thumb) = Box(Modifier.size(size), Alignment.Center) { if (s.kind == SeriesKind.AUDIOBOOK) Artwork(s.artworkUrl, Modifier.fillMaxHeight().aspectRatio(2 / 3f), BookShape, name = s.title, tone = s.tone(), whole = true) else SeriesCover(s, Modifier.fillMaxSize()) }

@Composable
fun PersonThumb(name: String, url: String?, size: Dp = Sizing.thumb) = Box(Modifier.size(size), Alignment.Center) { Artwork(url, Modifier.fillMaxHeight().aspectRatio(3 / 4f), ArchShape, name = name, alignment = Alignment.TopCenter) }

/** A series on a shelf. Books are tall, stations wide. */
@Composable
fun SeriesCard(s: AudioSeries, onClick: () -> Unit, modifier: Modifier = Modifier, wide: Boolean = false) {
    val c = Sonivo.colors
    if (s.kind == SeriesKind.STATION) return StationCard(s, onClick, if (wide) modifier.fillMaxWidth() else modifier.width(Sizing.station))
    Column((if (wide) modifier.fillMaxWidth() else modifier.width(if (s.kind == SeriesKind.AUDIOBOOK) Sizing.book else Sizing.card)).clickable(role = Role.Button, onClick = onClick)) {
        SeriesCover(s, Modifier.fillMaxWidth())
        SText(s.title, Modifier.padding(top = Space.sm), Type.body, weight = FontWeight.Medium, maxLines = 2)
        SText(s.subtitle(), Modifier.padding(top = Space.line), Type.label, c.textSecondary, maxLines = if (largeText()) 2 else 1)
    }
}

@Composable
fun StationCard(s: AudioSeries, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Sonivo.colors
    Column(modifier.clip(AlbumShape).background(Tone.LAKE.field(c)).clickable(role = Role.Button, onClick = onClick).padding(Space.md)) {
        Dial(s.id, Modifier.fillMaxWidth().height(34.dp))
        SText(s.title, Modifier.padding(top = Space.s12), Type.titleMd, maxLines = 1)
        SText(s.subtitle(), Modifier.padding(top = Space.line), Type.label, c.textSecondary, maxLines = 1)
    }
}

@Composable
fun PersonCard(name: String, url: String?, onClick: () -> Unit, modifier: Modifier = Modifier.width(Sizing.person)) = Column(modifier.clickable(role = Role.Button, onClick = onClick)) {
    Artwork(url, Modifier.fillMaxWidth().aspectRatio(3 / 4f), ArchShape, name = name, alignment = Alignment.TopCenter)
    SText(name, Modifier.padding(top = Space.sm), Type.body, weight = FontWeight.Medium, maxLines = 2)
}

/** The sections of Home: the main tabs, the chosen one in the accent. */
@Composable
fun <T> Masthead(sections: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = Sonivo.colors
    val scroll = rememberScrollState()
    val places = remember { HashMap<T, Int>() }
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { Space.page.roundToPx() }
    // The chosen section stands at the left margin, like everything below it.
    androidx.compose.runtime.LaunchedEffect(chosen, sections.size) { androidx.compose.runtime.withFrameNanos { }; places[chosen]?.let { scroll.animateScrollTo((it - margin).coerceAtLeast(0)) } }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = Space.page).padding(bottom = Space.xs), Arrangement.spacedBy(Space.sm)) {
        sections.forEach { (value, label) ->
            val on = value == chosen
            val ground by androidx.compose.animation.animateColorAsState(if (on) c.primary else c.elevated, label = "tab"); val words by androidx.compose.animation.animateColorAsState(if (on) c.onPrimary else c.textPrimary, label = "tabText")
            Box(Modifier.heightIn(min = Space.touch).onPlaced { places[value] = it.positionInParent().x.toInt() }.selectable(on, remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.Tab) { onChoose(value) }, Alignment.Center) {
                Box(Modifier.heightIn(min = Sizing.tab).clip(CircleShape).background(ground).padding(horizontal = 18.dp, vertical = Space.sm), Alignment.Center) {
                    SText(label, style = Type.body, weight = FontWeight.SemiBold, color = words, maxLines = 1)
                }
            }
        }
    }
}

/** The opening of a page: a picture across the full width with the title over its lower edge. */
@Composable
fun CoverStory(title: String, line: String, artworkUrl: String?, tone: Tone, playing: Boolean, onOpen: () -> Unit, onPlay: (() -> Unit)?, modifier: Modifier = Modifier) {
    // Leaves room for the head of the page, the mini player and the tabs, so that title and line are never under them on a small phone.
    val window = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val height = minOf(maxWidth / .92f, 440.dp, (window - 330.dp).coerceAtLeast(260.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = height).clickable(role = Role.Button, onClickLabel = stringResource(R.string.open), onClick = onOpen), Alignment.BottomStart) {
            Artwork(artworkUrl, Modifier.matchParentSize(), RoundedCornerShape(0.dp), name = title, tone = tone)
            // The only shade in the app. It belongs to the text, so that every line stays readable on a white cover too.
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(72.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Shade.soft))))
                Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Shade.soft, Shade.deep))).padding(horizontal = Space.page).padding(bottom = Space.page), Arrangement.spacedBy(Space.md), Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        SText(title, Modifier.semantics { heading() }, Type.cover, DarkColors.textPrimary, maxLines = 3)
                        SText(line, Modifier.padding(top = Space.sm), Type.body, DarkColors.textPrimary, maxLines = 2)
                    }
                    if (onPlay != null) Box(Modifier.size(Sizing.play).clip(CircleShape).background(DarkColors.primary).clickable(role = Role.Button, onClick = onPlay), Alignment.Center) { SIcon(if (playing) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill, if (playing) stringResource(R.string.pause_2, title) else stringResource(R.string.play_2, title), size = Sizing.iconHead, tint = DarkColors.onPrimary) }
                }
            }
        }
    }
}

/** A flat field of the content's tone behind the head of a page. */
@Composable
fun ToneField(tone: Tone, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().background(tone.field(Sonivo.colors)).statusBarsPadding(), content = content)

/** Head of an album, playlist or book: cover, title, what it is, actions. Everything starts at the same left edge. */
@Composable
fun DetailHead(tone: Tone, title: String, onBack: () -> Unit, cover: (@Composable () -> Unit)?, about: @Composable ColumnScope.() -> Unit, actions: @Composable RowScope.() -> Unit) = ToneField(tone) {
    IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack, Modifier.padding(start = Space.sm, top = Space.xs))
    Column(Modifier.padding(horizontal = Space.page).padding(top = Space.sm)) {
        if (cover != null) { cover(); Spacer(Modifier.height(Space.page)) }
        SText(title, Modifier.semantics { heading() }, Type.headline, maxLines = 4)
        about()
    }
    // The icons carry 12 dp of touch area, so their pictures line up with the text above.
    Row(Modifier.fillMaxWidth().padding(start = Space.sm, end = Space.page, top = Space.s12, bottom = Space.page), verticalAlignment = Alignment.CenterVertically, content = actions)
}
