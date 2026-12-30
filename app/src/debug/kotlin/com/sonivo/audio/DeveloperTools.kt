package com.sonivo.audio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.data.db.SonivoDatabase
import com.sonivo.data.download.AudioSource
import com.sonivo.service.playback.PlaybackBridge
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class DeveloperViewModel @Inject constructor(val provider: SwitchableProvider, private val catalog: CatalogRepository, private val db: SonivoDatabase, private val audio: AudioSource, val bridge: PlaybackBridge, val connectivity: Connectivity) : ViewModel() {
    val live = MutableStateFlow(provider.useLive)
    val fail = MutableStateFlow(false)
    val log = MutableStateFlow(emptyList<String>())
    private fun say(s: String) { log.value = (listOf(s) + log.value).take(40) }
    private fun step(name: String, block: suspend () -> String) { viewModelScope.launch { val t = System.nanoTime(); val r = runCatching { block() }.getOrElse { "FAILED: ${it.message}" }; say("$name (${(System.nanoTime() - t) / 1_000_000} ms): $r") } }
    fun select(on: Boolean) { provider.useLive = on; live.value = on; refresh() }
    fun failStreams(on: Boolean) { provider.failStreams = on; fail.value = on; step("Cache") { audio.clearCache(); "cleared so streams are opened again" } }
    fun refresh() = step("Catalog refresh") { catalog.refresh().getOrThrow(); "${catalog.series().first().size} series" }
    fun checkCatalog() = step("Catalog connectivity") { val p = provider.getSeriesPage(0); "${p.items.size} of ${p.total} series on page 1" }
    fun database() = step("Database") { "${db.catalog().seriesCount()} series, ${db.catalog().allTrackCount()} tracks, ${db.library().liked().first().size} liked, ${db.playlists().playlists().first().size} playlists, ${db.downloads().snapshot().size} downloads, schema ${db.openHelper.readableDatabase.version}" }
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun stream() = step("Stream test") {
        val s = catalog.series().first().first(); catalog.ensureTracks(s.id).getOrThrow()
        val t = catalog.tracks(s.id).first().first { it.available }
        when (val r = catalog.stream(t.id)) {
            is StreamResult.Unavailable -> "${t.id}: ${r.reason}"
            is StreamResult.Available -> withContext(Dispatchers.IO) { val d = audio.direct.createDataSource(); try { val n = d.open(DataSpec(android.net.Uri.parse(r.url))); val b = ByteArray(4096); "${t.id}: ${if (n == C.LENGTH_UNSET.toLong()) "unknown length" else Sizes.format(n)}, read ${d.read(b, 0, b.size)} bytes" } finally { d.close() } }
        }
    }
}

object DeveloperTools {
    const val available = true
    fun install() { Art.bundled = com.sonivo.provider.mock.SampleArt }

    @Composable
    fun Screen(vm: DeveloperViewModel = hiltViewModel()) {
        val c = Sonivo.colors
        val live by vm.live.collectAsStateWithLifecycle()
        val fail by vm.fail.collectAsStateWithLifecycle()
        val log by vm.log.collectAsStateWithLifecycle()
        val running by vm.bridge.serviceRunning.collectAsStateWithLifecycle()
        val now by vm.bridge.nowPlaying.collectAsStateWithLifecycle()
        val online by vm.connectivity.online.collectAsStateWithLifecycle()
        Column(Modifier.fillMaxSize()) {
            TopBar("Developer tools", LocalNavigator.current::back)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.md)) {
                SText("Playback service: ${if (running) "running" else "stopped"} · ${now?.let { it.track.id + if (it.isPlaying) " playing" else " paused" } ?: "nothing loaded"}", style = Type.label, color = c.textSecondary)
                SText("Network: ${if (online) "online" else "offline"} · Provider: ${vm.provider.info.name} · Version ${BuildConfig.VERSION_NAME}", style = Type.label, color = c.textSecondary)
                Row(verticalAlignment = Alignment.CenterVertically) { SText(if (vm.provider.liveConfigured) "Use the Osho World feed" else "Use the Osho World feed (no feed URL in this build)", Modifier.weight(1f)); SSwitch(live, vm::select, label = "Live provider") }
                Row(verticalAlignment = Alignment.CenterVertically) { SText("Break all streams", Modifier.weight(1f)); SSwitch(fail, vm::failStreams, label = "Break all streams") }
                listOf("Check catalog connectivity" to vm::checkCatalog, "Test a stream" to vm::stream, "Inspect database" to vm::database, "Refresh catalog" to vm::refresh).forEach { (label, act) -> Pill(label, { act() }, Modifier.fillMaxWidth().padding(vertical = Space.xs), PillStyle.ELEVATED) }
                log.forEach { SText(it, Modifier.padding(top = Space.sm), Type.label, if ("FAILED" in it) c.error else c.textPrimary, FontWeight.Normal) }
            }
        }
    }
}
