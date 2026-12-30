package com.sonivo.core.model

enum class ContentLanguage(val label: String) { HINDI("Hindi"), ENGLISH("English"), NONE("") }

enum class SeriesKind(val label: String, val itemNoun: String) {
    SERIES("Series", "Episodes"), ALBUM("Album", "Tracks"), KEERTAN("Keertans", "Tracks"), MEDITATION("Meditation", "Stages"),
}

enum class TrackKind { DISCOURSE, MUSIC, MEDITATION }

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
)

data class TranscriptLine(val startMs: Long, val text: String)

sealed interface StreamResult {
    /** [downloadable] is false when the provider only permits streaming. */
    data class Available(val url: String, val mimeType: String? = null, val downloadable: Boolean = false, val sizeBytes: Long? = null) : StreamResult
    data class Unavailable(val reason: String) : StreamResult
}

data class ProviderInfo(
    val id: String,
    val name: String,
    val attribution: String,
    val website: String?,
    /** True for the development provider: the UI labels its content as sample audio. */
    val isSample: Boolean,
    /** False while no authorised source is configured; the app then says so instead of offering a retry. */
    val connected: Boolean = true,
)

/** A catalog source. Everything that is specific to one source stays behind this interface. */
interface AudioCatalogProvider {
    val info: ProviderInfo
    suspend fun getCategories(): List<AudioCategory>
    suspend fun getArtists(): List<Artist>
    /** One page of all series, starting at page 0. */
    suspend fun getSeriesPage(page: Int): SeriesPage
    suspend fun getSeries(id: String): AudioSeries?
    suspend fun getTracks(seriesId: String): List<AudioTrack>
    suspend fun search(query: String): List<AudioTrack>
    suspend fun getStreamUrl(trackId: String): StreamResult
    suspend fun getTranscript(trackId: String): List<TranscriptLine> = emptyList()
}

data class SeriesPage(val items: List<AudioSeries>, val total: Int, val hasMore: Boolean)

/** Thrown by providers for failures that are not plain network errors. */
class CatalogException(message: String, cause: Throwable? = null) : Exception(message, cause)

object CategoryIds {
    const val HINDI = "hindi"
    const val ENGLISH = "english"
    const val MUSIC = "music"
    const val MEDITATION = "meditation"
    const val SONGS = "songs"
    const val KEERTANS = "keertans"
}
