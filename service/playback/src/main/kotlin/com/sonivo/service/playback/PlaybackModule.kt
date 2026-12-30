package com.sonivo.service.playback

import com.sonivo.core.model.PlayerController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule { @Binds abstract fun controller(i: PlayerControllerImpl): PlayerController }
