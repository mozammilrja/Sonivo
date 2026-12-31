package com.sonivo.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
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
class SettingsViewModel @Inject constructor(private val repo: SettingsRepository, private val catalog: CatalogRepository, private val downloads: DownloadRepository, private val feedStore: FeedStore, private val podcasts: PodcastSubscriptions, private val library: LibraryRepository, private val player: PlayerController, private val videos: VideoRepository, @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())
    val downloaded = downloads.downloads().map { l -> l.sumOf { it.bytesDone } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val cache = MutableStateFlow(0L)
    val free = MutableStateFlow(0L)
    val sync = catalog.sync
    val sources = catalog.sources.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val feeds = feedStore.feeds().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val adding = MutableStateFlow(false)
    val addError = MutableStateFlow<String?>(null)
    fun enable(id: String, on: Boolean) { lasting.launch { repo.update { it.copy(providerChoices = it.providerChoices + (id to on)) }; catalog.refresh() } }
    val youTube = videos.access.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VideoAccess.MISSING)
    fun setYouTube(on: Boolean, cleared: () -> Unit = {}) { lasting.launch { if (on) videos.agree() else { videos.switchOff(); ImageCache.forgetShown(context); cleared() } } }
    private var gone = false
    override fun onCleared() { gone = true }
    /** Goes on when the page is closed; then the outcome is told by [failed] instead of on the page. */
    fun addFeed(address: String, failed: (String) -> Unit = {}, done: (String) -> Unit) { lasting.launch {
        adding.value = true; addError.value = null
        fun fail(e: String?) { if (gone) failed(context.getString(R.string.podcast_not_added, e.orEmpty())) else addError.value = e }
        try { val id = podcasts.add(address); repo.update { it.copy(providerChoices = it.providerChoices + ("podcast" to true)) }; catalog.refresh(); done(id) }
        catch (e: java.io.IOException) { fail(ProviderManager.describe(e)) } catch (e: CatalogException) { fail(e.message) } finally { adding.value = false }
    } }
    fun removeFeed(url: String, done: () -> Unit = {}) { lasting.launch { val id = podcasts.remove(url); player.drop(id); ImageCache.forget(context, catalog.forget(id)); done(); catalog.refresh()
        // A refresh that was already running may have brought it back; the listener may have added it again.
        if (feedStore.feeds().first().none { it.url == url }) catalog.forget(id) } }
    fun clearCatalog(done: () -> Unit = {}) { lasting.launch { catalog.clearMetadata(); done(); catalog.refresh() } }
    init { measure() }
    private fun measure() { viewModelScope.launch { cache.value = ImageCache.bytes(context); free.value = downloads.freeBytes() } }
    fun update(f: (UserSettings) -> UserSettings) { lasting.launch { repo.update(f) } }
    fun clearCache() { lasting.launch { ImageCache.clear(context); measure() } }
    fun removeDownloads() { lasting.launch { downloads.removeAll(); measure() } }
    fun refresh() { lasting.launch { catalog.refresh() } }
    fun clearHistory(done: () -> Unit = {}) { lasting.launch { player.forget(); library.clearHistory(); done() } }
    fun clearSearches() { lasting.launch { library.clearSearches() } }
    /** Everything the listener collected. Downloads and podcast addresses have their own switches. */
    fun clearLibrary(done: () -> Unit = {}) { lasting.launch { library.clearCollected(); videos.clearSaved(); done() } }
}

@Composable
internal fun Page(title: String, trailing: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    TopBar(title, LocalNavigator.current::back, trailing = trailing)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.page).padding(bottom = Space.xl), content = content)
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) = SText(text, modifier.semantics { heading() }, Type.section)

@Composable
private fun LinkRow(title: String, subtitle: String? = null, icon: Int = R.drawable.ic_chevron_right, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = Sizing.setting).clickable(role = Role.Button, onClick = onClick).padding(vertical = Space.s12), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { SText(title, style = Type.titleMd); if (subtitle != null) SText(subtitle, Modifier.padding(top = Space.line), Type.label, Sonivo.colors.textSecondary) }
    SIcon(icon, null, size = Sizing.icon, tint = Sonivo.colors.textSecondary)
}

@Composable
private fun Toggle(title: String, subtitle: String, on: Boolean, enabled: Boolean = true, status: Pair<String, Color>? = null, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = Sizing.setting).toggleable(on, enabled, Role.Switch, onValueChange = onChange).padding(vertical = Space.s12), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = Space.md)) { SText(title, style = Type.titleMd); SText(subtitle, Modifier.padding(top = Space.line), Type.label, Sonivo.colors.textSecondary); status?.let { (text, color) -> SText(text, Modifier.padding(top = Space.xs), Type.label, color) } }
    SSwitch(on, null)
}

