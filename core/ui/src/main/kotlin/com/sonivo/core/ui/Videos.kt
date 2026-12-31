package com.sonivo.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sonivo.core.model.*
import java.text.DateFormat
import java.util.Date

object YouTubeLinks {
    const val TERMS = "https://www.youtube.com/t/terms"
    const val GOOGLE_PRIVACY = "https://policies.google.com/privacy"
    const val HOME = "https://www.youtube.com"
    fun watch(id: String) = "https://www.youtube.com/watch?v=$id"
    fun channel(id: String) = "https://www.youtube.com/channel/$id"
    fun playlist(id: String) = "https://www.youtube.com/playlist?list=$id"
}

fun Video.length() = if (live) "Live" else if (durationMs > 0) Durations.clock(durationMs) else ""
fun Video.date(): String = if (publishedAt > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(publishedAt)) else ""

/** Wide picture with the length in its corner. YouTube asks for at least 120 x 70 dp when a tap starts playback. */
@Composable
fun VideoPicture(video: Video, modifier: Modifier = Modifier) = Box(modifier.aspectRatio(16 / 9f)) {
    Artwork(video.thumbnailUrl, Modifier.matchParentSize(), VideoShape)
    video.length().takeIf { it.isNotEmpty() }?.let { SText(it, Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color.Black.copy(alpha = .8f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp), Type.small, Color.White) }
}

@Composable
fun VideoCard(video: Video, onClick: () -> Unit, modifier: Modifier = Modifier.width(224.dp)) = Column(modifier.clip(VideoShape).clickable(onClickLabel = "Open video", role = Role.Button, onClick = onClick)) {
    VideoPicture(video, Modifier.fillMaxWidth())
    SText(video.title, Modifier.padding(top = Space.sm), Type.body, weight = FontWeight.Medium, maxLines = 2)
    SText(video.channelTitle, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary, maxLines = 1)
}

@Composable
fun VideoRow(video: Video, onClick: () -> Unit, region: String = "", trailing: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open video", role = Role.Button, onClick = onClick).padding(horizontal = Space.page, vertical = Space.sm), Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
    VideoPicture(video, Modifier.width(136.dp))
    Column(Modifier.weight(1f)) {
        SText(video.title, style = Type.body, weight = FontWeight.Medium, maxLines = 2)
        SText(listOfNotNull(video.obstacle(region)?.title, video.channelTitle, video.date().ifEmpty { null }).joinToString(" · "), Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary, maxLines = 2)
    }
    trailing()
}

@Composable
fun ChannelCard(channel: VideoChannel, onClick: () -> Unit, modifier: Modifier = Modifier.width(104.dp)) = Column(modifier.clip(VideoShape).clickable(role = Role.Button, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
    Artwork(channel.thumbnailUrl, Modifier.fillMaxWidth().aspectRatio(1f), CircleShape, name = channel.title)
    SText(channel.title, Modifier.padding(top = Space.sm), Type.body, weight = FontWeight.Medium, maxLines = 2, align = TextAlign.Center)
}

/** One place in a chart. Only for lists that are ranked by their source. */
@Composable
fun ChartRow(place: Int, video: Video, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open video", role = Role.Button, onClick = onClick).padding(horizontal = Space.page, vertical = Space.sm), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
    SText("$place", Modifier.width(40.dp), Type.numeral, maxLines = 1)
    VideoPicture(video, Modifier.width(120.dp))
    Column(Modifier.weight(1f)) { SText(video.title, style = Type.body, weight = FontWeight.Medium, maxLines = 2); SText(video.channelTitle, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary, maxLines = 1) }
}

/** The first place, large; its number stands in the same column as those below. */
@Composable
fun ChartLead(video: Video, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open video", role = Role.Button, onClick = onClick).padding(horizontal = Space.page).padding(bottom = Space.s12)) {
    VideoPicture(video, Modifier.fillMaxWidth())
    Row(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.sm)) {
        SText("1", Modifier.width(40.dp), Type.numeral, maxLines = 1)
        Column(Modifier.weight(1f).padding(top = Space.xs)) { SText(video.title, style = Type.section, maxLines = 2); SText(video.channelTitle, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary, maxLines = 1) }
    }
}

