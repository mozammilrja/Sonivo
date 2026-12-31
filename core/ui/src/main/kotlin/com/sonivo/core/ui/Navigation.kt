package com.sonivo.core.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.sonivo.core.model.AudioTrack
import com.sonivo.core.model.ProviderInfo
import kotlinx.serialization.Serializable

/** Every destination of the app. Features only know these, never each other. */
sealed interface Route {
    @Serializable data object Splash : Route
    /** First start: languages and what stays on the phone. */
    @Serializable data object Welcome : Route
    @Serializable data object Home : Route
    @Serializable data object Search : Route
    @Serializable data class SearchQuery(val initial: String = "") : Route
    @Serializable data object BrowseAll : Route
    @Serializable data class Category(val id: String) : Route
    @Serializable data class Series(val id: String) : Route
    @Serializable data class Artist(val id: String) : Route
    @Serializable data class Related(val trackId: String) : Route
    @Serializable data object NowPlaying : Route
    @Serializable data object Queue : Route
    @Serializable data object Transcript : Route
    @Serializable data object Library : Route
    @Serializable data object Liked : Route
    @Serializable data object History : Route
    @Serializable data class Playlist(val id: Long, val justCreated: Boolean = false) : Route
    /** [trackId] is added to the new playlist when it isn't empty. */
    @Serializable data class CreatePlaylist(val trackId: String = "") : Route
    @Serializable data class AddToPlaylist(val trackId: String) : Route
    @Serializable data class EditPlaylist(val id: Long) : Route
    /** Plays in YouTube's own player. */
    @Serializable data class Video(val id: String) : Route
    @Serializable data class Channel(val id: String) : Route
    @Serializable data class VideoPlaylist(val id: String, val title: String) : Route
    /** A shelf of Home ([section] is its name) or a curated search. */
    @Serializable data class Videos(val title: String, val query: String = "", val section: String = "") : Route
    @Serializable data object SavedVideos : Route
    /** All artists of the catalogue and of YouTube. */
    @Serializable data object Artists : Route
    @Serializable data object Downloads : Route
    @Serializable data object ActiveDownloads : Route
    @Serializable data object Settings : Route
    @Serializable data object Appearance : Route
    @Serializable data object PlaybackSettings : Route
    @Serializable data object Equalizer : Route
    @Serializable data object Sources : Route
    @Serializable data object Storage : Route
    @Serializable data object Privacy : Route
    @Serializable data object About : Route
    @Serializable data object Licenses : Route
    @Serializable data object Terms : Route
    @Serializable data object Developer : Route
    @Serializable data object Diagnostics : Route
}

interface Navigator {
    fun go(route: Route)
    fun back()
    /** Opens the track menu sheet above the current screen. */
    fun trackOptions(track: AudioTrack)
    fun audioOutput()
    fun message(text: String, action: String? = null, onAction: () -> Unit = {})
}

/** The audio sources of this build by id, for naming where a track comes from. */
val LocalProviders = staticCompositionLocalOf<Map<String, ProviderInfo>> { emptyMap() }

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No Navigator") }
