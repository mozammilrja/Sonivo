package com.sonivo.data.di

import android.content.Context
import androidx.room.Room
import com.sonivo.core.model.*
import com.sonivo.core.network.SecureHttp
import com.sonivo.core.network.UrlPolicy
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
import javax.inject.Singleton
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient

/** The [ProviderRegistry], [VideoSource] and [UrlPolicy] are provided per build type in the app module. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun catalog(i: CatalogRepositoryImpl): CatalogRepository
    @Binds abstract fun library(i: LibraryRepositoryImpl): LibraryRepository
    @Binds abstract fun playback(i: LibraryRepositoryImpl): PlaybackRepository
    @Binds abstract fun search(i: CatalogRepositoryImpl): AudioSearchRepository
    @Binds abstract fun catalogue(i: CatalogRepositoryImpl): AudioCatalogueRepository
    @Binds abstract fun streams(i: CatalogRepositoryImpl): AudioStreamRepository
    @Binds abstract fun metadata(i: CatalogRepositoryImpl): AudioMetadataRepository
    @Binds abstract fun feeds(i: FeedStoreImpl): FeedStore
    @Binds abstract fun reports(i: SourceReportsImpl): SourceReports
    @Binds abstract fun videos(i: VideoRepositoryImpl): VideoRepository
    @Binds abstract fun home(i: VideoRepositoryImpl): HomeRepository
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
        @Provides fun videoDao(d: SonivoDatabase) = d.videos()
        @Provides fun feedDao(d: SonivoDatabase) = d.feeds()
        @Provides @Singleton fun http(policy: UrlPolicy): OkHttpClient = SecureHttp.client(policy)
        @Provides @Singleton fun providers(registry: ProviderRegistry, settings: SettingsRepository, reports: SourceReports) = ProviderManager(registry, settings.settings.map { it.providerChoices }.distinctUntilChanged(), reports = reports)
        @Provides fun reportDao(d: SonivoDatabase) = d.reports()
    }
}
