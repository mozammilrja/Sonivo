package com.sonivo.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sonivo.core.model.*
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import com.sonivo.data.download.AudioSource
import com.sonivo.service.playback.AudioEffects
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repo: SettingsRepository, private val catalog: CatalogRepository, private val downloads: DownloadRepository, private val audio: AudioSource) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())
    val downloaded = downloads.downloads().map { l -> l.sumOf { it.bytesDone } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val cache = MutableStateFlow(0L)
    val free = MutableStateFlow(0L)
    val sync = catalog.sync
    val provider = catalog.provider
    init { measure() }
    private fun measure() { viewModelScope.launch { cache.value = audio.cacheBytes(); free.value = downloads.freeBytes() } }
    fun update(f: (UserSettings) -> UserSettings) { viewModelScope.launch { repo.update(f) } }
    fun clearCache() { viewModelScope.launch { audio.clearCache(); measure() } }
    fun removeDownloads() { viewModelScope.launch { downloads.removeAll(); measure() } }
    fun refresh() { viewModelScope.launch { catalog.refresh() } }
}

@Composable
private fun Page(title: String, trailing: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar(title, LocalNavigator.current::back, trailing = trailing)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.md).padding(bottom = Space.xl), content = content)
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) = SText(text, modifier.semantics { heading() }, Type.titleMd, weight = FontWeight.Bold)

@Composable
private fun LinkRow(title: String, subtitle: String? = null, icon: Int = R.drawable.ic_chevron_right, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { SText(title, weight = FontWeight.Medium); if (subtitle != null) SText(subtitle, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary) }
    SIcon(icon, null, size = 20.dp, tint = Sonivo.colors.textSecondary)
}

@Composable
private fun Toggle(title: String, subtitle: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, enabled, Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = Space.md)) { SText(title, weight = FontWeight.Medium); SText(subtitle, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary) }
    SSwitch(on, null)
}

@Composable
fun SettingsScreen(showDeveloper: Boolean, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val bytes by vm.downloaded.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val languages = listOfNotNull("English".takeIf { s.showEnglish }, "Hindi".takeIf { s.showHindi }).joinToString(" & ")
    Page("Settings") {
        Row(Modifier.padding(vertical = Space.s12), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
            Logo(56.dp)
            Column { SText("Sonivo", style = Type.titleLg); SText("Sound Without Limits · " + when { sync.running -> "Syncing…"; s.lastSyncAt > 0 -> "Catalog synced"; !vm.provider.connected -> "No audio source"; else -> "Not synced yet" }, style = Type.label, color = Sonivo.colors.textSecondary) }
        }
        LinkRow("Appearance & Language", "${when (s.theme) { ThemeMode.DARK -> "Dark theme"; ThemeMode.LIGHT -> "Light theme"; ThemeMode.SYSTEM -> "System theme" }} · $languages") { nav.go(Route.Appearance) }
        LinkRow("Playback", "Crossfade, gapless, discourse speed") { nav.go(Route.PlaybackSettings) }
        LinkRow("Equalizer", if (!AudioEffects.equalizerSupported) "Not supported by this device" else if (s.eqEnabled) "${s.eqPreset.label} preset" else "Off") { nav.go(Route.Equalizer) }
        LinkRow("Storage & Catalog Sync", "${Sizes.format(bytes)} downloaded") { nav.go(Route.Storage) }
        LinkRow("About & Attribution", if (vm.provider.connected) "${vm.provider.name} & app info" else "App info") { nav.go(Route.About) }
        if (showDeveloper) LinkRow("Developer tools", "Debug builds only", R.drawable.ic_bug_report) { nav.go(Route.Developer) }
    }
}

@Composable
fun AppearanceScreen(vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = Sonivo.colors
    Page("Appearance & Language") {
        Heading("Theme", Modifier.padding(vertical = Space.sm))
        listOf(Triple(ThemeMode.DARK, "Dark (Default)", "Charcoal surfaces with dynamic artwork gradients"), Triple(ThemeMode.LIGHT, "Light", "High-contrast daylight theme"), Triple(ThemeMode.SYSTEM, "Follow system", "Match Android system appearance")).forEach { (mode, title, sub) ->
            val on = s.theme == mode
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(on, role = Role.RadioButton) { vm.update { it.copy(theme = mode) } }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { SText(title, weight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) c.primary else c.textPrimary); SText(sub, style = Type.label, color = c.textSecondary) }
                if (on) SIcon(R.drawable.ic_check, null, size = 20.dp, tint = c.primary)
            }
        }
        Heading("Catalog languages", Modifier.padding(top = Space.lg, bottom = Space.sm))
        // At least one language stays on, otherwise the catalog would look empty.
        Toggle("Hindi (हिन्दी)", "Show Hindi discourse series & Devanagari titles", s.showHindi, s.showEnglish) { on -> vm.update { it.copy(showHindi = on) } }
        Toggle("English", "Show English discourse series & talks", s.showEnglish, s.showHindi) { on -> vm.update { it.copy(showEnglish = on) } }
    }
}

