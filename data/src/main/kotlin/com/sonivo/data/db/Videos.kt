package com.sonivo.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.sonivo.core.model.Video
import com.sonivo.core.model.VideoChannel
import kotlinx.coroutines.flow.Flow

// Added in schema 4. Everything from YouTube carries the time it was fetched, because it may be kept for 30 days at most.
@Entity(tableName = "video")
data class VideoEntity(
    @PrimaryKey val id: String, val title: String, val channelId: String, val channelTitle: String, val thumbnailUrl: String?, val durationMs: Long, val publishedAt: Long, val live: Boolean, val music: Boolean, val language: String,
    val embeddable: Boolean, val madeForKids: Boolean, val ageRestricted: Boolean, val allowedIn: String?, val blockedIn: String, @ColumnInfo(index = true) val fetchedAt: Long,
)
@Entity(tableName = "video_channel") data class VideoChannelEntity(@PrimaryKey val id: String, val title: String, val thumbnailUrl: String?, val description: String, val uploads: String, val fetchedAt: Long)
/** An answer that was a list. [ids] are video or channel ids, separated by commas. */
@Entity(tableName = "video_page") data class VideoPageEntity(@PrimaryKey val key: String, val ids: String, val next: String?, val fetchedAt: Long)
/** The listener's own choice, so it has no expiry; only the id is kept. */
@Entity(tableName = "saved_video") data class SavedVideoEntity(@PrimaryKey val videoId: String, val savedAt: Long)

data class SavedVideoRow(val videoId: String, @Embedded val video: VideoEntity?)

fun Video.toEntity(now: Long) = VideoEntity(id, title, channelId, channelTitle, thumbnailUrl, durationMs, publishedAt, live, music, language, embeddable, madeForKids, ageRestricted, allowedIn?.joinToString(","), blockedIn.joinToString(","), now)
fun VideoEntity.toModel() = Video(id, title, channelId, channelTitle, thumbnailUrl, durationMs, publishedAt, live, music, language, embeddable, madeForKids, ageRestricted, allowedIn?.codes(), blockedIn.codes())
private fun String.codes() = split(',').filter { it.isNotEmpty() }.toSet()
fun VideoChannel.toEntity(now: Long) = VideoChannelEntity(id, title, thumbnailUrl, description, uploads, now)
fun VideoChannelEntity.toModel() = VideoChannel(id, title, thumbnailUrl, description, uploads)

@Dao
abstract class VideoDao {
    @Query("SELECT * FROM video WHERE id IN (:ids)") abstract suspend fun videos(ids: List<String>): List<VideoEntity>
    @Query("SELECT * FROM video_channel WHERE id IN (:ids)") abstract suspend fun channels(ids: List<String>): List<VideoChannelEntity>
    @Query("SELECT * FROM video_page WHERE `key` = :key") abstract suspend fun page(key: String): VideoPageEntity?
    @Upsert abstract suspend fun putVideos(items: List<VideoEntity>)
    @Upsert abstract suspend fun putChannels(items: List<VideoChannelEntity>)
    @Upsert abstract suspend fun putPage(item: VideoPageEntity)
    @Transaction open suspend fun store(first: Boolean, page: VideoPageEntity, videos: List<VideoEntity>) {
        // Following pages belong to the old first page; joined to a new one they would leave gaps.
        if (first) dropFollowing(page.key + "\n")
        putVideos(videos); putPage(page)
    }
    @Query("DELETE FROM video_page WHERE substr(`key`, 1, length(:start)) = :start") protected abstract suspend fun dropFollowing(start: String)
    @Transaction open suspend fun storeChannels(page: VideoPageEntity, channels: List<VideoChannelEntity>) { putChannels(channels); putPage(page) }

    @Query("SELECT s.videoId, v.* FROM saved_video s LEFT JOIN video v ON v.id = s.videoId ORDER BY s.savedAt DESC") abstract fun saved(): Flow<List<SavedVideoRow>>
    @Query("SELECT EXISTS(SELECT 1 FROM saved_video WHERE videoId = :id)") abstract fun isSaved(id: String): Flow<Boolean>
    @Query("SELECT s.videoId FROM saved_video s LEFT JOIN video v ON v.id = s.videoId WHERE v.id IS NULL OR v.fetchedAt < :before") abstract suspend fun savedOlderThan(before: Long): List<String>
    @Query("SELECT * FROM saved_video WHERE videoId = :id") abstract suspend fun savedVideo(id: String): SavedVideoEntity?
    @Upsert abstract suspend fun save(e: SavedVideoEntity)
    @Query("DELETE FROM saved_video WHERE videoId = :id") abstract suspend fun unsave(id: String)
    @Query("DELETE FROM saved_video") abstract suspend fun unsaveAll()

    /** Also removes entries from the future, which appear after the clock was wrong. */
    @Query("DELETE FROM video WHERE fetchedAt < :before OR fetchedAt > :now") protected abstract suspend fun dropVideos(before: Long, now: Long)
    @Query("DELETE FROM video_channel WHERE fetchedAt < :before OR fetchedAt > :now") protected abstract suspend fun dropChannels(before: Long, now: Long)
    @Query("DELETE FROM video_page WHERE fetchedAt < :before OR fetchedAt > :now") protected abstract suspend fun dropPages(before: Long, now: Long)
    @Transaction open suspend fun drop(before: Long, now: Long) { dropVideos(before, now); dropChannels(before, now); dropPages(before, now) }
}
