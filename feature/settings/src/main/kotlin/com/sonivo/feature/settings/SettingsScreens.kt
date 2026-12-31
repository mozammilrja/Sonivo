package com.sonivo.feature.settings

import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import com.sonivo.service.playback.AudioEffects
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repo: SettingsRepository, private val catalog: CatalogRepository, private val downloads: DownloadRepository, private val feedStore: FeedStore, private val podcasts: PodcastSubscriptions, private val videos: VideoRepository, @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())
    val downloaded = downloads.downloads().map { l -> l.sumOf { it.bytesDone } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val cache = MutableStateFlow(0L)
    val free = MutableStateFlow(0L)
    val sync = catalog.sync
    val sources = catalog.sources.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val feeds = feedStore.feeds().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val adding = MutableStateFlow(false)
    val addError = MutableStateFlow<String?>(null)
    fun enable(id: String, on: Boolean) { viewModelScope.launch { repo.update { it.copy(providerChoices = it.providerChoices + (id to on)) }; catalog.refresh() } }
    val youTube = videos.access.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VideoAccess.MISSING)
    fun setYouTube(on: Boolean, cleared: () -> Unit = {}) { viewModelScope.launch { if (on) videos.agree() else { videos.switchOff(); ImageCache.forgetShown(context); cleared() } } }
    fun addFeed(address: String, done: (String) -> Unit) { viewModelScope.launch {
        adding.value = true; addError.value = null
        try { val id = podcasts.add(address); repo.update { it.copy(providerChoices = it.providerChoices + ("podcast" to true)) }; catalog.refresh(); done(id) }
        catch (e: java.io.IOException) { addError.value = ProviderManager.describe(e) } catch (e: CatalogException) { addError.value = e.message } finally { adding.value = false }
    } }
    fun removeFeed(url: String) { viewModelScope.launch { podcasts.remove(url); catalog.refresh() } }
    fun clearCatalog() { viewModelScope.launch { catalog.clearMetadata(); catalog.refresh() } }
    init { measure() }
    private fun measure() { viewModelScope.launch { cache.value = ImageCache.bytes(context); free.value = downloads.freeBytes() } }
    fun update(f: (UserSettings) -> UserSettings) { viewModelScope.launch { repo.update(f) } }
    fun clearCache() { viewModelScope.launch { ImageCache.clear(context); measure() } }
    fun removeDownloads() { viewModelScope.launch { downloads.removeAll(); measure() } }
    fun refresh() { viewModelScope.launch { catalog.refresh() } }
}

