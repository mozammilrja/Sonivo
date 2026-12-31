package com.sonivo.core.model

import kotlinx.coroutines.flow.Flow

/**
 * A video on YouTube. Deliberately unrelated to [AudioTrack]: it only plays in YouTube's own visible player and must never reach the
 * audio player, the queue, downloads or audio playlists.
 */
data class Video(
    val id: String,
    val title: String,
    val channelId: String,
    val channelTitle: String,
    val thumbnailUrl: String? = null,
    /** 0 for live streams and when unknown. */
    val durationMs: Long = 0,
    val publishedAt: Long = 0,
    val live: Boolean = false,
    val music: Boolean = true,
    /** BCP 47 code of the spoken or sung language, when the uploader stated it. */
    val language: String = "",
    val embeddable: Boolean = true,
    val madeForKids: Boolean = false,
    val ageRestricted: Boolean = false,
    /** Countries the owner limited it to; null without such a limit. */
    val allowedIn: Set<String>? = null,
    val blockedIn: Set<String> = emptySet(),
) {
    fun obstacle(region: String): VideoObstacle? = when {
        !embeddable -> VideoObstacle.EMBEDDING_OFF
        ageRestricted -> VideoObstacle.AGE_RESTRICTED
        region.isNotEmpty() && (region in blockedIn || allowedIn?.contains(region) == false) -> VideoObstacle.REGION
        else -> null
    }
}

enum class VideoObstacle(val title: String, val message: String) {
    EMBEDDING_OFF("Only on YouTube", "The owner doesn't allow this video in other apps."),
    AGE_RESTRICTED("Age-restricted", "YouTube only plays this video in its own app, after checking your age."),
    REGION("Not in your country", "The owner hasn't released this video in your country."),
}

data class VideoChannel(val id: String, val title: String, val thumbnailUrl: String? = null, val description: String = "", /** The playlist with everything the channel uploaded. */ val uploads: String = "")
data class VideoPlaylist(val id: String, val title: String, val channelTitle: String, val thumbnailUrl: String? = null, val size: Int = 0)

/** [next] asks for the following page. [stale] means that newer data couldn't be had, because of [problem]. */
data class VideoPage(val videos: List<Video> = emptyList(), val next: String? = null, val stale: Boolean = false, val problem: VideoProblem? = null)

enum class VideoProblem(val message: String) {
    NOT_CONFIGURED("YouTube isn't set up in this version of Sonivo."),
    KEY_REJECTED("YouTube doesn't accept this version of Sonivo at the moment."),
    QUOTA("Sonivo's daily limit at YouTube is used up. It starts again at midnight Pacific Time."),
    BUSY("YouTube is busy. Please try again in a moment."),
    NETWORK("YouTube couldn't be reached. Check your connection."),
    NOT_FOUND("This is no longer available on YouTube."),
    UNEXPECTED("YouTube sent an unexpected answer."),
    OFF("YouTube videos are switched off."),
}

class VideoException(val problem: VideoProblem, cause: Throwable? = null) : CatalogException(problem.message, cause)

/** The languages of Home. Adding one here and in YouTubeHomeDataSource is all it takes. */
enum class LanguageFilter(val label: String, val code: String, val audio: ContentLanguage? = null) {
    HINDI("Hindi", "hi", ContentLanguage.HINDI), PUNJABI("Punjabi", "pa"), ENGLISH("English", "en", ContentLanguage.ENGLISH), TAMIL("Tamil", "ta"), TELUGU("Telugu", "te"),
    MALAYALAM("Malayalam", "ml"), KANNADA("Kannada", "kn"), BENGALI("Bengali", "bn"), MARATHI("Marathi", "mr"), BHOJPURI("Bhojpuri", "bho"), INTERNATIONAL("International", ""),
}

/** The video shelves of Home, in their order. */
enum class HomeSectionType(val title: String, val language: LanguageFilter? = null) {
    POPULAR("Popular music videos in India"),
    HINDI("Hindi music", LanguageFilter.HINDI), PUNJABI("Punjabi music", LanguageFilter.PUNJABI), ENGLISH("English music", LanguageFilter.ENGLISH), TAMIL("Tamil music", LanguageFilter.TAMIL),
    TELUGU("Telugu music", LanguageFilter.TELUGU), MALAYALAM("Malayalam music", LanguageFilter.MALAYALAM), KANNADA("Kannada music", LanguageFilter.KANNADA), BENGALI("Bengali music", LanguageFilter.BENGALI),
    MARATHI("Marathi music", LanguageFilter.MARATHI), BHOJPURI("Bhojpuri music", LanguageFilter.BHOJPURI), INTERNATIONAL("International music", LanguageFilter.INTERNATIONAL),
    ARTISTS("Artists to discover"),
    PLAYLISTS("Playlists of the labels"),
    DISCOVERY("Discover music videos"),
    LATEST("Latest releases");

