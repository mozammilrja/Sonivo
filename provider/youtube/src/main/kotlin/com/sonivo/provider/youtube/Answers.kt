package com.sonivo.provider.youtube

import com.sonivo.core.model.*
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// The parts of the YouTube Data API v3 answers that Sonivo reads. Everything is optional: the API leaves out what a video doesn't have.
@Serializable internal data class Answer(val items: List<Item> = emptyList(), val nextPageToken: String? = null)
@Serializable internal data class Item(val id: JsonElement? = null, val snippet: Snippet? = null, val contentDetails: Details? = null, val status: Status? = null)
@Serializable internal data class Snippet(
    val title: String = "", val description: String = "", val channelId: String = "", val channelTitle: String = "", val publishedAt: String = "", val thumbnails: Map<String, Thumbnail> = emptyMap(),
    val categoryId: String = "", val liveBroadcastContent: String = "none", val defaultAudioLanguage: String = "", val resourceId: Resource? = null,
)
@Serializable internal data class Thumbnail(val url: String = "")
@Serializable internal data class Resource(val videoId: String = "")
@Serializable internal data class Details(val duration: String = "", val videoId: String = "", val itemCount: Int = 0, val regionRestriction: Regions? = null, val contentRating: Rating? = null, val relatedPlaylists: Related? = null)
@Serializable internal data class Regions(val allowed: List<String>? = null, val blocked: List<String>? = null)
@Serializable internal data class Rating(val ytRating: String = "")
@Serializable internal data class Related(val uploads: String = "")
@Serializable internal data class Status(val embeddable: Boolean = true, val privacyStatus: String = "public", val uploadStatus: String = "processed", val madeForKids: Boolean = false)

@Serializable internal data class ErrorAnswer(val error: ApiError? = null)
@Serializable internal data class ApiError(val code: Int = 0, val status: String = "", val errors: List<Reason> = emptyList(), val details: List<Reason> = emptyList())
@Serializable internal data class Reason(val reason: String = "")

internal val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** Search results wrap their id in an object, all other lists don't. */
internal val Item.plainId get() = (id as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun Item.found(type: String) = (id as? kotlinx.serialization.json.JsonObject)?.get(type + "Id")?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

private val sizes = listOf("medium", "high", "standard", "default")
internal fun Snippet.picture() = sizes.firstNotNullOfOrNull { thumbnails[it]?.url?.takeIf { u -> u.startsWith("https://") } }

internal fun millis(iso: String): Long = try { Instant.parse(iso).toEpochMilli() } catch (_: DateTimeParseException) { 0 }
internal fun length(iso: String): Long = try { if (iso.isEmpty()) 0 else Duration.parse(iso).toMillis() } catch (_: DateTimeParseException) { 0 }

/** Null for videos that are private, deleted or still being processed. */
internal fun Item.toVideo(): Video? {
    val s = snippet ?: return null
    val st = status ?: Status()
    if (plainId.isEmpty() || st.privacyStatus == "private" || st.uploadStatus !in setOf("processed", "uploaded")) return null
    return Video(
        plainId, s.title.trim(), s.channelId, s.channelTitle, s.picture(), length(contentDetails?.duration.orEmpty()), millis(s.publishedAt), live = s.liveBroadcastContent != "none", music = s.categoryId == MUSIC,
        language = s.defaultAudioLanguage, embeddable = st.embeddable, madeForKids = st.madeForKids, ageRestricted = contentDetails?.contentRating?.ytRating == "ytAgeRestricted",
        allowedIn = contentDetails?.regionRestriction?.allowed?.toSet(), blockedIn = contentDetails?.regionRestriction?.blocked.orEmpty().toSet(),
    )
}
internal fun Item.toChannel(): VideoChannel? = snippet?.let { VideoChannel(plainId, it.title, it.picture(), it.description, contentDetails?.relatedPlaylists?.uploads.orEmpty()) }?.takeIf { it.id.isNotEmpty() }
internal fun Item.toPlaylist(): VideoPlaylist? = snippet?.let { VideoPlaylist(plainId, it.title, it.channelTitle, it.picture(), contentDetails?.itemCount ?: 0) }?.takeIf { it.id.isNotEmpty() && it.size > 0 }

/** YouTube's category "Music". */
internal const val MUSIC = "10"