@Composable
fun SettingsScreen(showDeveloper: Boolean, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val bytes by vm.downloaded.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val languages = if (s.languages.isEmpty()) stringResource(R.string.all_languages_2) else count(R.plurals.languages, s.languages.size)
    Page(stringResource(R.string.settings)) {
        SText(when { sync.running -> stringResource(R.string.loading_the_catalogue); sources.isNotEmpty() && sources.none { it.enabled } -> stringResource(R.string.no_audio_source); s.lastSyncAt > 0 -> stringResource(R.string.catalogue_synced); else -> stringResource(R.string.not_synced_yet) }, Modifier.padding(bottom = Space.sm), Type.label, Sonivo.colors.textSecondary)
        val youTube by vm.youTube.collectAsStateWithLifecycle()
        LinkRow(stringResource(R.string.audio_sources), (sources.filter { it.enabled }.map { it.info.name } + if (youTube == VideoAccess.ON) listOf(stringResource(R.string.youtube)) else emptyList()).joinToString().ifEmpty { stringResource(R.string.none_switched_on) }) { nav.go(Route.Sources) }; Hairline()
        LinkRow(stringResource(R.string.appearance_and_languages), "${when (s.theme) { ThemeMode.DARK -> stringResource(R.string.dark_theme); ThemeMode.LIGHT -> stringResource(R.string.light_theme); ThemeMode.SYSTEM -> stringResource(R.string.system_theme) }} · $languages") { nav.go(Route.Appearance) }; Hairline()
        LinkRow(stringResource(R.string.sound), stringResource(R.string.crossfade_spoken_audio, if (s.crossfadeSec == 0) stringResource(R.string.off_2) else stringResource(R.string.seconds_short, s.crossfadeSec), PlaybackRules.speedLabel(s.discourseSpeed))) { nav.go(Route.PlaybackSettings) }; Hairline()
        LinkRow(stringResource(R.string.equaliser), if (!AudioEffects.equalizerSupported) stringResource(R.string.not_supported_by_this_device) else if (s.eqEnabled) stringResource(s.eqPreset.label) else stringResource(R.string.off)) { nav.go(Route.Equalizer) }; Hairline()
        LinkRow(stringResource(R.string.privacy), stringResource(R.string.what_is_stored_and_what_is_sent)) { nav.go(Route.Privacy) }; Hairline()
        LinkRow(stringResource(R.string.storage_and_catalogue), stringResource(R.string.amount_downloaded, Sizes.format(bytes))) { nav.go(Route.Storage) }; Hairline()
        LinkRow(stringResource(R.string.about_sonivo), stringResource(R.string.sources_credits_and_licences)) { nav.go(Route.About) }
        if (showDeveloper) LinkRow(stringResource(R.string.developer_tools), stringResource(R.string.debug_builds_only), R.drawable.ic_bug_report) { nav.go(Route.Developer) }
    }
}

@Composable
fun AppearanceScreen(vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = Sonivo.colors
    Page(stringResource(R.string.appearance_and_languages)) {
        Heading(stringResource(R.string.theme), Modifier.padding(bottom = Space.sm))
        Row(Modifier.padding(top = Space.xs), Arrangement.spacedBy(Space.gap)) {
            listOf(ThemeMode.DARK to stringResource(R.string.dark), ThemeMode.LIGHT to stringResource(R.string.light), ThemeMode.SYSTEM to stringResource(R.string.follow_system)).forEach { (mode, title) ->
                val on = s.theme == mode
                Column(Modifier.weight(1f).selectable(on, role = Role.RadioButton) { vm.update { it.copy(theme = mode) } }) {
                    Row(Modifier.fillMaxWidth().height(132.dp).clip(ControlShape).border(if (on) 2.dp else 1.dp, if (on) c.primary else c.selected, ControlShape)) { if (mode != ThemeMode.LIGHT) Preview(DarkColors, Modifier.weight(1f)); if (mode != ThemeMode.DARK) Preview(LightColors, Modifier.weight(1f)) }
                    SText(title, Modifier.padding(vertical = Space.sm), Type.label, if (on) c.textPrimary else c.textSecondary, if (on) FontWeight.SemiBold else null, maxLines = 2)
                }
            }
        }
        SText(stringResource(R.string.animations_follow_androids_setting), Modifier.padding(top = Space.sm), Type.label, c.textSecondary)
        Heading(stringResource(R.string.preferred_languages), Modifier.padding(top = Space.xl)); SText(stringResource(R.string.languages_you_choose_come_first_on_home), Modifier.padding(top = Space.xs, bottom = Space.sm), Type.label, c.textSecondary)
        LanguageGrid(s.languages, { l -> vm.update { it.copy(languages = if (l.name in it.languages) it.languages - l.name else it.languages + l.name) } }, Modifier.padding(top = Space.s12))
        Heading(stringResource(R.string.audio_languages), Modifier.padding(top = Space.xl, bottom = Space.xs))
        // At least one language stays on, otherwise the catalog would look empty.
        Toggle(stringResource(R.string.hindi_2), stringResource(R.string.hindi_titles_of_your_audio_sources), s.showHindi, s.showEnglish) { on -> vm.update { it.copy(showHindi = on) } }
        Hairline()
        Toggle(stringResource(R.string.english), stringResource(R.string.english_titles_of_your_audio_sources), s.showEnglish, s.showHindi) { on -> vm.update { it.copy(showEnglish = on) } }
    }
}

