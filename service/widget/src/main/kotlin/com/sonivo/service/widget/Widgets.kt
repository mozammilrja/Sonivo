package com.sonivo.service.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.color.ColorProvider
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sonivo.core.model.*
import com.sonivo.core.ui.Art
import com.sonivo.core.ui.R as Ui
import com.sonivo.core.ui.numbered
import com.sonivo.service.playback.NowPlaying
import com.sonivo.service.playback.PlaybackBridge
import com.sonivo.service.playback.PlaybackService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint { fun bridge(): PlaybackBridge; fun library(): LibraryRepository; fun catalog(): CatalogRepository; fun player(): PlayerController }

private fun entry(context: Context) = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
private fun fixed(c: Long) = ColorProvider(Color(c), Color(c))
private val White = fixed(0xFFF6EFF5)
private val Grey = fixed(0xFFBDB0C2)
private val Marigold = fixed(0xFFFFB52E)
private val TRACK = ActionParameters.Key<String>("track")
private val COMMAND = ActionParameters.Key<String>("command")

data class WidgetState(val now: NowPlaying?, val recent: List<HistoryItem>)

abstract class PlayerWidget(private val large: Boolean) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val e = entry(context)
        val recents = e.library().history(12)
        // After a reboot nothing plays yet; the widget then offers the last track.
        val state = combine(e.bridge().nowPlaying, recents) { now, h -> WidgetState(now ?: h.firstOrNull()?.let { NowPlaying(it.track, false, if (it.track.durationMs > 0) it.positionMs.toFloat() / it.track.durationMs else 0f) }, h.distinctBy { it.track.seriesId }.take(4)) }
        val first = state.first()
        provideContent { val s by state.collectAsState(first); Content(context, s) }
    }

    @Composable
    private fun Content(context: Context, s: WidgetState) {
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: Intent()
        val t = s.now?.track
        Column(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_background)).padding(12.dp).clickable(actionStartActivity(if (t != null) open.putExtra(PlaybackService.EXTRA_OPEN_PLAYER, true) else open)), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Cover(t?.artworkUrl, 56)
                Column(GlanceModifier.defaultWeight().padding(horizontal = 10.dp)) {
                    Text(if (s.now?.isPlaying == true) context.getString(Ui.string.now_playing) else "Sonivo", style = TextStyle(Marigold, 11.sp, FontWeight.Bold))
                    Text(t?.numbered() ?: context.getString(Ui.string.nothing_is_playing), style = TextStyle(White, 14.sp, FontWeight.Bold), maxLines = 1)
                    Text(t?.artistName ?: context.getString(Ui.string.explore_sonivo), style = TextStyle(Grey, 12.sp), maxLines = 1)
                }
                if (t != null) {
                    if (!large) Control(Ui.drawable.ic_skip_previous, context.getString(Ui.string.previous), "previous")
                    Box(GlanceModifier.size(48.dp).cornerRadius(24.dp).background(Marigold).clickable(actionRunCallback<ControlAction>(actionParametersOf(COMMAND to "toggle"))), Alignment.Center) {
                        Image(ImageProvider(if (s.now.isPlaying) Ui.drawable.ic_pause_fill else Ui.drawable.ic_play_arrow_fill), if (s.now.isPlaying) context.getString(Ui.string.pause) else context.getString(Ui.string.play), GlanceModifier.size(28.dp), colorFilter = ColorFilter.tint(fixed(0xFF20120A)))
                    }
                    if (!large) Control(Ui.drawable.ic_skip_next, context.getString(Ui.string.next), "next")
                }
            }
            if (large) {
                Spacer(GlanceModifier.height(10.dp))
                LinearProgressIndicator(s.now?.progress ?: 0f, GlanceModifier.fillMaxWidth().height(4.dp), color = Marigold, backgroundColor = fixed(0x33FFFFFF))
                Text(context.getString(Ui.string.recently_played), GlanceModifier.padding(top = 10.dp, bottom = 6.dp), TextStyle(Grey, 11.sp, FontWeight.Bold))
                if (s.recent.isEmpty()) Text(context.getString(Ui.string.what_you_play_shows_up_here), style = TextStyle(Grey, 12.sp))
                else Row(GlanceModifier.fillMaxWidth()) {
                    s.recent.forEach { h ->
                        Column(GlanceModifier.defaultWeight().clickable(actionRunCallback<ControlAction>(actionParametersOf(COMMAND to "play", TRACK to h.track.id))), horizontalAlignment = Alignment.CenterHorizontally) {
                            Cover(h.track.artworkUrl, 60)
                            Text(h.track.seriesTitle, GlanceModifier.padding(top = 4.dp, start = 2.dp, end = 2.dp), TextStyle(White, 11.sp), maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Control(icon: Int, label: String, command: String) = Box(GlanceModifier.size(44.dp).clickable(actionRunCallback<ControlAction>(actionParametersOf(COMMAND to command))), Alignment.Center) { Image(ImageProvider(icon), label, GlanceModifier.size(26.dp), colorFilter = ColorFilter.tint(White)) }

    @Composable
    private fun Cover(url: String?, size: Int) {
        val res = Art.res(url)
        val image = if (res != null) thumbnail(LocalContext.current, res) else null
        Image(if (image != null) ImageProvider(image) else ImageProvider(Ui.drawable.logo_wave), null, GlanceModifier.size(size.dp).cornerRadius(8.dp).background(fixed(0xFF2A2033)), ContentScale.Crop)
    }

    private companion object {
        val cache = ConcurrentHashMap<Int, Bitmap>()
        /** Widgets have a small memory budget for pictures, so the artwork is scaled down first. */
        fun thumbnail(context: Context, res: Int): Bitmap = cache.getOrPut(res) { BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inSampleSize = 4; inScaled = false }) }
    }
}

class CompactWidget : PlayerWidget(false)
class LargeWidget : PlayerWidget(true)
class CompactWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = CompactWidget() }
class LargeWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = LargeWidget() }

class ControlAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val e = entry(context)
        withContext(Dispatchers.Main) {
            when (parameters[COMMAND]) {
                "toggle" -> e.player().togglePlay()
                "next" -> e.player().next()
                "previous" -> e.player().previous()
                "play" -> e.catalog().track(parameters[TRACK] ?: return@withContext)?.let { t -> val l = e.catalog().tracks(t.seriesId).first().ifEmpty { listOf(t) }; e.player().play(l, l.indexOfFirst { it.id == t.id }.coerceAtLeast(0), t.seriesTitle) }
            }
        }
    }
}

/** Redraws placed widgets when the track or play state changes; progress alone only once in a while. */
@Singleton
class WidgetUpdater @Inject constructor(@param:ApplicationContext private val context: Context, private val bridge: PlaybackBridge) {
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) = scope.launch {
        bridge.nowPlaying.map { n -> Triple(n?.track?.id, n?.isPlaying, ((n?.progress ?: 0f) * 50).toInt()) }.distinctUntilChanged().drop(1).debounce(300).collect { runCatching { CompactWidget().updateAll(context); LargeWidget().updateAll(context) } }
    }
}
