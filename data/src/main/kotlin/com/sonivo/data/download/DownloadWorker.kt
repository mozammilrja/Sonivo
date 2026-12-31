package com.sonivo.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.sonivo.core.model.CatalogRepository
import com.sonivo.data.R
import com.sonivo.data.db.DownloadDao
import com.sonivo.data.db.DownloadEntity
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

@Singleton
class WorkDownloadScheduler @Inject constructor(@param:ApplicationContext private val context: Context) : DownloadScheduler {
    override fun schedule() {
        val work = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
        // Appending closes the gap where a worker has just found the queue empty while a new track is added.
        WorkManager.getInstance(context).enqueueUniqueWork("downloads", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }
}

@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters,
    private val dao: DownloadDao, private val files: DownloadFiles, private val catalog: CatalogRepository, private val source: AudioSource,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (dao.next() == null) return Result.success()
        foreground(getForegroundInfo())
        DownloadRunner(dao, files, catalog::stream, source.direct).run { foreground(info(catalog.track(it.trackId)?.title ?: applicationContext.getString(R.string.downloads_channel), it)) }
        return Result.success()
    }

    /** Android may refuse a foreground start from the background; the work then simply runs without the notification. */
    private suspend fun foreground(info: ForegroundInfo) = try { setForeground(info) } catch (e: CancellationException) { throw e } catch (_: IllegalStateException) { }

    override suspend fun getForegroundInfo() = info(applicationContext.getString(R.string.downloads_preparing), null)

    private fun info(title: String, item: DownloadEntity?): ForegroundInfo {
        applicationContext.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, applicationContext.getString(R.string.downloads_channel), NotificationManager.IMPORTANCE_LOW))
        val open = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)
            ?.let { android.app.PendingIntent.getActivity(applicationContext, 0, it, android.app.PendingIntent.FLAG_IMMUTABLE) }
        val percent = item?.takeIf { it.bytesTotal > 0 }?.let { (it.bytesDone * 100 / it.bytesTotal).toInt() }
        val n = NotificationCompat.Builder(applicationContext, CHANNEL).setSmallIcon(R.drawable.ic_stat_download).setContentTitle(title)
            .setContentText(applicationContext.getString(R.string.downloads_running)).setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(ID, n)
    }

    private companion object { const val CHANNEL = "downloads"; const val ID = 2001 }
}