/** A tiny page of Sonivo in the colours of a theme. */
@Composable
private fun Preview(p: SonivoColors, modifier: Modifier) = Column(modifier.fillMaxHeight().background(p.background).padding(Space.sm), Arrangement.spacedBy(Space.s6)) {
    Box(Modifier.fillMaxWidth(.6f).height(7.dp).background(p.textPrimary)); Box(Modifier.fillMaxWidth().weight(1f).background(Tone.LIKED.field(p))); Box(Modifier.fillMaxWidth(.8f).height(4.dp).background(p.textSecondary)); Box(Modifier.size(14.dp).background(p.primary, CircleShape))
}

/** What is stored and sent, and the ways to delete it, in one place. */
@Composable
fun PrivacyScreen(clearPlayer: () -> Unit = {}, vm: SettingsViewModel = hiltViewModel()) {
    val res = LocalResources.current
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    val youTube by vm.youTube.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    Page(stringResource(R.string.privacy)) {
        SText(stringResource(R.string.sonivo_has_no_account_no_analytics_and), color = c.textSecondary)
        SText(stringResource(R.string.the_sources_you_switch_on_see_your), Modifier.padding(top = Space.sm, bottom = Space.md), color = c.textSecondary)
        Hairline()
        LinkRow(stringResource(R.string.clear_listening_history_2), stringResource(R.string.also_forgets_where_you_stopped), R.drawable.ic_delete) { ask = Triple(res.getString(R.string.clear_listening_history), res.getString(R.string.saved_positions_and_the_queue_are_removed)) { vm.clearHistory { nav.message(res.getString(R.string.history_cleared)) } } }; Hairline()
        LinkRow(stringResource(R.string.clear_searches), stringResource(R.string.words_you_searched_for_and_stored_answers), R.drawable.ic_delete) { vm.clearSearches(); nav.message(res.getString(R.string.searches_cleared)) }; Hairline()
        LinkRow(stringResource(R.string.clear_likes_and_playlists), stringResource(R.string.liked_tracks_saved_titles_and_videos_followed), R.drawable.ic_delete) { ask = Triple(res.getString(R.string.clear_likes_and_playlists_2), res.getString(R.string.this_cant_be_undone_downloads_and_podcasts)) { vm.clearLibrary { nav.message(res.getString(R.string.library_cleared)) } } }; Hairline()
        if (youTube == VideoAccess.ON) { LinkRow(stringResource(R.string.remove_youtube_data_and_consent), stringResource(R.string.switches_the_videos_off_and_deletes_their), R.drawable.ic_delete) { ask = Triple(res.getString(R.string.remove_youtube_data), res.getString(R.string.music_videos_disappear_until_you_agree_again)) { vm.setYouTube(false) { clearPlayer(); nav.message(res.getString(R.string.youtube_switched_off)) } } }; Hairline() }
        LinkRow(stringResource(R.string.privacy_policy), stringResource(R.string.what_is_stored_and_sent_how_to)) { nav.go(Route.Terms) }
    }
    ask?.let { (title, body, act) -> Confirm(title, body, stringResource(R.string.clear), { ask = null }, act) }
}