@Composable
fun PlaybackSettingsScreen(onSpeed: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = Sonivo.colors
    var fade by remember(s.crossfadeSec) { mutableFloatStateOf(s.crossfadeSec.toFloat()) }
    Page("Playback") {
        Row(Modifier.padding(top = Space.sm)) { SText("Crossfade (Music)", Modifier.weight(1f), weight = FontWeight.Medium); SText(if (fade < .5f) "Off" else "${fade.roundToInt()}s", style = Type.label, color = c.primary) }
        SText("Music tracks overlap while one fades into the next", style = Type.label, color = c.textSecondary)
        SlimSlider(fade / 12f, "Crossfade seconds", "${fade.roundToInt()} seconds", { fade = it * 12 }) { v -> vm.update { it.copy(crossfadeSec = (v * 12).roundToInt()) } }
        Row(Modifier.padding(bottom = Space.md)) { SText("Off", Modifier.weight(1f), Type.label, c.textSecondary); SText("12s", style = Type.label, color = c.textSecondary) }
        LinkRow("Discourse speed", PlaybackRules.speedLabel(s.discourseSpeed), onClick = onSpeed)
        Toggle("Gapless playback", "Seamless transition between discourse parts", s.gapless) { on -> vm.update { it.copy(gapless = on) } }
        Toggle("Autoplay next episode", "Continue with the next discourse in series", s.autoplayNext) { on -> vm.update { it.copy(autoplayNext = on) } }
        Toggle("Skip silence", "Trim long pauses in discourses", s.skipSilence) { on -> vm.update { it.copy(skipSilence = on) } }
        Toggle("Normalize volume", if (AudioEffects.levellingSupported) "Keep consistent volume across archive recordings" else "Not supported by this device", s.normalizeVolume && AudioEffects.levellingSupported, AudioEffects.levellingSupported) { on -> vm.update { it.copy(normalizeVolume = on) } }
    }
}

@Composable
private fun SlimSlider(value: Float, label: String, state: String, onChange: (Float) -> Unit, onDone: (Float) -> Unit) {
    val c = Sonivo.colors
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = label; stateDescription = state; progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, 11); setProgress { done(it.coerceIn(0f, 1f)); true } }
            .pointerInput(Unit) { detectTapGestures { val v = (it.x / size.width).coerceIn(0f, 1f); change(v); done(v) } }
            .pointerInput(Unit) { var v = 0f; detectHorizontalDragGestures(onDragEnd = { done(v) }) { e, _ -> e.consume(); v = (e.position.x / size.width).coerceIn(0f, 1f); change(v) } },
        Alignment.CenterStart,
    ) {
        ProgressLine(value, height = 6.dp)
        Box(Modifier.offset(x = (maxWidth - 16.dp) * value).size(16.dp).background(c.textPrimary, CircleShape))
    }
}

@Composable
fun EqualizerScreen(vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = Sonivo.colors
    if (!AudioEffects.equalizerSupported) { Page("Equalizer") { SText("This device doesn't offer an equalizer to apps, so there is nothing to adjust here.", Modifier.padding(top = Space.md), color = c.textSecondary) }; return }
    Page("Equalizer", { SSwitch(s.eqEnabled, { on -> vm.update { it.copy(eqEnabled = on) } }, label = "Equalizer") }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Space.sm)) {
            EqPreset.entries.filter { it != EqPreset.CUSTOM || s.eqPreset == EqPreset.CUSTOM }.forEach { p -> Chip(p.label, s.eqPreset == p, { if (p != EqPreset.CUSTOM) vm.update { it.copy(eqPreset = p, eqBands = p.gains, eqEnabled = true) } }) }
        }
        Row(Modifier.padding(top = Space.md).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.surface).padding(horizontal = Space.s12, vertical = Space.lg), Arrangement.SpaceBetween) {
            listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz").forEachIndexed { i, label ->
                Band(label, s.eqBands[i], s.eqEnabled) { v -> vm.update { it.copy(eqPreset = EqPreset.CUSTOM, eqEnabled = true, eqBands = it.eqBands.toMutableList().apply { set(i, v) }) } }
            }
        }
        SText("Uses your device's own equalizer. Some Bluetooth devices and phones apply their own sound processing on top or don't support it.", Modifier.padding(top = Space.md), Type.label, c.textSecondary)
    }
}

