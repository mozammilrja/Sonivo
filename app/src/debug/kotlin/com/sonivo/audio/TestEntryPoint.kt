package com.sonivo.audio

import com.sonivo.core.model.*
import com.sonivo.data.db.SonivoDatabase
import com.sonivo.data.download.AudioSource
import com.sonivo.service.playback.PlaybackBridge
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Gives the device tests the app's real singletons. Hilt only knows entry points compiled into the app, hence the debug source set. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TestEntryPoint {
    fun player(): PlayerController; fun bridge(): PlaybackBridge; fun library(): LibraryRepository; fun playlists(): PlaylistRepository
    fun downloads(): DownloadRepository; fun catalog(): CatalogRepository; fun settings(): SettingsRepository; fun provider(): SampleProvider; fun audio(): AudioSource; fun db(): SonivoDatabase
    fun videoSource(): TestableVideos
    fun videos(): com.sonivo.core.model.VideoRepository
}