@Composable
fun PlaybackSettingsScreen(onSpeed: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = Sonivo.colors
    var fade by remember(s.crossfadeSec) { mutableFloatStateOf(s.crossfadeSec.toFloat()) }
    Page(stringResource(R.string.sound)) {
        Row { SText(stringResource(R.string.crossfade_for_music), Modifier.weight(1f), Type.titleMd); SText(if (fade < .5f) stringResource(R.string.off) else stringResource(R.string.seconds_short, fade.roundToInt()), style = Type.label, color = c.primary) }
        SText(stringResource(R.string.music_tracks_overlap_while_one_fades_into), style = Type.label, color = c.textSecondary)
        SlimSlider(fade / 12f, stringResource(R.string.crossfade_seconds), count(R.plurals.seconds, fade.roundToInt()), { fade = it * 12 }) { v -> vm.update { it.copy(crossfadeSec = (v * 12).roundToInt()) } }
        Row(Modifier.padding(bottom = Space.md)) { SText(stringResource(R.string.off), Modifier.weight(1f), Type.label, c.textSecondary); SText(stringResource(R.string.seconds_short, 12), style = Type.label, color = c.textSecondary) }
        Hairline()
        LinkRow(stringResource(R.string.speed_of_spoken_audio), PlaybackRules.speedLabel(s.discourseSpeed), onClick = onSpeed)
        Hairline()
        Toggle(stringResource(R.string.gapless_playback), stringResource(R.string.seamless_transition_between_parts), s.gapless) { on -> vm.update { it.copy(gapless = on) } }
        Hairline()
        Toggle(stringResource(R.string.autoplay_next_episode), stringResource(R.string.continue_with_the_next_one_in_the), s.autoplayNext) { on -> vm.update { it.copy(autoplayNext = on) } }
        Hairline()
        Toggle(stringResource(R.string.skip_silence), stringResource(R.string.trim_long_pauses_in_spoken_audio), s.skipSilence) { on -> vm.update { it.copy(skipSilence = on) } }
        Hairline()
        Toggle(stringResource(R.string.normalise_volume), if (AudioEffects.levellingSupported) stringResource(R.string.keeps_recordings_at_a_similar_volume) else stringResource(R.string.not_supported_by_this_device), s.normalizeVolume && AudioEffects.levellingSupported, AudioEffects.levellingSupported) { on -> vm.update { it.copy(normalizeVolume = on) } }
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
    if (!AudioEffects.equalizerSupported) { Page(stringResource(R.string.equaliser)) { SText(stringResource(R.string.this_device_doesnt_offer_an_equaliser_to), Modifier.padding(top = Space.md), color = c.textSecondary) }; return }
    Page(stringResource(R.string.equaliser), { SSwitch(s.eqEnabled, { on -> vm.update { it.copy(eqEnabled = on) } }, Modifier.padding(end = Space.s12), label = stringResource(R.string.equaliser)) }) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Space.sm)) {
            EqPreset.entries.filter { it != EqPreset.CUSTOM || s.eqPreset == EqPreset.CUSTOM }.forEach { p -> Chip(stringResource(p.label), s.eqPreset == p, { if (p != EqPreset.CUSTOM) vm.update { it.copy(eqPreset = p, eqBands = p.gains, eqEnabled = true) } }) }
        }
        Row(Modifier.padding(top = Space.md).fillMaxWidth().clip(PanelShape).background(c.surface).padding(horizontal = Space.s12, vertical = Space.lg), Arrangement.SpaceBetween) {
            listOf(R.string.band_60, R.string.band_230, R.string.band_910, R.string.band_3600, R.string.band_14000).forEachIndexed { i, name -> val label = stringResource(name)
                Band(label, s.eqBands[i], s.eqEnabled, Modifier.weight(1f)) { v -> vm.update { it.copy(eqPreset = EqPreset.CUSTOM, eqEnabled = true, eqBands = it.eqBands.toMutableList().apply { set(i, v) }) } }
            }
        }
        SText(stringResource(R.string.uses_your_devices_own_equaliser_some_bluetooth), Modifier.padding(top = Space.md), Type.label, c.textSecondary)
    }
}

