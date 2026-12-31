package com.sonivo.audio

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.sonivo.core.model.AudioTrack
import com.sonivo.core.model.ProviderInfo
import com.sonivo.core.ui.*
import com.sonivo.core.ui.R
import com.sonivo.feature.browse.*
import com.sonivo.feature.library.*
import com.sonivo.feature.player.*
import com.sonivo.feature.settings.*
import com.sonivo.feature.video.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

private data class Message(val text: String, val action: String?, val onAction: () -> Unit)
private enum class Tab(val label: Int, val route: Route, val icon: Int) { HOME(R.string.home, Route.Home, R.drawable.ic_home), SEARCH(R.string.search, Route.Search, R.drawable.ic_search), LIBRARY(R.string.library, Route.Library, R.drawable.ic_library_music) }

/** Screens without bottom navigation, as in the design. */
private val fullScreen = listOf(Route.Splash::class, Route.Welcome::class, Route.NowPlaying::class, Route.Queue::class, Route.Transcript::class, Route.CreatePlaylist::class, Route.AddToPlaylist::class, Route.EditPlaylist::class, Route.Video::class)
/** Settings pages keep the tabs away too, but still show what is playing. */
private val settingsPages = listOf(Route.Settings::class, Route.Appearance::class, Route.PlaybackSettings::class, Route.Equalizer::class, Route.Sources::class, Route.Storage::class, Route.Privacy::class, Route.About::class, Route.Licenses::class, Route.Terms::class, Route.Developer::class, Route.Diagnostics::class, Route.ActiveDownloads::class)
/** Headers of these reach under the status bar. */
private val edgeToEdge = listOf(Route.Category::class, Route.Series::class, Route.Artist::class, Route.Liked::class, Route.Playlist::class) + fullScreen
private val sheetEasing = CubicBezierEasing(.2f, 0f, 0f, 1f)

@Composable
fun SonivoNavigation(requested: MutableStateFlow<Route?>, finishedDownloads: Flow<String>, providers: Map<String, ProviderInfo>) {
    val controller = rememberNavController()
    val entry by controller.currentBackStackEntryAsState()
    var message by remember { mutableStateOf<Message?>(null) }
    var options by remember { mutableStateOf<AudioTrack?>(null) }
    var output by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(false) }
    var timer by remember { mutableStateOf(false) }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Tab.HOME) }
    fun has(routes: List<kotlin.reflect.KClass<out Route>>) = entry?.destination?.let { d -> routes.any { d.hasRoute(it) } } ?: true

    val navigator = remember(controller) {
        object : Navigator {
            private var last: Route? = null
            override fun go(route: Route) {
                Tab.entries.firstOrNull { it.route == route }?.let { tab = it; controller.openTab(it); controller.popBackStack(it.route, false); return }
                // The same page twice in a row (a double tap) is dropped, but one series may open another series.
                if (route == last && controller.currentDestination?.hasRoute(route::class) == true) return
                last = route
                controller.navigate(route)
            }
            private var leftAt = 0L
            /** A double tap on "Save" or the arrow leaves one page, not two. */
            override fun back() { val now = android.os.SystemClock.uptimeMillis(); if (now - leftAt < 300) return; leftAt = now; last = null; if (!controller.popBackStack()) controller.navigate(Route.Home) }
            override fun trackOptions(track: AudioTrack) { options = track }
            override fun audioOutput() { output = true }
            override fun message(text: String, action: String?, onAction: () -> Unit) { message = Message(text, action, onAction) }
        }
    }
    val destination = entry?.destination
    LaunchedEffect(destination) { Tab.entries.firstOrNull { t -> destination?.hasRoute(t.route::class) == true }?.let { tab = it } }
    val wanted by requested.collectAsState()
    // Wait for the splash screen to be gone, so "back" leads to Home.
    LaunchedEffect(wanted, destination) { val r = wanted; if (r != null && destination != null && !destination.hasRoute(Route.Splash::class) && !destination.hasRoute(Route.Welcome::class)) { requested.value = null; if (r != Route.NowPlaying || !destination.hasRoute(Route.NowPlaying::class)) navigator.go(r) } }

    val res = androidx.compose.ui.platform.LocalResources.current
    LaunchedEffect(finishedDownloads) { finishedDownloads.collect { navigator.message(res.getString(R.string.is_downloaded, it), res.getString(R.string.open)) { navigator.go(Route.Downloads) } } }

    CompositionLocalProvider(LocalNavigator provides navigator, LocalProviders provides providers) {
        val c = Sonivo.colors
        val full = has(fullScreen)
        // The keyboard covers the player bar and tabs, so pages only make room for the part of it that reaches further up.
        var bar by remember { mutableIntStateOf(0) }
        val covered = with(androidx.compose.ui.platform.LocalDensity.current) { (if (full) 0 else bar).toDp() }
        Box(Modifier.fillMaxSize().background(c.background)) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).then(if (has(edgeToEdge)) Modifier else Modifier.statusBarsPadding()).then(if (full) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))).consumeWindowInsets(PaddingValues(bottom = covered))) {
                    NavHost(controller, Route.Splash, enterTransition = { fadeIn(tween(150)) }, exitTransition = { fadeOut(tween(100)) }, popEnterTransition = { fadeIn(tween(150)) }, popExitTransition = { fadeOut(tween(100)) }) {
                        graph(controller, navigator, { speed = true }, { timer = true })
                    }
                }
                if (!full) {
                    val hideTabs = has(settingsPages)
                    Column(Modifier.onSizeChanged { bar = it.height }.background(c.deepBg).navigationBarsPadding()) {
                        MiniPlayer()
                        if (!hideTabs) BottomBar(tab) { t -> if (t == tab) controller.popToTab(t) else { tab = t; controller.openTab(t) } }
                    }
                }
            }
            // Nothing may be drawn over YouTube's player, which can reach the bottom of a low window.
            if (!(has(listOf(Route.Video::class)) && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 560)) Toast(message, Modifier.align(Alignment.BottomCenter).then(if (full) Modifier.navigationBarsPadding().padding(bottom = Space.lg) else Modifier.padding(bottom = covered + Space.s12))) { message = null }
        }
        options?.let { TrackOptionsSheet(it, { options = null }) }
        if (output) OutputSheet({ output = false })
        if (speed) SpeedSheet({ speed = false })
        if (timer) TimerSheet({ timer = false })
    }
}