    companion object { fun of(l: LanguageFilter) = entries.first { it.language == l } }
}

/** One shelf with its own loading, error and paging state, so that a broken one never affects the others. */
data class HomeSection(
    val type: HomeSectionType, val videos: List<Video> = emptyList(), val channels: List<VideoChannel> = emptyList(), val playlists: List<VideoPlaylist> = emptyList(), val loading: Boolean = false,
    val problem: VideoProblem? = null, val next: String? = null, val loadingMore: Boolean = false, val stale: Boolean = false,
) {
    val isEmpty get() = videos.isEmpty() && channels.isEmpty() && playlists.isEmpty()
}

/** A ready-made search the listener can open, such as a genre. */
data class VideoTopic(val title: String, val query: String, val colorArgb: Long)

/** Where videos come from. Throws [VideoException]. */
interface VideoSource {
    val access: ProviderAccess
    val topics: List<VideoTopic>
    /** The search behind "more" of a language; null for shelves without one. */
    fun query(section: HomeSectionType): String?
    suspend fun section(type: HomeSectionType, region: String, page: String? = null): VideoPage
    suspend fun artists(): List<VideoChannel>
    suspend fun search(query: String, region: String, language: String? = null, page: String? = null): VideoPage
    suspend fun videos(ids: List<String>): List<Video>
    suspend fun channel(id: String): VideoChannel?
    suspend fun uploads(channel: VideoChannel, page: String? = null): VideoPage
    suspend fun playlists(channelId: String): List<VideoPlaylist>
    suspend fun playlist(id: String, page: String? = null): VideoPage
    /** A few playlists of the official labels. */
    suspend fun labelPlaylists(): List<VideoPlaylist>
    /** Each of these costs one of the few searches per day, so the listener has to ask for them. */
    suspend fun searchChannels(query: String): List<VideoChannel>
    suspend fun searchPlaylists(query: String): List<VideoPlaylist>
}

/** MISSING: not part of this build. ASK: the listener hasn't agreed yet, so nothing is requested. */
enum class VideoAccess { MISSING, ASK, OFF, ON }

/** The shelves of Home. */
interface HomeRepository {
    val access: Flow<VideoAccess>
    val topics: List<VideoTopic>
    suspend fun section(type: HomeSectionType, refresh: Boolean = false): Result<VideoPage>
    suspend fun more(type: HomeSectionType, page: String): Result<VideoPage>
    suspend fun artists(refresh: Boolean = false): Result<List<VideoChannel>>
    suspend fun labelPlaylists(refresh: Boolean = false): Result<List<VideoPlaylist>>
}

/** Videos, channels and lists. Everything is kept for a short time only, as YouTube's rules demand. */
interface VideoRepository : HomeRepository {
    val region: String
    fun query(section: HomeSectionType): String?
    /** The listener accepted the terms and the privacy policy. */
    suspend fun agree()
    /** Also deletes what was stored from YouTube. The ids of saved videos stay. */
    suspend fun switchOff()
    suspend fun search(query: String, page: String? = null, language: String? = null): Result<VideoPage>
    suspend fun searchChannels(query: String): Result<List<VideoChannel>>
    suspend fun searchPlaylists(query: String): Result<List<VideoPlaylist>>
    suspend fun video(id: String): Result<Video>
    suspend fun channel(id: String): Result<VideoChannel>
    suspend fun uploads(channelId: String, page: String? = null): Result<VideoPage>
    suspend fun playlists(channelId: String): Result<List<VideoPlaylist>>
    suspend fun playlist(id: String, page: String? = null): Result<VideoPage>
    /** Newest first. The video is null while its details aren't stored. */
    fun saved(): Flow<List<Pair<String, Video?>>>
    fun isSaved(id: String): Flow<Boolean>
    suspend fun setSaved(id: String, saved: Boolean)
    /** Forgets all of them, also those that [saved] keeps to itself while videos are not available. */
    suspend fun clearSaved()
    /** Fetches details of saved videos that are missing or old. */
    suspend fun refreshSaved(): Result<Unit>
    /** Deletes everything older than YouTube allows to keep. */
    suspend fun tidy()
}
