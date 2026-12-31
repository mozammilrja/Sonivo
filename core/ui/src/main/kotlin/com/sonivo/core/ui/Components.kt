package com.sonivo.core.ui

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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sonivo.core.model.*

/** Sources often don't tell the number of tracks before the series is opened. */
fun AudioSeries.size() = if (trackCount > 0 && kind != SeriesKind.STATION) "$trackCount ${kind.itemNoun}" else null
fun AudioSeries.subtitle() = when (kind) {
    SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST -> listOfNotNull(artistName, size())
    SeriesKind.STATION -> listOf("Live", artistName)
    else -> listOfNotNull(kind.label, size() ?: artistName)
}.joinToString(" · ")
fun AudioTrack.subtitle() = when {
    kind == TrackKind.RADIO -> "Live · $artistName"
    publishedAt > 1 -> listOfNotNull(java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(publishedAt)), Durations.clock(durationMs).takeIf { durationMs > 0 }).joinToString(" · ")
    durationMs > 0 -> "$artistName · ${Durations.clock(durationMs)}"
    else -> artistName
}
fun AudioTrack.numbered() = if (kind == TrackKind.DISCOURSE && publishedAt == 0L) "%02d. %s".format(number, title) else title
/** For lists that mix series. */
fun AudioTrack.shortTitle() = if (kind == TrackKind.DISCOURSE && publishedAt == 0L) "$seriesTitle #%02d".format(number) else title
fun HistoryItem.left() = when {
    track.kind == TrackKind.RADIO -> "Live radio"
    completed -> "Completed"
    track.durationMs > 0 -> "${((track.durationMs - positionMs) / 60_000).coerceAtLeast(1)} min left"
    else -> track.artistName
}
fun toneOf(kind: TrackKind?, language: ContentLanguage?) = when {
    kind == TrackKind.MEDITATION || kind == TrackKind.RADIO -> Tone.LAKE; kind == TrackKind.MUSIC -> Tone.MUSIC; language == ContentLanguage.ENGLISH -> Tone.ENGLISH; else -> Tone.HINDI
}
fun AudioTrack.tone() = toneOf(kind, language)
fun AudioSeries.tone() = toneOf(when (kind) { SeriesKind.SERIES, SeriesKind.AUDIOBOOK, SeriesKind.PODCAST -> TrackKind.DISCOURSE; SeriesKind.STATION -> TrackKind.RADIO; SeriesKind.MEDITATION -> TrackKind.MEDITATION; else -> TrackKind.MUSIC }, language)