@Composable
private fun Page(title: String, trailing: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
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
    val sources by vm.sources.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val languages = listOfNotNull("English".takeIf { s.showEnglish }, "Hindi".takeIf { s.showHindi }).joinToString(" & ")
    Page("Settings") {
        Row(Modifier.padding(vertical = Space.s12), Arrangement.spacedBy(Space.md), Alignment.CenterVertically) {
            Logo(56.dp)
            Column { SText("Sonivo", style = Type.titleLg); SText("Sound Without Limits · " + when { sync.running -> "Syncing…"; s.lastSyncAt > 0 -> "Catalog synced"; sources.none { it.enabled } -> "No audio source"; else -> "Not synced yet" }, style = Type.label, color = Sonivo.colors.textSecondary) }
        }
        LinkRow("Audio Sources", sources.filter { it.enabled }.joinToString { it.info.name }.ifEmpty { "None switched on" }) { nav.go(Route.Sources) }
        LinkRow("Appearance & Language", "${when (s.theme) { ThemeMode.DARK -> "Dark theme"; ThemeMode.LIGHT -> "Light theme"; ThemeMode.SYSTEM -> "System theme" }} · $languages") { nav.go(Route.Appearance) }
        LinkRow("Playback", "Crossfade, gapless, speed") { nav.go(Route.PlaybackSettings) }
        LinkRow("Equalizer", if (!AudioEffects.equalizerSupported) "Not supported by this device" else if (s.eqEnabled) "${s.eqPreset.label} preset" else "Off") { nav.go(Route.Equalizer) }
        LinkRow("Storage & Catalog Sync", "${Sizes.format(bytes)} downloaded") { nav.go(Route.Storage) }
        LinkRow("About & Attribution", "Sources & app info") { nav.go(Route.About) }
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
        Toggle("Hindi (हिन्दी)", "Show Hindi titles", s.showHindi, s.showEnglish) { on -> vm.update { it.copy(showHindi = on) } }
        Toggle("English", "Show English titles", s.showEnglish, s.showHindi) { on -> vm.update { it.copy(showEnglish = on) } }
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
        LinkRow("Speed of spoken audio", PlaybackRules.speedLabel(s.discourseSpeed), onClick = onSpeed)
        Toggle("Gapless playback", "Seamless transition between parts", s.gapless) { on -> vm.update { it.copy(gapless = on) } }
        Toggle("Autoplay next episode", "Continue with the next one in the series", s.autoplayNext) { on -> vm.update { it.copy(autoplayNext = on) } }
        Toggle("Skip silence", "Trim long pauses in spoken audio", s.skipSilence) { on -> vm.update { it.copy(skipSilence = on) } }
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
    val sources by vm.sources.collectAsStateWithLifecycle()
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
            listOf(c.primary to "Downloads (${Sizes.format(downloads)})", c.textSecondary to "Covers (${Sizes.format(cache)})").forEach { (color, label) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.size(10.dp).background(color, CircleShape)); SText(label, style = Type.label, color = c.textSecondary) } }
        }
        Pill("Clear cache (${Sizes.format(cache)})", { vm.clearCache(); nav.message("Cache cleared") }, Modifier.fillMaxWidth(), PillStyle.OUTLINE, enabled = cache > 0)
        if (downloads > 0) Pill("Remove all downloads", { confirm = true }, Modifier.padding(top = Space.sm).fillMaxWidth(), PillStyle.OUTLINE)
        Box(Modifier.padding(vertical = Space.lg).fillMaxWidth().height(1.dp).background(c.divider))
        if (sync.running) SyncCard(sync, "catalog") else {
            Heading("Audio catalog sync")
            if (sources.none { it.enabled }) { SText("No audio source is connected.", Modifier.padding(top = Space.xs), color = c.textSecondary); return@Page }
            SText("Receives titles and covers from ${sources.filter { it.enabled }.joinToString { it.info.name }}. Audio itself is only streamed, never stored.", Modifier.padding(top = Space.xs), color = c.textSecondary)
            Row(Modifier.padding(vertical = Space.s12)) { SText("Last synced", Modifier.weight(1f), Type.label, c.textSecondary); SText(if (s.lastSyncAt == 0L) "Never" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.lastSyncAt)), style = Type.label, color = c.primary) }
            sync.error?.let { SText(it, Modifier.padding(bottom = Space.sm), Type.label, c.error) }
            Pill("Refresh catalog now", vm::refresh, Modifier.fillMaxWidth())
            Pill("Clear catalog data", { vm.clearCatalog(); nav.message("Catalog data cleared. Your library stays.") }, Modifier.padding(top = Space.sm).fillMaxWidth(), PillStyle.OUTLINE)
        }
    }
    if (confirm) androidx.compose.material3.AlertDialog({ confirm = false }, containerColor = c.elevated, title = { SText("Remove all downloads?", style = Type.titleLg) }, text = { SText("This frees ${Sizes.format(downloads)}. You can download the tracks again.", color = c.textSecondary) },
        confirmButton = { TextAction("Remove", { confirm = false; vm.removeDownloads() }, color = c.primary) }, dismissButton = { TextAction("Cancel", { confirm = false }) })
}

@Composable
fun SyncCard(sync: SyncState, provider: String) {
    val c = Sonivo.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.elevated).padding(Space.md), Arrangement.spacedBy(Space.s12)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s12), verticalAlignment = Alignment.CenterVertically) { SIcon(R.drawable.ic_sync, null, tint = c.primary); Column { SText("Syncing $provider…", weight = FontWeight.Bold); SText("Fetching titles and covers", style = Type.label, color = c.textSecondary) } }
        ProgressLine(if (sync.total > 0) sync.done.toFloat() / sync.total else 0f, height = 6.dp)
        SText(if (sync.total > sync.done) "${sync.done} of ${sync.total} series indexed" else "${sync.done} titles loaded", style = Type.label, color = c.textSecondary)
    }
}