@Composable
private fun Band(label: String, value: Float, enabled: Boolean, modifier: Modifier, onChange: (Float) -> Unit) {
    val c = Sonivo.colors
    val res = LocalResources.current
    var drag by remember { mutableStateOf<Float?>(null) }
    val v = drag ?: value
    val change by rememberUpdatedState(onChange)
    val db = ((v - .5f) * 20).roundToInt()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        BoxWithConstraints(
            Modifier.width(Space.touch).height(176.dp).semantics {
                contentDescription = label; stateDescription = res.getQuantityString(R.plurals.decibels, db, db); progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f)
                setProgress { change(it.coerceIn(0f, 1f)); true }
            }.pointerInput(Unit) { detectTapGestures { change((1 - it.y / size.height).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) { detectVerticalDragGestures({ drag = (1 - it.y / size.height).coerceIn(0f, 1f) }, { drag?.let { change(it) }; drag = null }, { drag = null }) { e, _ -> e.consume(); drag = (1 - e.position.y / size.height).coerceIn(0f, 1f) } },
            Alignment.BottomCenter,
        ) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(c.divider, CircleShape))
            Box(Modifier.width(6.dp).fillMaxHeight(v).background(if (enabled) c.primary else c.textMuted, CircleShape))
            Box(Modifier.offset(y = -(maxHeight - 16.dp) * v).size(16.dp).background(c.textPrimary, CircleShape))
        }
        SText(label, style = Type.label, color = c.textSecondary, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun StorageScreen(vm: SettingsViewModel = hiltViewModel()) {
    val res = LocalResources.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val downloads by vm.downloaded.collectAsStateWithLifecycle()
    val cache by vm.cache.collectAsStateWithLifecycle()
    val free by vm.free.collectAsStateWithLifecycle()
    val sync by vm.sync.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val c = Sonivo.colors
    var confirm by remember { mutableStateOf(false) }
    Page(stringResource(R.string.storage_and_catalogue)) {
        Row(Modifier.padding(bottom = Space.s12), verticalAlignment = Alignment.CenterVertically) { Heading(stringResource(R.string.storage_used), Modifier.weight(1f)); SText(Sizes.format(downloads + cache), style = Type.label, color = c.textSecondary) }
        val total = (downloads + cache + free).coerceAtLeast(1).toFloat()
        Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.divider)) {
            // A used share stays visible even when it is tiny next to the free space.
            fun share(b: Long) = if (b > 0) (b / total).coerceAtLeast(.01f) else 0f
            Box(Modifier.fillMaxHeight().fillMaxWidth(share(downloads)).background(c.primary)); Box(Modifier.fillMaxHeight().fillMaxWidth(share(cache)).background(c.textSecondary))
        }
        FlowRow(Modifier.padding(vertical = Space.s12), Arrangement.spacedBy(Space.md)) {
            listOf(c.primary to stringResource(R.string.downloads_2, Sizes.format(downloads)), c.textSecondary to stringResource(R.string.covers, Sizes.format(cache))).forEach { (color, label) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s6)) { Box(Modifier.size(10.dp).background(color, CircleShape)); SText(label, style = Type.label, color = c.textSecondary) } }
        }
        Pill(stringResource(R.string.clear_cache, Sizes.format(cache)), { vm.clearCache(); nav.message(res.getString(R.string.cache_cleared)) }, Modifier.fillMaxWidth(), PillStyle.OUTLINE, enabled = cache > 0)
        if (downloads > 0) Pill(stringResource(R.string.remove_all_downloads), { confirm = true }, Modifier.padding(top = Space.sm).fillMaxWidth(), PillStyle.OUTLINE)
        Spacer(Modifier.height(Space.xl))
        if (sync.running) SyncCard(sync) else {
            Heading(stringResource(R.string.catalogue))
            if (sources.none { it.enabled }) { SText(stringResource(R.string.no_audio_source_is_connected), Modifier.padding(top = Space.xs), color = c.textSecondary); return@Page }
            SText(stringResource(R.string.receives_titles_and_covers_from_audio_is, sources.filter { it.enabled }.joinToString { it.info.name }), Modifier.padding(top = Space.xs), color = c.textSecondary)
            Row(Modifier.padding(vertical = Space.s12)) { SText(stringResource(R.string.last_synced), Modifier.weight(1f), Type.label, c.textSecondary); SText(if (s.lastSyncAt == 0L) stringResource(R.string.never) else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.lastSyncAt)), style = Type.label, color = c.primary) }
            sync.error?.let { SText(it, Modifier.padding(bottom = Space.sm), Type.label, c.error) }
            Pill(stringResource(R.string.refresh_catalogue), vm::refresh, Modifier.fillMaxWidth())
            Pill(stringResource(R.string.clear_catalogue), { vm.clearCatalog { nav.message(res.getString(R.string.catalogue_cleared_your_library_stays)) } }, Modifier.padding(top = Space.sm).fillMaxWidth(), PillStyle.OUTLINE)
        }
    }
    if (confirm) Confirm(stringResource(R.string.remove_all_downloads_2), stringResource(R.string.this_frees_you_can_download_the_tracks, Sizes.format(downloads)), stringResource(R.string.remove), { confirm = false }) { vm.removeDownloads() }
}