private fun NavHostController.toHome() { navigate(Route.Home) { popUpTo(graph.id) { inclusive = true } }; graph.setStartDestination<Route.Home>() }

/** Each tab keeps its own back stack. */
private fun NavHostController.openTab(t: Tab) = navigate(t.route) { popUpTo<Route.Home> { saveState = true }; launchSingleTop = true; restoreState = true }
private fun NavHostController.popToTab(t: Tab) { if (!popBackStack(t.route, false)) openTab(t) }

private fun NavGraphBuilder.graph(controller: NavHostController, nav: Navigator, onSpeed: () -> Unit, onTimer: () -> Unit) {
    composable<Route.Splash> { SplashScreen({ welcome -> if (welcome) controller.navigate(Route.Welcome) { popUpTo(Route.Splash) { inclusive = true } } else controller.toHome() }) }
    composable<Route.Welcome> { WelcomeScreen({ controller.toHome() }) }
    composable<Route.Home> { HomeScreen() }
    composable<Route.Search> { SearchLandingScreen() }
    composable<Route.SearchQuery> { SearchScreen(it.toRoute<Route.SearchQuery>().initial) }
    composable<Route.BrowseAll> { BrowseAllScreen() }
    composable<Route.Category> { CategoryScreen(it.toRoute<Route.Category>().id) }
    composable<Route.Series> { SeriesScreen(it.toRoute<Route.Series>().id) }
    composable<Route.Artist> { ArtistScreen(it.toRoute<Route.Artist>().id) }
    composable<Route.Related> { RelatedScreen(it.toRoute<Route.Related>().trackId) }
    val rise: EnterTransition = slideInVertically(tween(260, easing = sheetEasing)) { it }
    val sink: ExitTransition = slideOutVertically(tween(260, easing = sheetEasing)) { it }
    composable<Route.NowPlaying>(enterTransition = { rise }, popExitTransition = { sink }) { NowPlayingScreen(onSpeed = onSpeed, onTimer = onTimer) }
    composable<Route.Queue>(enterTransition = { rise }, popExitTransition = { sink }) { QueueScreen() }
    composable<Route.Transcript>(enterTransition = { rise }, popExitTransition = { sink }) { TranscriptScreen(onSpeed = onSpeed) }
    composable<Route.Video> { VideoScreen(it.toRoute<Route.Video>().id) }
    composable<Route.Channel> { ChannelScreen(it.toRoute<Route.Channel>().id) }
    composable<Route.VideoPlaylist> { it.toRoute<Route.VideoPlaylist>().let { r -> VideoPlaylistScreen(r.id, r.title) } }
    composable<Route.Videos> { VideosScreen(it.toRoute<Route.Videos>()) }
    composable<Route.SavedVideos> { SavedVideosScreen() }
    composable<Route.Library> { LibraryScreen() }
    composable<Route.Liked> { LikedScreen() }
    composable<Route.History> { HistoryScreen() }
    composable<Route.Playlist> { it.toRoute<Route.Playlist>().let { r -> PlaylistScreen(r.id, r.justCreated) } }
    composable<Route.CreatePlaylist> { CreatePlaylistScreen(it.toRoute<Route.CreatePlaylist>().trackId, { id -> controller.navigate(Route.Playlist(id, true)) { popUpTo<Route.CreatePlaylist> { inclusive = true } } }) }
    composable<Route.AddToPlaylist> { AddToPlaylistScreen(it.toRoute<Route.AddToPlaylist>().trackId) }
    composable<Route.EditPlaylist> { EditPlaylistScreen(it.toRoute<Route.EditPlaylist>().id) }
    composable<Route.Downloads> { DownloadsScreen() }
    composable<Route.ActiveDownloads> { ActiveDownloadsScreen() }
    composable<Route.Settings> { SettingsScreen(DeveloperTools.available) }
    composable<Route.Appearance> { AppearanceScreen() }
    composable<Route.PlaybackSettings> { PlaybackSettingsScreen(onSpeed) }
    composable<Route.Equalizer> { EqualizerScreen() }
    composable<Route.Sources> { val context = androidx.compose.ui.platform.LocalContext.current; SourcesScreen({ clearPlayerData(context) }) }
    composable<Route.Storage> { StorageScreen() }
    composable<Route.Privacy> { val context = androidx.compose.ui.platform.LocalContext.current; PrivacyScreen({ clearPlayerData(context) }) }
    composable<Route.Artists> { ArtistsScreen() }
    composable<Route.About> { AboutScreen(BuildConfig.VERSION_NAME) }
    composable<Route.Licenses> { LicensesScreen() }
    composable<Route.Terms> { TermsScreen() }
    composable<Route.Developer> { DeveloperTools.Screen() }
    composable<Route.Diagnostics> { DiagnosticsScreen() }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val c = Sonivo.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
        Tab.entries.forEach { t ->
            val on = t == selected
            Column(Modifier.weight(1f).heightIn(min = 64.dp).selectable(on, role = Role.Tab) { onSelect(t) }, horizontalAlignment = Alignment.CenterHorizontally) {
                // The bar of the logo marks where you are.
                Box(Modifier.size(28.dp, 3.dp).background(if (on) c.primary else androidx.compose.ui.graphics.Color.Transparent)); Spacer(Modifier.height(8.dp))
                SIcon(if (on) when (t) { Tab.HOME -> R.drawable.ic_home_fill; Tab.SEARCH -> R.drawable.ic_search_fill; Tab.LIBRARY -> R.drawable.ic_library_music_fill } else t.icon, null, size = Sizing.iconLarge, tint = if (on) c.textPrimary else c.textSecondary)
                SText(stringResource(t.label), Modifier.padding(top = Space.xs, bottom = Space.xs), Type.label, if (on) c.textPrimary else c.textSecondary, if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Toast(message: Message?, modifier: Modifier, onDone: () -> Unit) {
    var shown by remember { mutableStateOf(message) }
    if (message != null) shown = message
    LaunchedEffect(message) { if (message != null) { delay(if (message.action != null) 5_000 else 3_000); onDone() } }
    AnimatedVisibility(message != null, modifier.padding(horizontal = Space.page).widthIn(max = 560.dp), fadeIn(tween(100)), fadeOut(tween(100))) {
        val m = shown ?: return@AnimatedVisibility
        val c = Sonivo.colors
        Row(Modifier.fillMaxWidth().clip(ControlShape).background(c.selected).padding(start = Space.md, end = Space.sm).heightIn(min = Sizing.field).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.s12), Alignment.CenterVertically) {
            SText(m.text, Modifier.weight(1f), Type.label, weight = FontWeight.SemiBold, maxLines = 2)
            if (m.action != null) TextAction(m.action, { m.onAction(); onDone() }, color = c.primary)
        }
    }
}