@Composable
fun AboutScreen(version: String, vm: SettingsViewModel = hiltViewModel()) {
    val c = Sonivo.colors
    val nav = LocalNavigator.current
    Page("About Sonivo") {
        Column(Modifier.fillMaxWidth().padding(vertical = Space.lg), horizontalAlignment = Alignment.CenterHorizontally) { Logo(80.dp); SText("sonivo", Modifier.padding(top = Space.sm), Type.headlineLg); SText("Sound Without Limits · Version $version", Modifier.padding(top = Space.sm), color = c.textSecondary) }
        Heading("Content attribution")
        val sources by vm.sources.collectAsStateWithLifecycle()
        val open = rememberOpenWeb()
        SText("Sonivo is an independent player (com.sonivo.audio). It stores no audio itself: recordings come directly from these sources and belong to their rights holders. Each title shows its own licence.", Modifier.padding(top = Space.sm, bottom = Space.sm), color = c.textSecondary)
        sources.filter { it.enabled }.forEach { p ->
            SText(p.info.name, Modifier.padding(top = Space.sm), weight = FontWeight.SemiBold); SText(p.info.attribution, style = Type.label, color = c.textSecondary)
            p.info.website?.let { site -> TextAction(Uri.parse(site).host.orEmpty(), { open(site) }, Modifier.offset(x = -Space.sm), c.primary) }
        }
        if (sources.none { it.enabled }) SText("No audio source is connected.", color = c.textSecondary)
        val youTube by vm.youTube.collectAsStateWithLifecycle()
        if (youTube != VideoAccess.MISSING) {
            SText("YouTube", Modifier.padding(top = Space.sm), weight = FontWeight.SemiBold); SText("Music videos are found with YouTube API Services and play in YouTube's own player. Sonivo is not affiliated with YouTube or Google.", style = Type.label, color = c.textSecondary)
            TextAction("YouTube Terms of Service", { open(YouTubeLinks.TERMS) }, Modifier.offset(x = -Space.sm), c.primary)
        }
        LinkRow("Open-source licenses") { nav.go(Route.Licenses) }
        LinkRow("Privacy & streaming terms") { nav.go(Route.Terms) }
    }
}

@Composable
fun LicensesScreen() = Page("Open-source licenses") {
    val resources = androidx.compose.ui.platform.LocalResources.current
    var open by remember { mutableStateOf<String?>(null) }
    @Composable fun row(name: String, text: String, full: Int? = null) {
        Column(Modifier.fillMaxWidth().then(if (full != null) Modifier.clickable(onClickLabel = "Show the licence") { open = if (open == name) null else name } else Modifier).padding(vertical = Space.sm)) {
            SText(name, weight = FontWeight.SemiBold); SText(text + if (full != null) " Tap for the full text." else "", Modifier.padding(top = 2.dp), Type.label, Sonivo.colors.textSecondary)
            if (full != null && open == name) SText(remember(full) { resources.openRawResource(full).bufferedReader().readText() }, Modifier.padding(top = Space.sm), Type.label, Sonivo.colors.textSecondary)
        }
    }
    val apache = com.sonivo.feature.settings.R.raw.licence_apache
    row("Sonivo", "Copyright 2026 mozammilraja. MIT License: the code is free to use, change and share. Source: github.com/mozammilrja/Sonivo")
    row("AndroidX, Jetpack Compose, Media3, Room, Glance", "Copyright The Android Open Source Project. Apache License 2.0.", apache)
    row("Kotlin, Coroutines, Serialization", "Copyright JetBrains s.r.o. and contributors. Apache License 2.0.", apache)
    row("Dagger & Hilt, Guava, Error Prone, J2ObjC", "Copyright Google LLC and contributors. Apache License 2.0.", apache)
    row("OkHttp and Okio", "Copyright Square, Inc. Apache License 2.0.", apache)
    row("Coil", "Copyright Coil Contributors. Apache License 2.0.", apache)
    row("Accompanist, JSpecify, JSR-305, Inject annotations", "Copyright their authors. Apache License 2.0.", apache)
    row("Protocol Buffers (in DataStore and Glance)", "Copyright Google Inc. BSD 3-Clause License.", com.sonivo.feature.settings.R.raw.licence_protobuf)
    row("Public Suffix List (in OkHttp)", "Mozilla Public License 2.0, mozilla.org/MPL/2.0. Source: publicsuffix.org/list/public_suffix_list.dat")
    row("Material Symbols", "Copyright Google LLC. Apache License 2.0.", apache)
    row("Inter", "Copyright The Inter Project Authors.", com.sonivo.feature.settings.R.raw.licence_inter)
    row("Noto Sans Devanagari", "Copyright The Noto Project Authors.", com.sonivo.feature.settings.R.raw.licence_noto)
}

