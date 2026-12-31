package com.sonivo.core.ui

import androidx.compose.ui.res.stringResource
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonivo.core.model.*

/** Sources often don't tell the number of tracks before the series is opened. */
fun AudioSeries.size(res: Resources) = if (trackCount > 0 && kind != SeriesKind.STATION) res.count(kind.parts, trackCount) else null
fun AudioSeries.subtitle(res: Resources) = when (kind) {
    SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST -> listOfNotNull(artistName, size(res))
    SeriesKind.STATION -> listOf(res.getString(R.string.live), artistName)
    else -> listOfNotNull(res.getString(kind.label), size(res) ?: artistName)
}.joinToString(" · ")
fun AudioTrack.subtitle(res: Resources) = when {
    kind == TrackKind.RADIO -> res.getString(R.string.live) + " · $artistName"
    publishedAt > 1 -> listOfNotNull(java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(publishedAt)), Durations.clock(durationMs).takeIf { durationMs > 0 }).joinToString(" · ")
    durationMs > 0 -> "$artistName · ${Durations.clock(durationMs)}"
    else -> artistName
}
@Composable fun AudioSeries.size() = size(LocalResources.current)
@Composable fun AudioSeries.subtitle() = subtitle(LocalResources.current)
@Composable fun AudioTrack.subtitle() = subtitle(LocalResources.current)
fun AudioTrack.numbered() = if (kind == TrackKind.DISCOURSE && publishedAt == 0L) "%02d. %s".format(number, title) else title
/** For lists that mix series. */
fun AudioTrack.shortTitle() = if (kind == TrackKind.DISCOURSE && publishedAt == 0L) "$seriesTitle #%02d".format(number) else title
@Composable
fun HistoryItem.left() = when {
    track.kind == TrackKind.RADIO -> stringResource(R.string.live_radio)
    completed -> stringResource(R.string.completed)
    track.durationMs > 0 -> stringResource(R.string.min_left, ((track.durationMs - positionMs) / 60_000).coerceAtLeast(1))
    else -> track.artistName
}

/** Compact borderless track row. [showArt] is off on series pages, where every row would repeat the cover. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: AudioTrack, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, showArt: Boolean = true, title: String = track.title,
    subtitle: String = track.subtitle(), downloaded: Boolean = false, artSize: Dp = 48.dp, leading: (@Composable () -> Unit)? = null, /** Place in the list, in a column of its own so that all titles start at the same edge. */ number: Int? = null, trailing: @Composable RowScope.() -> Unit = { MoreButton(track) },
) {
    val c = Sonivo.colors
    val nav = LocalNavigator.current
    val lines = if (largeText()) 2 else 1
    Row(
        modifier.fillMaxWidth().heightIn(min = Sizing.row).combinedClickable(onLongClick = { nav.trackOptions(track) }, onLongClickLabel = stringResource(R.string.track_options), role = Role.Button, onClick = onClick)
            .padding(start = Space.page, end = Space.sm, top = Space.sm, bottom = Space.sm).alpha(if (track.available) 1f else .5f),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.gap),
    ) {
        leading?.invoke()
        if (number != null) Box(Modifier.width(with(androidx.compose.ui.platform.LocalDensity.current) { 34.sp.toDp() })) { if (active) PlayingBars() else SText("$number", style = Type.time, color = c.textMuted, maxLines = 1) }
        if (showArt) Box(Modifier.size(artSize)) { Artwork(track.artworkUrl, Modifier.fillMaxSize(), if (track.kind == TrackKind.DISCOURSE) PodcastShape else AlbumShape, name = track.title, tone = track.tone()) }
        Column(Modifier.weight(1f)) {
            SText(title, style = Type.body, weight = FontWeight.Medium, color = if (active) c.primary else c.textPrimary, maxLines = lines)
            Row(Modifier.padding(top = Space.line), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
                if (active && number == null) PlayingBars() else if (downloaded) SIcon(R.drawable.ic_arrow_circle_down, stringResource(R.string.downloaded), size = 14.dp, tint = c.primary)
                SText(if (track.available) subtitle else stringResource(R.string.not_available_from_the_source), style = Type.label, color = c.textSecondary, maxLines = lines)
            }
        }
        if (track.available) trailing() else Box(Modifier.size(Space.touch), Alignment.Center) { SIcon(R.drawable.ic_do_not_disturb_on, stringResource(R.string.not_available), size = Sizing.icon) }
    }
}

