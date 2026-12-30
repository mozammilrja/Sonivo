package com.sonivo.audio

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.sonivo.core.model.CatalogRepository
import com.sonivo.core.model.DownloadRepository
import com.sonivo.core.model.SettingsRepository
import com.sonivo.service.widget.WidgetUpdater
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class SonivoApp : Application(), Configuration.Provider {
    @Inject lateinit var workers: HiltWorkerFactory
    @Inject lateinit var widgets: WidgetUpdater
    @Inject lateinit var catalog: CatalogRepository
    @Inject lateinit var downloads: DownloadRepository
    @Inject lateinit var settings: SettingsRepository
    override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(workers).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        DeveloperTools.install()
        super.onCreate()
        widgets.start(scope)
        scope.launch { downloads.forgetMissing() }
        // The first sync belongs to the splash screen; afterwards the catalog is refreshed quietly once a day.
        scope.launch { val last = settings.settings.first().lastSyncAt; if (last > 0 && System.currentTimeMillis() - last > 24 * 3_600_000L) catalog.refresh() }
    }
}