/** Compact borderless track row. [showArt] is off on series pages, where every row would repeat the cover. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: AudioTrack, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, showArt: Boolean = true, title: String = track.title,
    subtitle: String = track.subtitle(), downloaded: Boolean = false, artSize: Dp = 48.dp, leading: (@Composable () -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = { MoreButton(track) },
) {
    val c = Sonivo.colors
    val nav = LocalNavigator.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).combinedClickable(onLongClick = { nav.trackOptions(track) }, onLongClickLabel = "Track options", role = Role.Button, onClick = onClick)
            .padding(start = Space.md, end = Space.xs, top = Space.sm, bottom = Space.sm).alpha(if (track.available) 1f else .45f),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        leading?.invoke()
        if (showArt) Artwork(track.artworkUrl, Modifier.size(artSize))
        Column(Modifier.weight(1f)) {
            SText(title, style = Type.body, weight = FontWeight.Medium, color = if (active) c.primary else c.textPrimary, maxLines = 1)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (active) SIcon(R.drawable.ic_graphic_eq, "Playing now", size = 14.dp, tint = c.primary) else if (downloaded) SIcon(R.drawable.ic_arrow_circle_down, "Downloaded", size = 14.dp, tint = c.primary)
                SText(if (track.available) subtitle else "Unavailable in catalog", style = Type.label, color = c.textSecondary, maxLines = 1)
            }
        }
        if (track.available) trailing() else Box(Modifier.size(Space.touch), Alignment.Center) { SIcon(R.drawable.ic_do_not_disturb_on, "Unavailable", size = 20.dp) }
    }
}

@Composable
fun MoreButton(track: AudioTrack) { val nav = LocalNavigator.current; IconBtn(R.drawable.ic_more_vert, "Options for ${track.title}", { nav.trackOptions(track) }, size = 20.dp, tint = Sonivo.colors.textSecondary) }

@Composable
fun MediaCard(title: String, subtitle: String, artworkUrl: String?, onClick: () -> Unit, modifier: Modifier = Modifier.width(144.dp)) =
    Column(modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick)) {
        Artwork(artworkUrl, Modifier.fillMaxWidth().aspectRatio(1f))
        SText(title, Modifier.padding(top = Space.sm), Type.body, weight = FontWeight.Medium, maxLines = 1)
        SText(subtitle, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary, maxLines = 1)
    }

@Composable
fun QuickTile(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, artworkUrl: String? = null, @DrawableRes icon: Int? = null) {
    val c = Sonivo.colors
    Row(modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(4.dp)).background(if (c.isDark) c.elevated else c.surface).clickable(onClick = onClick).padding(end = Space.sm), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Box(Modifier.size(56.dp).background(c.selected), Alignment.Center) { SIcon(icon, null, tint = c.primary) } else Artwork(artworkUrl, Modifier.size(56.dp), RoundedCornerShape(0.dp))
        SText(title, Modifier.weight(1f).padding(start = Space.sm), Type.label, weight = FontWeight.SemiBold, maxLines = 2)
        if (active) SIcon(R.drawable.ic_graphic_eq, "Playing", size = 16.dp, tint = c.primary)
    }
}

private val categoryArt = mapOf(
    "hindi" to "ripple", "english" to "light_ray", "music" to "flute", "meditation" to "lake", "songs" to "forest", "keertans" to "silk",
    "buddha" to "lotus", "krishna" to "mountains", "kabir" to "leaf", "zen" to "zen_garden", "sufi" to "silk", "ashtavakra" to "ripple",
)

/** Without cleared pictures the tiles show a symbol. */
private val categoryIcon = mapOf("hindi" to R.drawable.ic_translate, "english" to R.drawable.ic_subtitles, "music" to R.drawable.ic_album, "meditation" to R.drawable.ic_bedtime, "radio" to R.drawable.ic_cast, "podcasts" to R.drawable.ic_headphones, "poetry" to R.drawable.ic_favorite, "history" to R.drawable.ic_history, "mystery" to R.drawable.ic_search)

@Composable
fun CategoryTile(category: AudioCategory, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.height(96.dp).clip(RoundedCornerShape(4.dp)).background(Color(category.colorArgb)).clickable(onClick = onClick).clipToBounds()) {
        val corner = Modifier.align(Alignment.CenterEnd).offset(x = 12.dp, y = 12.dp).rotate(25f).size(64.dp)
        val art = category.artworkUrl ?: categoryArt[category.id]?.let { "art:$it" }?.takeIf { Art.res(it) != null }
        if (art != null) Artwork(art, corner) else Box(corner.background(Color.Black.copy(alpha = .22f), RoundedCornerShape(4.dp)), Alignment.Center) { SIcon(categoryIcon[category.id] ?: R.drawable.ic_graphic_eq, null, size = 32.dp, tint = Color.White.copy(alpha = .85f)) }
        SText(category.title, Modifier.padding(Space.s12).fillMaxWidth(.62f), Type.titleMd, Color.White, FontWeight.Bold, maxLines = 3)
    }

/** Series, playlist or artist in a list with a 64 dp or 48 dp cover. */
@Composable
fun LibraryRow(
    title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier, artworkUrl: String? = null, round: Boolean = false, size: Dp = 64.dp, pinned: Boolean = false,
    cover: (@Composable () -> Unit)? = null, trailing: @Composable () -> Unit = {},
) = Row(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Space.md, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s12)) {
    if (cover != null) cover() else Artwork(artworkUrl, Modifier.size(size), if (round) CircleShape else RoundedCornerShape(4.dp))
    Column(Modifier.weight(1f)) {
        SText(title, style = if (size > 60.dp) Type.titleMd else Type.body, weight = FontWeight.Medium, maxLines = 1)
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (pinned) SIcon(R.drawable.ic_push_pin, "Pinned", size = 12.dp, tint = Sonivo.colors.primary)
            SText(subtitle, style = Type.label, color = Sonivo.colors.textSecondary, maxLines = 1)
        }
    }
    trailing()
}

