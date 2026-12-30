package com.sonivo.audio

import android.Manifest
import android.app.SearchManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.sonivo.core.model.DownloadRepository
import com.sonivo.core.model.DownloadStatus
import com.sonivo.core.model.ProviderRegistry
import com.sonivo.core.model.SettingsRepository
import com.sonivo.core.model.UserSettings
import com.sonivo.core.ui.Route
import com.sonivo.core.ui.SonivoTheme
import com.sonivo.core.ui.isDark
import com.sonivo.service.playback.PlaybackService
import com.sonivo.service.playback.PlayerControllerImpl
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var registry: ProviderRegistry
    @Inject lateinit var downloads: DownloadRepository
    @Inject lateinit var player: PlayerControllerImpl
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    internal val requested = MutableStateFlow<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val state = settings.settings.map<UserSettings, UserSettings?> { it }.stateIn(lifecycleScope, SharingStarted.Eagerly, null)
        splash.setKeepOnScreenCondition { state.value == null }
        if (savedInstanceState == null) handle(intent)
        // Asked when the first track starts: that is when the notification becomes useful.
        lifecycleScope.launch { player.state.first { it.isPlaying }; askForNotifications() }
        val finished = finishedDownloads()
        val providers = registry.all.associate { it.info.id to it.info }
        setContent {
            val s by state.collectAsStateWithLifecycle()
            val current = s ?: return@setContent
            val dark = isDark(current.theme)
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(style, style); onDispose { }
            }
            SonivoTheme(current.theme) { SonivoNavigation(requested, finished, providers) }
        }
    }

    /** Speaks up once when the last running download completes, not for each of a hundred tracks. */
    private fun finishedDownloads() = flow {
        var pending = emptySet<String>()
        downloads.downloads().collect { all ->
            val open = all.filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }.map { it.track.id }.toSet()
            val done = all.filter { it.track.id in pending && it.status == DownloadStatus.COMPLETED }
            if (open.isEmpty() && done.isNotEmpty()) emit(if (done.map { it.track.seriesId }.distinct().size == 1 && all.count { it.track.seriesId == done[0].track.seriesId } > 1) done[0].track.seriesTitle else done.last().track.title)
            pending = open
        }
    }

    override fun onStart() { super.onStart(); player.connect() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) player.disconnect() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handle(intent) }

    private fun handle(intent: Intent) {
        if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false)) requested.value = Route.NowPlaying
        else if (intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) requested.value = Route.SearchQuery(intent.getStringExtra(SearchManager.QUERY).orEmpty().take(200))
    }

    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