@Composable
fun SyncCard(sync: SyncState) {
    val c = Sonivo.colors
    Column(Modifier.fillMaxWidth().clip(PanelShape).background(c.elevated).padding(Space.md), Arrangement.spacedBy(Space.s12)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s12), verticalAlignment = Alignment.CenterVertically) { SIcon(R.drawable.ic_sync, null, tint = c.primary); Column { SText(stringResource(R.string.updating_the_catalogue), weight = FontWeight.SemiBold); SText(stringResource(R.string.fetching_titles_and_covers), style = Type.label, color = c.textSecondary) } }
        ProgressLine(if (sync.total > 0) sync.done.toFloat() / sync.total else 0f, height = 6.dp)
        SText(if (sync.total > sync.done) stringResource(R.string.of_series_loaded, sync.done, sync.total) else stringResource(R.string.titles_loaded, sync.done), style = Type.label, color = c.textSecondary)
    }
}

@Composable
fun AboutScreen(version: String, vm: SettingsViewModel = hiltViewModel()) {
    val c = Sonivo.colors
    val nav = LocalNavigator.current
    Page(stringResource(R.string.about_sonivo)) {
        Logo(96.dp); SText(stringResource(R.string.sound_without_limits_version, version), Modifier.padding(top = Space.s12, bottom = Space.xl), color = c.textSecondary)
        Heading(stringResource(R.string.where_the_audio_comes_from))
        val sources by vm.sources.collectAsStateWithLifecycle()
        val open = rememberOpenWeb()
        SText(stringResource(R.string.sonivo_is_an_independent_player_com_sonivo), Modifier.padding(top = Space.sm, bottom = Space.sm), color = c.textSecondary)
        sources.filter { it.enabled }.forEach { p ->
            SText(p.info.name, Modifier.padding(top = Space.sm), weight = FontWeight.SemiBold); SText(p.info.attribution, style = Type.label, color = c.textSecondary)
            p.info.website?.let { site -> TextAction(Uri.parse(site).host.orEmpty(), { open(site) }, Modifier.offset(x = -Space.sm), c.primary) }
        }
        if (sources.none { it.enabled }) SText(stringResource(R.string.no_audio_source_is_connected), color = c.textSecondary)
        val youTube by vm.youTube.collectAsStateWithLifecycle()
        if (youTube.possible) {
            SText(stringResource(R.string.youtube), Modifier.padding(top = Space.sm), weight = FontWeight.SemiBold); SText(stringResource(R.string.music_videos_are_found_with_youtube_api), style = Type.label, color = c.textSecondary)
            TextAction(stringResource(R.string.youtube_terms_of_service), { open(YouTubeLinks.TERMS) }, Modifier.offset(x = -Space.sm), c.primary)
        }
        Hairline(Modifier.padding(top = Space.md)); LinkRow(stringResource(R.string.open_source_licences)) { nav.go(Route.Licenses) }
        Hairline(); LinkRow(stringResource(R.string.privacy_policy)) { nav.go(Route.Terms) }
    }
}

@Composable
fun LicensesScreen() = Page(stringResource(R.string.open_source_licences)) {
    val resources = androidx.compose.ui.platform.LocalResources.current
    var open by remember { mutableStateOf<String?>(null) }
    @Composable fun row(name: String, text: String, full: Int? = null) {
        Column(Modifier.fillMaxWidth().then(if (full != null) Modifier.clickable(onClickLabel = stringResource(R.string.show_the_licence)) { open = if (open == name) null else name } else Modifier).padding(vertical = Space.sm)) {
            SText(name, weight = FontWeight.SemiBold); SText(text + if (full != null) stringResource(R.string.tap_for_the_full_text) else "", Modifier.padding(top = Space.line), Type.label, Sonivo.colors.textSecondary)
            if (full != null && open == name) SText(remember(full) { resources.openRawResource(full).bufferedReader().readText() }, Modifier.padding(top = Space.sm), Type.label, Sonivo.colors.textSecondary)
        }
    }
    val apache = com.sonivo.feature.settings.R.raw.licence_apache
    row(stringResource(R.string.sonivo), stringResource(R.string.copyright_2026_mozammilraja_mit_license_the_code))
    row(stringResource(R.string.androidx_jetpack_compose_media3_room_glance), stringResource(R.string.copyright_the_android_open_source_project_apache), apache)
    row(stringResource(R.string.compose_multiplatform_and_androidx_ports), stringResource(R.string.copyright_jetbrains_s_r_o_and_contributors), apache)
    row(stringResource(R.string.kotlin_coroutines_serialization), stringResource(R.string.copyright_jetbrains_s_r_o_and_contributors), apache)
    row(stringResource(R.string.dagger_hilt_guava_error_prone_j2objc), stringResource(R.string.copyright_google_llc_and_contributors_apache_license), apache)
    row(stringResource(R.string.okhttp_and_okio), stringResource(R.string.copyright_square_inc_apache_license_2_0), apache)
    row(stringResource(R.string.coil), stringResource(R.string.copyright_coil_contributors_apache_license_2_0), apache)
    row(stringResource(R.string.accompanist_jspecify_jsr_305_inject_annotations), stringResource(R.string.copyright_their_authors_apache_license_2_0), apache)
    row(stringResource(R.string.protocol_buffers_in_datastore_and_glance), stringResource(R.string.copyright_google_inc_bsd_3_clause_license), com.sonivo.feature.settings.R.raw.licence_protobuf)
    row(stringResource(R.string.public_suffix_list_in_okhttp), stringResource(R.string.mozilla_public_license_2_0_mozilla_org))
    row(stringResource(R.string.material_symbols), stringResource(R.string.copyright_google_llc_apache_license_2_0), apache)
    row(stringResource(R.string.newsreader), stringResource(R.string.copyright_2020_the_newsreader_project_authors), com.sonivo.feature.settings.R.raw.licence_newsreader)
    row(stringResource(R.string.hanken_grotesk), stringResource(R.string.copyright_2021_the_hanken_grotesk_project_authors), com.sonivo.feature.settings.R.raw.licence_hanken)
    row(stringResource(R.string.noto_sans_and_noto_serif_devanagari), stringResource(R.string.copyright_the_noto_project_authors), com.sonivo.feature.settings.R.raw.licence_noto)
}