@Composable
private fun Band(label: String, value: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    val c = Sonivo.colors
    var drag by remember { mutableStateOf<Float?>(null) }
    val v = drag ?: value
    val change by rememberUpdatedState(onChange)
    val db = ((v - .5f) * 20).roundToInt()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        BoxWithConstraints(
            Modifier.width(Space.touch).height(176.dp).semantics {
                contentDescription = label; stateDescription = "$db decibels"; progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f)
                setProgress { change(it.coerceIn(0f, 1f)); true }
            }.pointerInput(Unit) { detectTapGestures { change((1 - it.y / size.height).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) { detectVerticalDragGestures({ drag = (1 - it.y / size.height).coerceIn(0f, 1f) }, { drag?.let { change(it) }; drag = null }, { drag = null }) { e, _ -> e.consume(); drag = (1 - e.position.y / size.height).coerceIn(0f, 1f) } },
            Alignment.BottomCenter,
        ) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(c.divider, CircleShape))
            Box(Modifier.width(6.dp).fillMaxHeight(v).background(if (enabled) c.primary else c.textMuted, CircleShape))
            Box(Modifier.offset(y = -(maxHeight - 16.dp) * v).size(16.dp).background(c.textPrimary, CircleShape))
        }
        SText(label, style = Type.label, color = c.textSecondary)
    }
}

@Composable
fun StorageScreen(vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val downloads by vm.downloaded.collectAsStateWithLifecycle()
    val cache by vm.cache.collectAsStateWithLifecycle()
    val free by vm.free.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var confirm by remember { mutableStateOf(false) }
    Page("Storage & Catalog") {
        Row(Modifier.padding(vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) { Heading("Storage used", Modifier.weight(1f)); SText(Sizes.format(downloads + cache), style = Type.label, color = c.textSecondary) }
        val total = (downloads + cache + free).coerceAtLeast(1).toFloat()
        Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.divider)) {
            // A used share stays visible even when it is tiny next to the free space.
            fun share(b: Long) = if (b > 0) (b / total).coerceAtLeast(.01f) else 0f
            Box(Modifier.fillMaxHeight().fillMaxWidth(share(downloads)).background(c.primary)); Box(Modifier.fillMaxHeight().fillMaxWidth(share(cache)).background(c.textSecondary))
        }
        Row(Modifier.padding(vertical = Space.s12), Arrangement.spacedBy(Space.md)) {
            listOf(c.primary to "Downloads (${Sizes.format(downloads)})", c.textSecondary to "Cache (${Sizes.format(cache)})").forEach { (color, label) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.size(10.dp).background(color, CircleShape)); SText(label, style = Type.label, color = c.textSecondary) } }
        }
        Pill("Clear cache (${Sizes.format(cache)})", { vm.clearCache(); nav.message("Cache cleared") }, Modifier.fillMaxWidth(), PillStyle.OUTLINE, enabled = cache > 0)
        if (downloads > 0) Pill("Remove all downloads", { confirm = true }, Modifier.padding(top = Space.sm).fillMaxWidth(), PillStyle.OUTLINE)
        Box(Modifier.padding(vertical = Space.lg).fillMaxWidth().height(1.dp).background(c.divider))
        if (sync.running) SyncCard(sync, vm.provider.name) else {
            Heading("Audio catalog sync")
            if (!vm.provider.connected) { SText("No audio source is connected.", Modifier.padding(top = Space.xs), color = c.textSecondary); return@Page }
            SText("Receives series, albums and permitted streaming URLs from ${vm.provider.name}.", Modifier.padding(top = Space.xs), color = c.textSecondary)
            Row(Modifier.padding(vertical = Space.s12)) { SText("Last synced", Modifier.weight(1f), Type.label, c.textSecondary); SText(if (s.lastSyncAt == 0L) "Never" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.lastSyncAt)), style = Type.label, color = c.primary) }
            sync.error?.let { SText(it, Modifier.padding(bottom = Space.sm), Type.label, c.error) }
            Pill("Refresh catalog now", vm::refresh, Modifier.fillMaxWidth())
        }
    }
    if (confirm) androidx.compose.material3.AlertDialog({ confirm = false }, containerColor = c.elevated, title = { SText("Remove all downloads?", style = Type.titleLg) }, text = { SText("This frees ${Sizes.format(downloads)}. You can download the tracks again.", color = c.textSecondary) },
        confirmButton = { TextAction("Remove", { confirm = false; vm.removeDownloads() }, color = c.primary) }, dismissButton = { TextAction("Cancel", { confirm = false }) })
}