@Composable
fun MoreButton(track: AudioTrack) { val nav = LocalNavigator.current; IconBtn(R.drawable.ic_more_vert, stringResource(R.string.options_for, track.title), { nav.trackOptions(track) }, size = Sizing.icon, tint = Sonivo.colors.textSecondary) }

@Composable
fun MediaCard(title: String, subtitle: String, artworkUrl: String?, onClick: () -> Unit, modifier: Modifier = Modifier.width(144.dp)) =
    Column(modifier.clip(ControlShape).clickable(onClick = onClick)) {
        Artwork(artworkUrl, Modifier.fillMaxWidth().aspectRatio(1f))
        SText(title, Modifier.padding(top = Space.sm), Type.body, weight = FontWeight.Medium, maxLines = 1)
        SText(subtitle, Modifier.padding(top = Space.line), Type.label, Sonivo.colors.textSecondary, maxLines = 1)
    }

private val categoryArt = mapOf(
    "hindi" to "ripple", "english" to "light_ray", "music" to "flute", "meditation" to "lake", "songs" to "forest", "keertans" to "silk",
    "buddha" to "lotus", "krishna" to "mountains", "kabir" to "leaf", "zen" to "zen_garden", "sufi" to "silk", "ashtavakra" to "ripple",
)
/** Neighbours in a list never share a tone, neither beside nor below each other. */
fun tileTone(place: Int) = categoryTone[(place / 2 * 2 + place % 2 + place / 2) % categoryTone.size]
private val categoryTone = listOf(Tone.HINDI, Tone.ENGLISH, Tone.MUSIC, Tone.LAKE, Tone.LIKED)

/** A word on a flat tone, with a picture at the edge where there is one. */
@Composable
fun TopicTile(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, tone: Tone = tileTone(title.hashCode() and 0xffff), artworkUrl: String? = null) =
    Row(modifier.heightIn(min = 72.dp).height(IntrinsicSize.Min).clip(AlbumShape).background(tone.field(Sonivo.colors)).clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        SText(title, Modifier.weight(1f).padding(start = Space.s12, end = Space.xs, top = Space.s12, bottom = Space.s12), Type.tile, maxLines = 2)
        if (artworkUrl != null) Artwork(artworkUrl, Modifier.width(48.dp).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape)
    }

@Composable
fun CategoryTile(category: AudioCategory, onClick: () -> Unit, modifier: Modifier = Modifier, place: Int = 0) = TopicTile(category.title, onClick, modifier, tileTone(place), artworkUrl = category.artworkUrl ?: categoryArt[category.id]?.let { "art:$it" }?.takeIf { Art.res(it) != null })

/** One thing in a list: its cover in the shape of its kind, a title and what it is. */
@Composable
fun LibraryRow(
    title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier, artworkUrl: String? = null, round: Boolean = false, size: Dp = 56.dp, pinned: Boolean = false,
    cover: (@Composable () -> Unit)? = null, trailing: @Composable () -> Unit = {},
) = Row(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Space.page, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.gap)) {
    if (cover != null) cover() else if (round) PersonThumb(title, artworkUrl, size) else Artwork(artworkUrl, Modifier.size(size), name = title)
    Column(Modifier.weight(1f)) {
        SText(title, style = Type.body, weight = FontWeight.Medium, maxLines = if (largeText()) 2 else 1)
        Row(Modifier.padding(top = Space.line), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (pinned) SIcon(R.drawable.ic_push_pin, stringResource(R.string.pinned), size = 12.dp, tint = Sonivo.colors.primary)
            SText(subtitle, style = Type.label, color = Sonivo.colors.textSecondary, maxLines = if (largeText()) 2 else 1)
        }
    }
    trailing()
}

@Composable
fun Chevron() = SIcon(R.drawable.ic_chevron_right, null, size = Sizing.icon, tint = Sonivo.colors.textSecondary)

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, color: Color = Sonivo.colors.primary, track: Color = Sonivo.colors.divider) =
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) { Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(color, CircleShape)) }