@Composable
fun TermsScreen(vm: SettingsViewModel = hiltViewModel()) = Page("Privacy & streaming terms") {
    val youTube by vm.youTube.collectAsStateWithLifecycle()
    val open = rememberOpenWeb()
    @Composable fun part(title: String, body: String) { Heading(title, Modifier.padding(top = Space.md)); SText(body, Modifier.padding(top = Space.xs), color = Sonivo.colors.textSecondary) }
    part("What stays on your device", "Likes, playlists, history, searches, podcast addresses, followed artists, the queue, settings and covers are stored on this device. If Android's backup is switched on, all of this except covers is included in your encrypted device backup. Android Auto, the Google app, Wear OS and apps that came with the phone can browse your library, so that you can control Sonivo from them; apps with notification access see what is playing. Sonivo has no account, no analytics and no advertising.")
    part("What is sent", (if ("archive" in LocalProviders.current) "The Internet Archive is switched on from the start and is contacted when you open the app; you can switch it off under Audio Sources. " else "") + "Sonivo contacts the sources that are switched on, the servers they stream from, and the servers that hold their covers. Those can belong to third parties and are contacted as soon as a cover is shown, also for titles in your library. All of them see your IP address and what is requested, like any website does. A private podcast address can contain a personal key; it goes to that podcast's server. Podcast publishers may count plays." + (if (LocalProviders.current.keys.any { it in setOf("archive", "radio", "jamendo") }) " Search words are sent to the sources that are switched on, except for podcasts." else " Your searches stay on the phone" + (if (youTube != VideoAccess.MISSING) ", unless you switch on YouTube videos." else ".")) + (if ("radio" in LocalProviders.current) " For radio, the directory radio-browser.info is told which station starts." else ""))
    if (youTube != VideoAccess.MISSING) {
        part("Music videos from YouTube", "Sonivo uses YouTube API Services. By switching the videos on you agree to be bound by the YouTube Terms of Service. Only after you agree does Sonivo contact YouTube: Google then receives your IP address, your country setting, the app's name and signature, and the words you search for. Watching a video opens YouTube's own player, which shows advertising, learns what you watch, and can store cookies and similar data inside this app; Google's privacy policy applies to that. Sonivo itself doesn't record which videos you watch. Titles, pictures and channel names are kept on this device for at most 30 days (pictures only while they are shown), saved videos only as their number until you remove them. Switching YouTube off under Audio Sources withdraws your agreement and deletes this data and the player's cookies. Data Google already has is managed in your Google account.")
        FlowRow(Modifier.offset(x = -Space.sm)) { TextAction("YouTube Terms of Service", { open(YouTubeLinks.TERMS) }, color = Sonivo.colors.primary); TextAction("Google Privacy Policy", { open(YouTubeLinks.GOOGLE_PRIVACY) }, color = Sonivo.colors.primary) }
    }
    part("Audio rights", "Recordings belong to their rights holders. Every title shows its source and, where stated, its licence. Many Creative Commons licences forbid commercial use or changes. Public-domain status follows US law and can differ in your country. Radio stations are responsible for their own programmes.")
}

@Composable
fun SourcesScreen(clearPlayer: () -> Unit = {}, vm: SettingsViewModel = hiltViewModel()) {
    val youTube by vm.youTube.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val feeds by vm.feeds.collectAsStateWithLifecycle()
    val adding by vm.adding.collectAsStateWithLifecycle()
    val error by vm.addError.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    SourcesContent(sources, feeds, adding, error, vm::enable, { a, done -> vm.addFeed(a) { id -> done(); nav.message("Podcast added", "Open") { nav.go(Route.Series(id)) } } }, vm::removeFeed, youTube, { on -> vm.setYouTube(on, clearPlayer) })
}