@Composable
fun SyncCard(sync: SyncState, provider: String) {
    val c = Sonivo.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.elevated).padding(Space.md), Arrangement.spacedBy(Space.s12)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s12), verticalAlignment = Alignment.CenterVertically) { SIcon(R.drawable.ic_sync, null, tint = c.primary); Column { SText("Syncing $provider…", weight = FontWeight.Bold); SText("Fetching series & permitted streaming URLs", style = Type.label, color = c.textSecondary) } }
        ProgressLine(if (sync.total > 0) sync.done.toFloat() / sync.total else 0f, height = 6.dp)
        SText("${sync.done} of ${sync.total} series indexed", style = Type.label, color = c.textSecondary)
    }
}

@Composable
fun AboutScreen(version: String, vm: SettingsViewModel = hiltViewModel()) {
    val c = Sonivo.colors
    val nav = LocalNavigator.current
    val context = LocalContext.current
    Page("About Sonivo") {
        Column(Modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalAlignment = Alignment.CenterHorizontally) { Logo(80.dp); SText("sonivo", Modifier.padding(top = Space.sm), Type.headlineLg); SText("Sound Without Limits · Version $version", Modifier.padding(top = Space.sm), color = c.textSecondary) }
        Heading("Content attribution")
        SText(vm.provider.attribution + " Sonivo is an independent multi-source audio platform (com.sonivo.audio).", Modifier.padding(top = Space.sm, bottom = Space.md), color = c.textSecondary)
        vm.provider.website?.let { site -> LinkRow("Content source (${Uri.parse(site).host})", icon = R.drawable.ic_open_in_new) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(site))) } } }
        LinkRow("Open-source licenses") { nav.go(Route.Licenses) }
        LinkRow("Privacy & streaming terms") { nav.go(Route.Terms) }
    }
}

@Composable
fun LicensesScreen() = Page("Open-source licenses") {
    listOf(
        "AndroidX, Jetpack Compose, Media3, Room, Glance" to "Copyright The Android Open Source Project. Apache License 2.0.", "Kotlin, Coroutines, Serialization" to "Copyright JetBrains s.r.o. and contributors. Apache License 2.0.",
        "Dagger & Hilt, Guava" to "Copyright Google LLC. Apache License 2.0.", "OkHttp" to "Copyright Square, Inc. Apache License 2.0.", "Coil" to "Copyright Coil Contributors. Apache License 2.0.",
        "Material Symbols" to "Copyright Google LLC. Apache License 2.0.", "Inter" to "Copyright The Inter Project Authors. SIL Open Font License 1.1.", "Noto Sans Devanagari" to "Copyright The Noto Project Authors. SIL Open Font License 1.1.",
    ).forEach { (name, text) -> SText(name, Modifier.padding(top = Space.md), weight = FontWeight.SemiBold); SText(text, Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary) }
    SText("Full texts: apache.org/licenses/LICENSE-2.0 and openfontlicense.org", Modifier.padding(top = Space.lg), Type.label, Sonivo.colors.textSecondary)
}

@Composable
fun TermsScreen(vm: SettingsViewModel = hiltViewModel()) = Page("Privacy & streaming terms") {
    @Composable fun part(title: String, body: String) { Heading(title, Modifier.padding(top = Space.md)); SText(body, Modifier.padding(top = Space.xs), color = Sonivo.colors.textSecondary) }
    part("What stays on your device", "Liked audio, playlists, history, searches, downloads and settings are stored on this device. If Android's backup is switched on, your library and settings (not the audio) are included in your encrypted device backup. Sonivo has no account, no analytics and no advertising.")
    part("What is sent", "To show the catalog and play audio, the app contacts the connected audio source, which sees your IP address and the requested item like any website does.")
    part("Audio rights", "Recordings belong to their rights holders. Sonivo only plays what the connected source makes available, and only offers downloads where the source permits offline use.")
}