@Composable
fun TermsScreen(vm: SettingsViewModel = hiltViewModel()) = Page(stringResource(R.string.privacy_policy)) {
    val youTube by vm.youTube.collectAsStateWithLifecycle()
    val open = rememberOpenWeb()
    @Composable fun part(title: String, body: String, first: Boolean = false) { Heading(title, Modifier.padding(top = if (first) 0.dp else Space.xl)); SText(body, Modifier.padding(top = Space.xs), color = Sonivo.colors.textSecondary) }
    part(stringResource(R.string.what_stays_on_your_device), stringResource(R.string.likes_playlists_history_searches_podcast_addresses_f), first = true)
    part(stringResource(R.string.what_is_sent), (if ("archive" in LocalProviders.current) stringResource(R.string.the_internet_archive_is_switched_on_from) else "") + stringResource(R.string.sonivo_contacts_the_sources_that_are_switched) + (if (LocalProviders.current.keys.any { it in setOf("archive", "radio", "jamendo", "audius", "directory") }) stringResource(R.string.search_words_are_sent_to_the_sources) else stringResource(R.string.your_searches_stay_on_the_phone) + (if (youTube.possible) stringResource(R.string.unless_you_switch_on_youtube_videos) else ".")) + (if ("radio" in LocalProviders.current) stringResource(R.string.for_radio_the_directory_radio_browser_info) else ""))
    if (youTube.possible) {
        part(stringResource(R.string.music_videos_from_youtube), stringResource(R.string.sonivo_uses_youtube_api_services_by_switching))
        FlowRow(Modifier.offset(x = -Space.sm)) { TextAction(stringResource(R.string.youtube_terms_of_service), { open(YouTubeLinks.TERMS) }, color = Sonivo.colors.primary); TextAction(stringResource(R.string.google_privacy_policy), { open(YouTubeLinks.GOOGLE_PRIVACY) }, color = Sonivo.colors.primary) }
    }
    part(stringResource(R.string.security_and_storage_time), stringResource(R.string.connections_use_https_only_your_library_stays))
    part(stringResource(R.string.contact), stringResource(R.string.sonivo_is_an_open_source_project_by))
    TextAction(stringResource(R.string.ask_a_question), { open("https://github.com/mozammilrja/Sonivo/issues") }, Modifier.offset(x = -Space.sm), Sonivo.colors.primary)
    part(stringResource(R.string.audio_rights), stringResource(R.string.recordings_belong_to_their_rights_holders_every))
}

