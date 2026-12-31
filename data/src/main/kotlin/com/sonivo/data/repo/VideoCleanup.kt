package com.sonivo.data.repo

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sonivo.core.model.VideoRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** Deletes old answers of YouTube once a day, also when nobody opens Sonivo for weeks. It needs no network. */
@HiltWorker
class VideoCleanup @AssistedInject constructor(@Assisted context: Context, @Assisted parameters: WorkerParameters, private val videos: VideoRepository) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result { videos.tidy(); return Result.success() }

    companion object {
        fun schedule(context: Context) { WorkManager.getInstance(context).enqueueUniquePeriodicWork("video-cleanup", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<VideoCleanup>(1, TimeUnit.DAYS).build()) }
    }
}