@Composable
fun SourcesContent(sources: List<ProviderState>, feeds: List<PodcastFeed>, adding: Boolean, error: String?, onEnable: (String, Boolean) -> Unit, onAdd: (address: String, done: () -> Unit) -> Unit, onRemove: (String) -> Unit, youTube: VideoAccess = VideoAccess.MISSING, onYouTube: (Boolean) -> Unit = {}) {
    val c = Sonivo.colors
    var terms by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<ProviderInfo?>(null) }
    var address by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val entry = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var typing by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    LaunchedEffect(typing, keyboard, error) { if (typing) entry.bringIntoView() }
    fun add() { val sent = address; onAdd(sent) { if (address == sent) address = "" } }
    Page("Audio Sources") {
        SText("Sonivo plays audio directly from these sources. Each one works on its own.", Modifier.padding(vertical = Space.sm), color = c.textSecondary)
        sources.filter { it.health != ProviderHealth.BLOCKED || sources.any { s -> s.info.isSample } }.forEach { p ->
            val blocked = p.health == ProviderHealth.BLOCKED
            Toggle(p.info.name, p.info.description, p.enabled, !blocked) { on -> if (on && p.info.notice.isNotEmpty()) asking = p.info else onEnable(p.info.id, on) }
            val (text, color) = when (p.health) {
                ProviderHealth.CONNECTED -> "Connected · ${p.detail}" to c.primary
                ProviderHealth.LOADING -> "Loading…" to c.textSecondary
                ProviderHealth.FAILED -> "Not reachable: ${p.detail}" to c.error
                ProviderHealth.BLOCKED -> "Not available: ${p.detail}" to c.textSecondary
                ProviderHealth.NOT_LOADED -> p.detail.ifEmpty { "Switched on" } to c.textSecondary
                ProviderHealth.OFF -> "Off" to c.textSecondary
            }
            SText(text, Modifier.padding(bottom = Space.md), Type.label, color)
        }
        if (youTube != VideoAccess.MISSING) {
            Heading("Videos", Modifier.padding(top = Space.sm))
            Toggle("YouTube music videos", "Official search and player of YouTube. Videos only play while you see them", youTube == VideoAccess.ON) { on -> if (on) terms = true else onYouTube(false) }
            SText(if (youTube == VideoAccess.ON) "Switched on" else "Off", Modifier.padding(bottom = Space.md), Type.label, if (youTube == VideoAccess.ON) c.primary else c.textSecondary)
        }
        Heading("Add a podcast", Modifier.padding(top = Space.lg))
        SText("Paste the RSS address from the publisher's website.", Modifier.padding(top = Space.xs), Type.label, c.textSecondary)
        Column(Modifier.bringIntoViewRequester(entry)) {
        Row(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).heightIn(min = Space.touch).onFocusChanged { typing = it.hasFocus }.clip(RoundedCornerShape(6.dp)).background(c.elevated).padding(horizontal = Space.s12), Alignment.CenterStart) {
                if (address.isEmpty()) SText("https://…", color = c.textMuted)
                androidx.compose.foundation.text.BasicTextField(address, { address = it.take(2_000) }, Modifier.fillMaxWidth().semantics { contentDescription = "Podcast address" }, singleLine = true, textStyle = Type.body.copy(color = c.textPrimary), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.primary),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (address.isNotBlank() && !adding) add() }))
            }
            Pill(if (adding) "Checking…" else "Add", { add() }, enabled = address.isNotBlank() && !adding, padding = Space.md)
        }
        error?.let { SText(it, Modifier.padding(top = Space.sm).semantics { liveRegion = LiveRegionMode.Polite }, Type.label, c.error) }
        }
        feeds.forEach { f -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { SText(f.title, weight = FontWeight.Medium, maxLines = 1); SText(Uri.parse(f.url).host.orEmpty(), style = Type.label, color = c.textSecondary, maxLines = 1) }; IconBtn(R.drawable.ic_close, "Remove ${f.title}", { onRemove(f.url) }, size = 20.dp, tint = c.textSecondary) } }
    }
    if (terms) androidx.compose.material3.AlertDialog({ terms = false }, containerColor = c.elevated, title = { SText("Add music videos from YouTube?", style = Type.titleLg) }, text = { YouTubeTerms(Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextAction("Agree and continue", { onYouTube(true); terms = false }, color = c.primary) }, dismissButton = { TextAction("Cancel", { terms = false }) })
    asking?.let { p -> androidx.compose.material3.AlertDialog({ asking = null }, containerColor = c.elevated, title = { SText("Switch on ${p.name}?", style = Type.titleLg) }, text = { SText(p.notice, color = c.textSecondary) },
        confirmButton = { TextAction("Switch on", { onEnable(p.id, true); asking = null }, color = c.primary) }, dismissButton = { TextAction("Cancel", { asking = null }) }) }
}