@Composable
fun SourcesScreen(clearPlayer: () -> Unit = {}, vm: SettingsViewModel = hiltViewModel()) {
    val res = LocalResources.current
    val youTube by vm.youTube.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val feeds by vm.feeds.collectAsStateWithLifecycle()
    val adding by vm.adding.collectAsStateWithLifecycle()
    val error by vm.addError.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    SourcesContent(sources, feeds, adding, error, vm::enable, { a, done -> vm.addFeed(a, nav::message) { id -> done(); nav.message(res.getString(R.string.podcast_added), res.getString(R.string.open)) { nav.go(Route.Series(id)) } } }, { url -> vm.removeFeed(url) { nav.message(res.getString(R.string.podcast_removed_episodes_you_liked_or_played)) } }, youTube, { on -> vm.setYouTube(on, clearPlayer) })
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
    Page(stringResource(R.string.audio_sources)) {
        SText(stringResource(R.string.sonivo_plays_audio_directly_from_these_sources), Modifier.padding(bottom = Space.sm), color = c.textSecondary)
        sources.filter { it.health != ProviderHealth.BLOCKED || sources.any { s -> s.info.isSample } }.forEach { p ->
            val blocked = p.health == ProviderHealth.BLOCKED
            val status = when (p.health) {
                ProviderHealth.CONNECTED -> stringResource(R.string.connected, p.detail) to c.primary
                ProviderHealth.LOADING -> stringResource(R.string.loading_2) to c.textSecondary
                ProviderHealth.FAILED -> stringResource(R.string.not_reachable, p.detail) to c.error
                ProviderHealth.BLOCKED -> p.detail to c.textSecondary
                ProviderHealth.NOT_LOADED -> p.detail.ifEmpty { stringResource(R.string.on) } to c.textSecondary
                ProviderHealth.OFF -> stringResource(R.string.off) to c.textSecondary
            }
            Toggle(p.info.name, p.info.description, p.enabled, !blocked, status) { on -> if (on && p.info.notice.isNotEmpty()) asking = p.info else onEnable(p.info.id, on) }
            Hairline()
        }
        if (youTube == VideoAccess.NO_KEY) { Heading(stringResource(R.string.videos), Modifier.padding(top = Space.xl)); Toggle(stringResource(R.string.youtube_music_videos), stringResource(R.string.youtubes_own_search_and_player_videos_only), false, false, stringResource(R.string.videos_need_a_key) to c.textSecondary) { } }
        if (youTube.possible) {
            Heading(stringResource(R.string.videos), Modifier.padding(top = Space.xl))
            Toggle(stringResource(R.string.youtube_music_videos), stringResource(R.string.youtubes_own_search_and_player_videos_only), youTube == VideoAccess.ON, status = if (youTube == VideoAccess.ON) stringResource(R.string.on) to c.textSecondary else stringResource(R.string.off) to c.textSecondary) { on -> if (on) terms = true else onYouTube(false) }
        }
        LocalNavigator.current.let { nav -> LinkRow(stringResource(R.string.source_diagnostics), stringResource(R.string.why_a_source_shows_nothing)) { nav.go(Route.Diagnostics) } }
        Heading(stringResource(R.string.add_a_podcast), Modifier.padding(top = Space.xl))
        SText(stringResource(R.string.paste_the_rss_address_from_the_publishers), Modifier.padding(top = Space.xs), Type.label, c.textSecondary)
        Column(Modifier.bringIntoViewRequester(entry)) {
        Row(Modifier.padding(top = Space.sm), Arrangement.spacedBy(Space.sm), Alignment.CenterVertically) {
            FieldBox(Modifier.weight(1f).onFocusChanged { typing = it.hasFocus }, typing) { Box(Modifier.weight(1f).padding(end = Space.md), Alignment.CenterStart) {
                if (address.isEmpty()) SText("https://…", color = c.textMuted)
                androidx.compose.foundation.text.BasicTextField(address, { address = it.take(2_000) }, Modifier.fillMaxWidth().described(stringResource(R.string.podcast_address)), singleLine = true, textStyle = Type.body.copy(color = c.textPrimary), cursorBrush = androidx.compose.ui.graphics.SolidColor(c.primary),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (address.isNotBlank() && !adding) add() }))
            } }
            Pill(if (adding) stringResource(R.string.checking) else stringResource(R.string.add), { add() }, enabled = address.isNotBlank() && !adding, padding = Space.md)
        }
        error?.let { SText(it, Modifier.padding(top = Space.sm).semantics { liveRegion = LiveRegionMode.Polite }, Type.label, c.error) }
        }
        feeds.forEach { f -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { SText(f.title, weight = FontWeight.Medium, maxLines = 1); SText(Uri.parse(f.url).host.orEmpty(), style = Type.label, color = c.textSecondary, maxLines = 1) }; IconBtn(R.drawable.ic_close, stringResource(R.string.remove_2, f.title), { onRemove(f.url) }, size = Sizing.icon, tint = c.textSecondary) } }
    }
    if (terms) Dialog(stringResource(R.string.add_music_videos_from_youtube), stringResource(R.string.agree_and_continue), { terms = false }, { onYouTube(true); terms = false }) { YouTubeTerms(Modifier.verticalScroll(rememberScrollState())) }
    asking?.let { p -> Confirm(stringResource(R.string.switch_on, p.name), p.notice, stringResource(R.string.switch_on_2), { asking = null }) { onEnable(p.id, true) } }
}
