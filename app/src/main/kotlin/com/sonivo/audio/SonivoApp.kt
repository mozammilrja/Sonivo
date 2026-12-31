package com.sonivo.audio

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.sonivo.core.model.CatalogRepository
import com.sonivo.core.model.DownloadRepository
import com.sonivo.core.model.SettingsRepository
import com.sonivo.service.widget.WidgetUpdater
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class SonivoApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {
    @Inject lateinit var http: OkHttpClient
    /** Covers go through the same checks as everything else. */
    override fun newImageLoader(context: Context) = ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory({ com.sonivo.core.network.SecureHttp.imageClient(http) })) }.build()
    @Inject lateinit var workers: HiltWorkerFactory
    @Inject lateinit var widgets: WidgetUpdater
    @Inject lateinit var catalog: CatalogRepository
    @Inject lateinit var downloads: DownloadRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var videos: com.sonivo.core.model.VideoRepository
    override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(workers).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        DeveloperTools.install()
        super.onCreate()
        widgets.start(scope)
        // Version 1.0 kept a stream cache here.
        scope.launch(Dispatchers.IO) { java.io.File(cacheDir, "stream").deleteRecursively() }
        scope.launch { downloads.forgetMissing() }
        scope.launch { videos.tidy(); if (videos.access.first() != com.sonivo.core.model.VideoAccess.MISSING) com.sonivo.data.repo.VideoCleanup.schedule(this@SonivoApp) }
        // The first sync belongs to the splash screen; afterwards the catalog is refreshed quietly once a day.
        scope.launch { catalog.tidy(); val last = settings.settings.first().lastSyncAt; if (last > 0 && System.currentTimeMillis() - last !in 0..24 * 3_600_000L) catalog.refresh() }
    }
}
