package com.sonivo.data.di

import android.content.Context
import androidx.room.Room
import com.sonivo.core.model.*
import com.sonivo.data.db.SonivoDatabase
import com.sonivo.data.download.DownloadRepositoryImpl
import com.sonivo.data.download.DownloadScheduler
import com.sonivo.data.download.WorkDownloadScheduler
import com.sonivo.data.repo.*
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import javax.inject.Singleton
import okhttp3.OkHttpClient

/** The [AudioCatalogProvider] itself is bound per build type in the app module. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun catalog(i: CatalogRepositoryImpl): CatalogRepository
    @Binds abstract fun library(i: LibraryRepositoryImpl): LibraryRepository
    @Binds abstract fun playlists(i: PlaylistRepositoryImpl): PlaylistRepository
    @Binds abstract fun downloads(i: DownloadRepositoryImpl): DownloadRepository
    @Binds abstract fun settings(i: SettingsRepositoryImpl): SettingsRepository
    @Binds abstract fun connectivity(i: ConnectivityImpl): Connectivity
    @Binds abstract fun scheduler(i: WorkDownloadScheduler): DownloadScheduler

    companion object {
        @Provides @Singleton fun database(@ApplicationContext c: Context): SonivoDatabase = Room.databaseBuilder(c, SonivoDatabase::class.java, "sonivo.db").addMigrations(*SonivoDatabase.MIGRATIONS).build()
        @Provides fun catalogDao(d: SonivoDatabase) = d.catalog()
        @Provides fun libraryDao(d: SonivoDatabase) = d.library()
        @Provides fun playlistDao(d: SonivoDatabase) = d.playlists()
        @Provides fun downloadDao(d: SonivoDatabase) = d.downloads()
        @Provides @Singleton fun http(): OkHttpClient = OkHttpClient.Builder().followSslRedirects(false) // never from HTTPS down to HTTP
            .connectTimeout(Duration.ofSeconds(15)).readTimeout(Duration.ofSeconds(20)).build()
    }
}
