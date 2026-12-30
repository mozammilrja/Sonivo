package com.sonivo.core.model

enum class ContentLanguage(val label: String) { HINDI("Hindi"), ENGLISH("English"), NONE("") }

enum class SeriesKind(val label: String, val itemNoun: String) {
    SERIES("Series", "Episodes"), ALBUM("Album", "Tracks"), KEERTAN("Keertans", "Tracks"), MEDITATION("Meditation", "Stages"),
    AUDIOBOOK("Audiobook", "Chapters"), PODCAST("Podcast", "Episodes"), STATION("Radio station", "Live"),
}

/** DISCOURSE covers everything spoken: talks, audiobooks and podcasts. RADIO is live and cannot be seeked. */
enum class TrackKind { DISCOURSE, MUSIC, MEDITATION, RADIO }

enum class StreamType { PROGRESSIVE, HLS, DASH }

/** What the source says about using a recording. Shown with the track, never guessed. */
data class Rights(val licence: String = "", val licenceUrl: String? = null, val attribution: String = "")

data class AudioCategory(
    val id: String,
    val title: String,
    val description: String = "",
    val colorArgb: Long = 0xFF303030,
    val artworkUrl: String? = null,
)

data class Artist(
    val id: String,
    val name: String,
    val role: String,
    val imageUrl: String? = null,
    val summary: String = "",
)

data class AudioSeries(
    val id: String,
    val title: String,
    /** The same title in the other script, so Hindi series can be found by typing Latin letters. */
    val altTitle: String = "",
    val description: String = "",
    val artistId: String,
    val artistName: String,
    val artworkUrl: String? = null,
    val kind: SeriesKind = SeriesKind.SERIES,
    val language: ContentLanguage = ContentLanguage.NONE,
    val trackCount: Int = 0,
    val durationMs: Long = 0,
    val categoryIds: List<String> = emptyList(),
    /** Original page of this series at the content source, kept for attribution. */
    val sourceUrl: String? = null,
    val providerId: String = "",
    val rights: Rights = Rights(),
)

data class AudioTrack(
    val id: String,
    val seriesId: String,
    val seriesTitle: String,
    val number: Int,
    val title: String,
    val altTitle: String = "",
    val artistId: String,
    val artistName: String,
    val durationMs: Long = 0,
    val artworkUrl: String? = null,
    val kind: TrackKind = TrackKind.DISCOURSE,
    val language: ContentLanguage = ContentLanguage.NONE,
    val available: Boolean = true,
    val providerId: String = "",
    val rights: Rights = Rights(),
    val streamType: StreamType = StreamType.PROGRESSIVE,
    /** Only true when the source permits keeping the audio on the device. */
    val downloadable: Boolean = false,
    /** Podcast episodes have a date instead of a number. */
    val publishedAt: Long = 0,
)

data class TranscriptLine(val startMs: Long, val text: String)

sealed interface StreamResult {
    /** [downloadable] is false when the provider only permits streaming. */
    data class Available(val url: String, val mimeType: String? = null, val downloadable: Boolean = false, val sizeBytes: Long? = null) : StreamResult
    data class Unavailable(val reason: String) : StreamResult
}

/** Thrown by providers for failures that are not plain network errors. */
open class CatalogException(message: String, cause: Throwable? = null) : Exception(message, cause)

object CategoryIds {
    const val HINDI = "hindi"
    const val ENGLISH = "english"
    const val MUSIC = "music"
    const val MEDITATION = "meditation"
    const val SONGS = "songs"
    const val KEERTANS = "keertans"
    const val PODCASTS = "podcasts"
    const val RADIO = "radio"
}