@Composable
fun VideoListCard(list: VideoPlaylist, onClick: () -> Unit, modifier: Modifier = Modifier.width(200.dp)) = Column(modifier.clickable(role = Role.Button, onClick = onClick)) {
    Stack(Modifier.fillMaxWidth().aspectRatio(16 / 9.6f)) { Artwork(list.thumbnailUrl, Modifier.matchParentSize(), VideoShape, name = list.title) }
    SText(list.title, Modifier.padding(top = Space.sm), weight = FontWeight.Medium, maxLines = 2)
    SText(listOf(list.channelTitle, count(list.size, "video")).filter { it.isNotBlank() }.joinToString(" · "), Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary, maxLines = 1)
}

/** Heading of everything that comes from YouTube, so it is never mistaken for another source. */
@Composable
fun YouTubeTitle(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) = Row(modifier.fillMaxWidth().padding(horizontal = Space.page), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        SText(title, Modifier.semantics { heading() }, Type.section, maxLines = 2)
        SText("Videos from YouTube", Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textMuted)
    }
    if (action != null) TextAction(action, onAction, Modifier.semantics { contentDescription = "$action: $title" })
}

/** A shelf that couldn't be loaded. The rest of the page isn't affected. */
@Composable
fun ShelfProblem(problem: VideoProblem, onRetry: () -> Unit) = Row(Modifier.padding(horizontal = Space.page).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Sonivo.colors.surface).padding(start = Space.page, end = Space.sm, top = Space.sm, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
    SText(problem.message, Modifier.weight(1f), Type.label, Sonivo.colors.textSecondary)
    if (problem != VideoProblem.QUOTA && problem != VideoProblem.KEY_REJECTED && problem != VideoProblem.NOT_CONFIGURED) TextAction("Try again", onRetry, color = Sonivo.colors.primary)
}

@Composable
fun VideoShelfSkeleton() = Row(Modifier.padding(start = Space.page).wrapContentWidth(Alignment.Start, unbounded = true).semantics { contentDescription = "Loading" }, Arrangement.spacedBy(Space.s12)) {
    repeat(3) { Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { Bone(Modifier.width(224.dp).aspectRatio(16 / 9f), 6.dp); Bone(Modifier.size(190.dp, 14.dp)); Bone(Modifier.size(110.dp, 12.dp)) } }
}

/** What YouTube's rules want the listener to accept before anything is requested. */
@Composable
fun YouTubeTerms(modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val open = rememberOpenWeb()
    val c = Sonivo.colors
    Column(modifier) {
        SText("Music videos come from YouTube and play in YouTube's own player, with its advertising. YouTube then receives your IP address, what you search for and what you watch, and may store cookies in this app.", style = Type.body, color = c.textSecondary)
        SText("By continuing you agree to the YouTube Terms of Service and to Sonivo's privacy policy. Google's privacy policy applies to YouTube.", Modifier.padding(top = Space.sm), Type.body, c.textSecondary)
        FlowRow(Modifier.offset(x = -Space.sm)) {
            TextAction("YouTube Terms", { open(YouTubeLinks.TERMS) }, color = c.primary)
            TextAction("Sonivo privacy", { nav.go(Route.Terms) }, color = c.primary)
            TextAction("Google privacy", { open(YouTubeLinks.GOOGLE_PRIVACY) }, color = c.primary)
        }
    }
}

@Composable
fun YouTubeConsent(onAgree: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) = Column(modifier.padding(horizontal = Space.page).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Sonivo.colors.elevated).padding(Space.page)) {
    SText("Add music videos from YouTube?", Modifier.semantics { heading() }, Type.titleLg)
    YouTubeTerms(Modifier.padding(top = Space.sm))
    FlowRow(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.sm), Arrangement.spacedBy(Space.sm)) { Pill("Agree and continue", onAgree, padding = Space.lg); Pill("No thanks", onDecline, style = PillStyle.OUTLINE, padding = Space.lg) }
}
