package com.sonivo.audio

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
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

    /** When a page was last left, by a button or a finger. */
    val leftAt = remember { LongArray(1) }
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
            /** A double tap on "Save" or the arrow leaves one page, not two. */
            override fun back() { val now = android.os.SystemClock.uptimeMillis(); if (now - leftAt[0] < 300) return; leftAt[0] = now; last = null; if (!controller.popBackStack()) controller.navigate(Route.Home) }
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
        // Every page keeps its own room for the bars, so nothing jumps while one page turns into another.
        var mini by remember { mutableIntStateOf(0) }; var tabs by remember { mutableIntStateOf(0) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val edge = WindowInsets.navigationBars.getBottom(density)
        val room = with(density) { Room((mini + tabs + edge).toDp(), (mini + edge).toDp()) }
        val covered = if (full) 0.dp else if (has(settingsPages)) room.withoutTabs else room.withTabs
        Box(Modifier.fillMaxSize().background(c.background)) {
            // Below the pages: those over the whole screen slide across it. While one covers it, nobody can touch or hear it.
            if (!has(listOf(Route.Splash::class, Route.Welcome::class))) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(c.deepBg).navigationBarsPadding().then(if (full) Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false } else Modifier)) {
                Box(Modifier.onSizeChanged { mini = it.height }) { MiniPlayer() }
                // Under a page over the whole screen, the bars already belong to the one behind it.
                val shown = if (full) controller.previousBackStackEntry else entry
                AnimatedVisibility(shown?.destination?.let { d -> settingsPages.none { d.hasRoute(it) } } ?: true, enter = expandVertically(tween(200)), exit = shrinkVertically(tween(200))) { Box(Modifier.onSizeChanged { tabs = it.height }) { BottomBar(tab) { t -> if (t == tab) controller.popToTab(t) else { tab = t; controller.openTab(t) } } } }
            }
            CompositionLocalProvider(LocalRoom provides room, LocalPageDrag provides rememberPageDrag(controller, leftAt)) {
                NavHost(controller, Route.Splash, enterTransition = { if (quiet()) fadeIn(tween(180)) else slideInHorizontally(tween(260, easing = sheetEasing)) { it / 6 } + fadeIn(tween(180)) },
                    exitTransition = { if (targetState.over()) ExitTransition.KeepUntilTransitionsFinished else fadeOut(tween(180)) },
                    popEnterTransition = { if (initialState.over()) EnterTransition.None else if (quiet()) fadeIn(tween(180)) else slideInHorizontally(tween(260, easing = sheetEasing)) { -it / 12 } + fadeIn(tween(180)) },
                    popExitTransition = { if (quiet()) fadeOut(tween(180)) else scaleOut(tween(260, easing = sheetEasing), .9f) + slideOutHorizontally(tween(260, easing = sheetEasing)) { it / 5 } + fadeOut(tween(260)) },
                    // While a finger leads: the page behind is there from the start. The player follows down, other pages give way to the side the finger comes from.
                    predictivePopEnterTransition = { EnterTransition.None },
                    predictivePopExitTransition = { side -> if (initialState.over()) slideOutVertically(tween(260, easing = LinearEasing)) { it } else slideOutHorizontally(tween(260, easing = LinearEasing)) { if (side == NavigationEvent.EDGE_RIGHT) -it else it } }) {
                    graph(controller, navigator, { speed = true }, { timer = true })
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

/** What the player bar and the tabs cover at the bottom. */
private class Room(val withTabs: androidx.compose.ui.unit.Dp, val withoutTabs: androidx.compose.ui.unit.Dp)
private val LocalRoom = staticCompositionLocalOf { Room(0.dp, 0.dp) }

/** Pages that rise over the others. */
private val overlays = listOf(Route.NowPlaying::class, Route.Queue::class, Route.Transcript::class)
private fun NavBackStackEntry.over() = overlays.any { destination.hasRoute(it) }
/** From one tab to another, and after the start, nothing has a direction. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.quiet() = listOf(initialState, targetState).let { l -> l.all { e -> Tab.entries.any { e.destination.hasRoute(it.route::class) } } || l.any { it.destination.hasRoute(Route.Splash::class) || it.destination.hasRoute(Route.Welcome::class) } }

private inline fun <reified R : Route> NavGraphBuilder.page(noinline enter: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = null, noinline popExit: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = null, noinline content: @Composable (NavBackStackEntry) -> Unit) =
    composable<R>(enterTransition = enter, popExitTransition = popExit) { e -> Frame(R::class) { content(e) } }

@Composable
private fun Frame(route: kotlin.reflect.KClass<out Route>, content: @Composable () -> Unit) {
    val bottom = when (route) { in fullScreen -> 0.dp; in settingsPages -> LocalRoom.current.withoutTabs; else -> LocalRoom.current.withTabs }
    // The keyboard covers the bars, so pages only make room for the part of it that reaches further up.
    // Pages over the whole screen also keep touches from what lies below them.
    Box(Modifier.fillMaxSize().padding(bottom = bottom).background(Sonivo.colors.background).then(if (route in fullScreen) Modifier.pointerInput(Unit) { } else Modifier).then(if (route in edgeToEdge) Modifier else Modifier.statusBarsPadding()).then(if (route in fullScreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))).consumeWindowInsets(PaddingValues(bottom = bottom))) { content() }
}

/** A finger on the player speaks the same language as Android's back gesture: the page follows, and the one behind it is already there. */
@Composable
private fun rememberPageDrag(controller: NavHostController, leftAt: LongArray): PageDrag? {
    val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher ?: return null
    val input = remember(dispatcher) { DirectNavigationEventInput() }
    DisposableEffect(dispatcher) { dispatcher.addInput(input); onDispose { dispatcher.removeInput(input) } }
    return remember(input) { object : PageDrag {
        override fun start(): Boolean {
            // A player that is already on its way out can't be pulled again; and a video must not start underneath it.
            val below = controller.previousBackStackEntry
            if (controller.currentBackStackEntry?.over() != true || below == null || below.destination.hasRoute(Route.Video::class) || android.os.SystemClock.uptimeMillis() - leftAt[0] < 300) return false
            input.backStarted(NavigationEvent(NavigationEvent.EDGE_NONE, 0f)); return true
        }
        override fun move(part: Float) = input.backProgressed(NavigationEvent(NavigationEvent.EDGE_NONE, part.coerceIn(0f, 1f)))
        override fun cancel() = input.backCancelled()
        override fun finish() { leftAt[0] = android.os.SystemClock.uptimeMillis(); input.backCompleted() }
    } }
}
private fun NavHostController.toHome() { navigate(Route.Home) { popUpTo(graph.id) { inclusive = true } }; graph.setStartDestination<Route.Home>() }

/** Each tab keeps its own back stack. */
private fun NavHostController.openTab(t: Tab) = navigate(t.route) { popUpTo<Route.Home> { saveState = true }; launchSingleTop = true; restoreState = true }
private fun NavHostController.popToTab(t: Tab) { if (!popBackStack(t.route, false)) openTab(t) }

private fun NavGraphBuilder.graph(controller: NavHostController, nav: Navigator, onSpeed: () -> Unit, onTimer: () -> Unit) {
    page<Route.Splash> { SplashScreen({ welcome -> if (welcome) controller.navigate(Route.Welcome) { popUpTo(Route.Splash) { inclusive = true } } else controller.toHome() }) }
    page<Route.Welcome> { WelcomeScreen({ controller.toHome() }) }
    page<Route.Home> { HomeScreen() }
    page<Route.Search> { SearchLandingScreen() }
    page<Route.SearchQuery> { SearchScreen(it.toRoute<Route.SearchQuery>().initial) }
    page<Route.BrowseAll> { BrowseAllScreen() }
    page<Route.Category> { CategoryScreen(it.toRoute<Route.Category>().id) }
    page<Route.Series> { SeriesScreen(it.toRoute<Route.Series>().id) }
    page<Route.Artist> { ArtistScreen(it.toRoute<Route.Artist>().id) }
    page<Route.Related> { RelatedScreen(it.toRoute<Route.Related>().trackId) }
    val rise: EnterTransition = slideInVertically(tween(260, easing = sheetEasing)) { it }
    val sink: ExitTransition = slideOutVertically(tween(260, easing = sheetEasing)) { it }
    page<Route.NowPlaying>({ rise }, { sink }) { NowPlayingScreen(onSpeed = onSpeed, onTimer = onTimer) }
    page<Route.Queue>({ rise }, { sink }) { QueueScreen() }
    page<Route.Transcript>({ rise }, { sink }) { TranscriptScreen(onSpeed = onSpeed) }
    page<Route.Video> { VideoScreen(it.toRoute<Route.Video>().id) }
    page<Route.Channel> { ChannelScreen(it.toRoute<Route.Channel>().id) }
    page<Route.VideoPlaylist> { it.toRoute<Route.VideoPlaylist>().let { r -> VideoPlaylistScreen(r.id, r.title) } }
    page<Route.Videos> { VideosScreen(it.toRoute<Route.Videos>()) }
    page<Route.SavedVideos> { SavedVideosScreen() }
    page<Route.Library> { LibraryScreen() }
    page<Route.Liked> { LikedScreen() }
    page<Route.History> { HistoryScreen() }
    page<Route.Playlist> { it.toRoute<Route.Playlist>().let { r -> PlaylistScreen(r.id, r.justCreated) } }
    page<Route.CreatePlaylist> { CreatePlaylistScreen(it.toRoute<Route.CreatePlaylist>().trackId, { id -> controller.navigate(Route.Playlist(id, true)) { popUpTo<Route.CreatePlaylist> { inclusive = true } } }) }
    page<Route.AddToPlaylist> { AddToPlaylistScreen(it.toRoute<Route.AddToPlaylist>().trackId) }
    page<Route.EditPlaylist> { EditPlaylistScreen(it.toRoute<Route.EditPlaylist>().id) }
    page<Route.Downloads> { DownloadsScreen() }
    page<Route.ActiveDownloads> { ActiveDownloadsScreen() }
    page<Route.Settings> { SettingsScreen(DeveloperTools.available) }
    page<Route.Appearance> { AppearanceScreen() }
    page<Route.PlaybackSettings> { PlaybackSettingsScreen(onSpeed) }
    page<Route.Equalizer> { EqualizerScreen() }
    page<Route.Sources> { val context = androidx.compose.ui.platform.LocalContext.current; SourcesScreen({ clearPlayerData(context) }) }
    page<Route.Storage> { StorageScreen() }
    page<Route.Privacy> { val context = androidx.compose.ui.platform.LocalContext.current; PrivacyScreen({ clearPlayerData(context) }) }
    page<Route.Artists> { ArtistsScreen() }
    page<Route.About> { AboutScreen(BuildConfig.VERSION_NAME) }
    page<Route.Licenses> { LicensesScreen() }
    page<Route.Terms> { TermsScreen() }
    page<Route.Developer> { DeveloperTools.Screen() }
    page<Route.Diagnostics> { DiagnosticsScreen() }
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
