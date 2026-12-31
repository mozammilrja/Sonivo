package com.sonivo.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.sonivo.core.model.*

@Entity(tableName = "category")
data class CategoryEntity(@PrimaryKey val id: String, val title: String, val description: String, val color: Long, val artworkUrl: String?, val position: Int)

@Entity(tableName = "artist")
data class ArtistEntity(@PrimaryKey val id: String, val name: String, val role: String, val imageUrl: String?, val summary: String, val searchKey: String)

@Entity(tableName = "series", indices = [Index("artistId")])
data class SeriesEntity(
    @PrimaryKey val id: String, val title: String, val altTitle: String, val description: String, val artistId: String, val artistName: String,
    val artworkUrl: String?, val kind: SeriesKind, val language: ContentLanguage, val trackCount: Int, val durationMs: Long,
    val sourceUrl: String?, val position: Int, val searchKey: String,
    @ColumnInfo(defaultValue = "") val providerId: String = "", @ColumnInfo(defaultValue = "") val licence: String = "", val licenceUrl: String? = null, @ColumnInfo(defaultValue = "") val attribution: String = "",
    /** False for series that were only found by searching or browsing, or that the listener keeps although the source dropped them. */
    @ColumnInfo(defaultValue = "1") val atHome: Boolean = true,
    @ColumnInfo(defaultValue = "0") val publishedAt: Long = 0,
)

@Entity(tableName = "series_category", primaryKeys = ["seriesId", "categoryId"], indices = [Index("categoryId")])
data class SeriesCategoryEntity(val seriesId: String, val categoryId: String, /** Place within the category, such as in a chart. */ @ColumnInfo(defaultValue = "0") val place: Int = 0)

@Entity(tableName = "track", indices = [Index("seriesId"), Index("artistId"), Index("kind")])
data class TrackEntity(
    @PrimaryKey val id: String, val seriesId: String, val seriesTitle: String, val number: Int, val title: String, val altTitle: String,
    val artistId: String, val artistName: String, val durationMs: Long, val artworkUrl: String?, val kind: TrackKind,
    val language: ContentLanguage, val available: Boolean, val searchKey: String,
    @ColumnInfo(defaultValue = "") val providerId: String = "", @ColumnInfo(defaultValue = "") val licence: String = "", val licenceUrl: String? = null, @ColumnInfo(defaultValue = "") val attribution: String = "",
    @ColumnInfo(defaultValue = "PROGRESSIVE") val streamType: StreamType = StreamType.PROGRESSIVE, @ColumnInfo(defaultValue = "0") val downloadable: Boolean = false, @ColumnInfo(defaultValue = "0") val publishedAt: Long = 0,
)

// The user's own data refers to tracks by id without a foreign key: a catalog refresh must never delete it.
@Entity(tableName = "liked") data class LikedEntity(@PrimaryKey val trackId: String, val likedAt: Long)
@Entity(tableName = "saved_series") data class SavedSeriesEntity(@PrimaryKey val seriesId: String, val savedAt: Long)
@Entity(tableName = "followed_artist") data class FollowedArtistEntity(@PrimaryKey val artistId: String, val followedAt: Long)
@Entity(tableName = "history", indices = [Index("playedAt")])
data class HistoryEntity(@PrimaryKey val trackId: String, val playedAt: Long, val positionMs: Long, val completed: Boolean)
@Entity(tableName = "recent_search") data class RecentSearchEntity(@PrimaryKey val query: String, val searchedAt: Long)

@Entity(tableName = "playlist") data class PlaylistEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val createdAt: Long)

@Entity(
    tableName = "playlist_track", primaryKeys = ["playlistId", "trackId"], indices = [Index("trackId")],
    foreignKeys = [ForeignKey(PlaylistEntity::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)],
)
data class PlaylistTrackEntity(val playlistId: Long, val trackId: String, val position: Int)