/** A page without content: what is the case, and what to do. Left aligned like all text, without a picture. */
@Composable
fun MessageState(title: String, body: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, action: String? = null, style: PillStyle = PillStyle.PRIMARY, onAction: () -> Unit = {}) {
    val c = Sonivo.colors
    Column(Modifier.fillMaxSize().then(modifier).padding(horizontal = Space.page, vertical = Space.lg), Arrangement.Center) {
        if (icon != null) SIcon(icon, null, Modifier.padding(bottom = Space.s12), size = 28.dp, tint = c.highlight)
        SText(title, Modifier.semantics { heading() }, Type.headline)
        SText(body, Modifier.padding(top = Space.sm).widthIn(max = 420.dp), Type.body, c.textSecondary)
        if (action != null) Pill(action, onAction, Modifier.padding(top = Space.lg), style)
    }
}

/** A plain remark between two hairlines. */
@Composable
fun Notice(title: String, body: String, @DrawableRes icon: Int? = null, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val c = Sonivo.colors
    Column(modifier.padding(horizontal = Space.page).fillMaxWidth()) {
        Hairline()
        Row(Modifier.padding(vertical = Space.s12), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
            if (icon != null) SIcon(icon, null, size = Sizing.icon, tint = c.highlight)
            Column(Modifier.weight(1f)) { SText(title, style = Type.body, weight = FontWeight.SemiBold); if (body.isNotEmpty()) SText(body, Modifier.padding(top = Space.line), Type.label, c.textSecondary) }
            if (action != null) TextAction(action, onAction, color = c.primary)
        }
        Hairline()
    }
}

@Composable
internal fun Bone(modifier: Modifier, radius: Dp = 4.dp) = Box(modifier.clip(RoundedCornerShape(radius)).background(Sonivo.colors.surface))

@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val a = if (animationsOn()) rememberInfiniteTransition(label = "loading").animateFloat(1f, .6f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "loading").value else 1f
    Column(modifier.fillMaxWidth().clipToBounds().alpha(a).described(stringResource(R.string.loading)), Arrangement.spacedBy(Space.xl)) {
        Bone(Modifier.fillMaxWidth().aspectRatio(.92f), 0.dp)
        Column(Modifier.padding(horizontal = Space.page), Arrangement.spacedBy(Space.md)) { Bone(Modifier.size(170.dp, 24.dp)); Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), Arrangement.spacedBy(Space.s12)) { repeat(4) { Box(Modifier.size(120.dp, 160.dp).clip(ArchShape).background(Sonivo.colors.surface)) } } }
        Column(Modifier.padding(horizontal = Space.page), Arrangement.spacedBy(Space.md)) { Bone(Modifier.size(140.dp, 24.dp)); Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), Arrangement.spacedBy(Space.s12)) { repeat(4) { Box(Modifier.size(116.dp, 174.dp).clip(BookShape).background(Sonivo.colors.surface)) } } }
    }
}

@Composable
fun ListSkeleton(rows: Int = 6) = Column { repeat(rows) { Row(Modifier.padding(horizontal = Space.page, vertical = Space.sm), Arrangement.spacedBy(Space.gap), Alignment.CenterVertically) { Bone(Modifier.size(48.dp)); Column(verticalArrangement = Arrangement.spacedBy(Space.s6)) { Bone(Modifier.size(180.dp, 14.dp)); Bone(Modifier.size(110.dp, 12.dp)) } } } }

/** Version-safe text sharing. */
@Composable
fun rememberShare(): (String) -> Unit {
    val res = LocalResources.current
    val context = LocalContext.current
    return { text ->
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
        context.startActivity(android.content.Intent.createChooser(send, res.getString(R.string.share)))
    }
}

/** A page whose content is still on its way, or can't be had. There is always a way back. */
@Composable
fun PendingPage(failed: Boolean, onRetry: (() -> Unit)?) {
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        IconBtn(R.drawable.ic_arrow_back, stringResource(R.string.back), nav::back, Modifier.padding(Space.sm))
        if (failed) MessageState(stringResource(R.string.couldnt_load_this_page), stringResource(R.string.the_audio_source_didnt_answer_or_no), icon = R.drawable.ic_error, action = if (onRetry != null) stringResource(R.string.try_again) else null, onAction = onRetry ?: {}) else ListSkeleton()
    }
}