@Composable
fun Chevron() = SIcon(R.drawable.ic_chevron_right, null, size = 20.dp, tint = Sonivo.colors.textSecondary)

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, color: Color = Sonivo.colors.primary, track: Color = Sonivo.colors.divider) =
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) { Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(color, CircleShape)) }

@Composable
fun MessageState(title: String, body: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, action: String? = null, style: PillStyle = PillStyle.PRIMARY, onAction: () -> Unit = {}) {
    val c = Sonivo.colors
    Column(modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = Space.lg), Arrangement.Center, Alignment.CenterHorizontally) {
        if (icon != null) Box(Modifier.padding(bottom = Space.lg).size(64.dp).background(c.elevated, CircleShape), Alignment.Center) { SIcon(icon, null, size = 32.dp, tint = c.textSecondary) }
        SText(title, Modifier.semantics { heading() }, Type.titleLg, align = TextAlign.Center)
        SText(body, Modifier.padding(top = Space.sm), Type.body, c.textSecondary, align = TextAlign.Center)
        if (action != null) Pill(action, onAction, Modifier.padding(top = Space.lg), style)
    }
}

@Composable
fun Notice(title: String, body: String, @DrawableRes icon: Int, modifier: Modifier = Modifier, accent: Boolean = false) {
    val c = Sonivo.colors
    Row(modifier.padding(horizontal = Space.md).fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(8.dp)).background(c.elevated)) {
        if (accent) Box(Modifier.width(4.dp).fillMaxHeight().background(c.textPrimary))
        SIcon(icon, null, Modifier.padding(Space.md), size = 22.dp, tint = c.textSecondary)
        Column(Modifier.weight(1f).padding(top = Space.md, bottom = Space.md, end = Space.md)) {
            SText(title, style = Type.body, weight = FontWeight.Bold)
            SText(body, Modifier.padding(top = 2.dp), Type.label, c.textSecondary)
        }
    }
}

@Composable
internal fun Bone(modifier: Modifier, radius: Dp = 4.dp) = Box(modifier.clip(RoundedCornerShape(radius)).background(Sonivo.colors.elevated))

@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val a by rememberInfiniteTransition(label = "loading").animateFloat(1f, .55f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "loading")
    Column(modifier.fillMaxWidth().clipToBounds().alpha(a).padding(horizontal = Space.md).semantics { }, Arrangement.spacedBy(Space.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { repeat(3) { Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) { repeat(2) { Bone(Modifier.weight(1f).height(56.dp)) } } } }
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                Bone(Modifier.size(160.dp, 24.dp))
                Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), Arrangement.spacedBy(Space.s12)) { repeat(3) { Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { Bone(Modifier.size(144.dp)); Bone(Modifier.size(112.dp, 16.dp)); Bone(Modifier.size(80.dp, 12.dp)) } } }
            }
        }
    }
}

@Composable
fun ListSkeleton(rows: Int = 6) = Column { repeat(rows) { Row(Modifier.padding(horizontal = Space.md, vertical = Space.sm), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) { Bone(Modifier.size(48.dp)); Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Bone(Modifier.size(180.dp, 14.dp)); Bone(Modifier.size(110.dp, 12.dp)) } } } }

/** Version-safe text sharing. */
@Composable
fun rememberShare(): (String) -> Unit {
    val context = LocalContext.current
    return { text ->
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
        context.startActivity(android.content.Intent.createChooser(send, "Share"))
    }
}

/** A page whose content is still on its way, or can't be had. There is always a way back. */
@Composable
fun PendingPage(failed: Boolean, onRetry: (() -> Unit)?) {
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        IconBtn(R.drawable.ic_arrow_back, "Back", nav::back, Modifier.padding(Space.sm))
        if (failed) MessageState("Couldn't load this page", "The audio source didn't answer, or no longer offers this title.", icon = R.drawable.ic_error, action = if (onRetry != null) "Try Again" else null, onAction = onRetry ?: {}) else ListSkeleton()
    }
}