@Entity(tableName = "download")
data class DownloadEntity(
    @PrimaryKey val trackId: String, val status: DownloadStatus, val bytesDone: Long, val bytesTotal: Long, val path: String?,
    val error: DownloadError?, val queuedAt: Long, val updatedAt: Long,
)

@Entity(tableName = "queue_item") data class QueueItemEntity(@PrimaryKey val position: Int, val trackId: String)
@Entity(tableName = "queue_state")
data class QueueStateEntity(@PrimaryKey val id: Int = 0, val currentIndex: Int, val positionMs: Long, val contextTitle: String, val shuffle: Boolean, val repeat: RepeatSetting)

/** Added in schema 2: transcripts stay readable offline. */
@Entity(tableName = "transcript_line", primaryKeys = ["trackId", "startMs"])
data class TranscriptEntity(val trackId: String, val startMs: Long, val text: String)

/** Added in schema 3. */
@Entity(tableName = "podcast_feed") data class PodcastFeedEntity(@PrimaryKey val url: String, val title: String, val addedAt: Long)

/** Added in schema 5: what the diagnostics page shows about each source. */
@Entity(tableName = "source_report") data class SourceReportEntity(@PrimaryKey val providerId: String, val lastAnswerAt: Long, val lastSuccessAt: Long, val lastError: String, val lastErrorAt: Long, val titles: Int)

data class PlaylistRow(@Embedded val playlist: PlaylistEntity, val trackCount: Int, val durationMs: Long, val artworkUrl: String?)
data class HistoryRow(@Embedded val track: TrackEntity, val playedAt: Long, val positionMs: Long, val completed: Boolean)
data class DownloadRow(@Embedded val track: TrackEntity, val status: DownloadStatus, val bytesDone: Long, val bytesTotal: Long, val error: DownloadError?, val updatedAt: Long)

fun CategoryEntity.toModel() = AudioCategory(id, title, description, color, artworkUrl)
fun AudioCategory.toEntity(position: Int) = CategoryEntity(id, title, description, colorArgb, artworkUrl, position)
fun ArtistEntity.toModel() = Artist(id, name, role, imageUrl, summary)
fun Artist.toEntity() = ArtistEntity(id, name, role, imageUrl, summary, SearchText.key(name))
fun SeriesEntity.toModel() = AudioSeries(id, title, altTitle, description, artistId, artistName, artworkUrl, kind, language, trackCount, durationMs, emptyList(), sourceUrl, providerId, Rights(licence, licenceUrl, attribution), publishedAt)
fun AudioSeries.toEntity(position: Int, atHome: Boolean = true) =
    SeriesEntity(id, title, altTitle, description, artistId, artistName, artworkUrl, kind, language, trackCount, durationMs, sourceUrl, position, SearchText.key(title, altTitle, artistName), providerId, rights.licence, rights.licenceUrl, rights.attribution, atHome, publishedAt)
fun TrackEntity.toModel() = AudioTrack(id, seriesId, seriesTitle, number, title, altTitle, artistId, artistName, durationMs, artworkUrl, kind, language, available, providerId, Rights(licence, licenceUrl, attribution), streamType, downloadable, publishedAt)
fun AudioTrack.toEntity() =
    TrackEntity(id, seriesId, seriesTitle, number, title, altTitle, artistId, artistName, durationMs, artworkUrl, kind, language, available, SearchText.key(title, altTitle, seriesTitle), providerId, rights.licence, rights.licenceUrl, rights.attribution, streamType, downloadable, publishedAt)
fun PlaylistRow.toModel() = Playlist(playlist.id, playlist.name, trackCount, durationMs, artworkUrl, playlist.createdAt)
fun HistoryRow.toModel() = HistoryItem(track.toModel(), playedAt, positionMs, completed)
fun DownloadRow.toModel() = DownloadItem(track.toModel(), status, bytesDone, bytesTotal, error, updatedAt)
