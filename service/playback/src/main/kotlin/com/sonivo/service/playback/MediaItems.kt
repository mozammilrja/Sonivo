package com.sonivo.service.playback

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.sonivo.core.model.*
import com.sonivo.core.ui.numbered
import com.sonivo.data.download.AudioSource

/** Converts between catalog tracks and Media3 items. The track travels in the metadata extras, so the UI needs no database lookup per item. */
object MediaItems {
    fun artworkUri(context: Context, url: String?): Uri? = when {
        url == null -> null
        url.startsWith("art:") -> Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE).authority(context.packageName).appendPath("drawable").appendPath("art_" + url.removePrefix("art:")).build()
        else -> Uri.parse(url)
    }

    fun of(context: Context, t: AudioTrack, contextTitle: String = "", mediaId: String = t.id): MediaItem = MediaItem.Builder().setMediaId(mediaId).setUri(AudioSource.uri(t.id))
        .setMimeType(when (t.streamType) { StreamType.HLS -> MimeTypes.APPLICATION_M3U8; StreamType.DASH -> MimeTypes.APPLICATION_MPD; StreamType.PROGRESSIVE -> null }).setMediaMetadata(
        MediaMetadata.Builder().setTitle(t.numbered()).setArtist(t.artistName).setAlbumTitle(t.seriesTitle).setTrackNumber(t.number).setDurationMs(t.durationMs.takeIf { it > 0 })
            .setArtworkUri(artworkUri(context, t.artworkUrl)).setIsPlayable(t.available).setIsBrowsable(false)
            .setMediaType(when (t.kind) { TrackKind.DISCOURSE -> MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE; TrackKind.RADIO -> MediaMetadata.MEDIA_TYPE_RADIO_STATION; else -> MediaMetadata.MEDIA_TYPE_MUSIC })
            .setExtras(Bundle().apply {
                putString("id", t.id); putString("seriesId", t.seriesId); putString("seriesTitle", t.seriesTitle); putInt("number", t.number); putString("title", t.title); putString("altTitle", t.altTitle)
                putString("artistId", t.artistId); putString("artistName", t.artistName); putLong("durationMs", t.durationMs); putString("artworkUrl", t.artworkUrl)
                putString("kind", t.kind.name); putString("language", t.language.name); putBoolean("available", t.available); putString("context", contextTitle)
                putString("provider", t.providerId); putString("licence", t.rights.licence); putString("licenceUrl", t.rights.licenceUrl); putString("attribution", t.rights.attribution); putString("stream", t.streamType.name); putBoolean("downloadable", t.downloadable); putLong("publishedAt", t.publishedAt)
            }).build(),
    ).build()

    fun track(item: MediaItem?): AudioTrack? {
        val b = item?.mediaMetadata?.extras ?: return null
        return AudioTrack(
            b.getString("id") ?: return null, b.getString("seriesId").orEmpty(), b.getString("seriesTitle").orEmpty(), b.getInt("number"), b.getString("title").orEmpty(), b.getString("altTitle").orEmpty(),
            b.getString("artistId").orEmpty(), b.getString("artistName").orEmpty(), b.getLong("durationMs"), b.getString("artworkUrl"),
            TrackKind.entries.firstOrNull { it.name == b.getString("kind") } ?: TrackKind.DISCOURSE, ContentLanguage.entries.firstOrNull { it.name == b.getString("language") } ?: ContentLanguage.NONE, b.getBoolean("available", true),
            b.getString("provider").orEmpty(), Rights(b.getString("licence").orEmpty(), b.getString("licenceUrl"), b.getString("attribution").orEmpty()), StreamType.entries.firstOrNull { it.name == b.getString("stream") } ?: StreamType.PROGRESSIVE, b.getBoolean("downloadable"), b.getLong("publishedAt"),
        )
    }

    fun context(item: MediaItem?): String = item?.mediaMetadata?.extras?.getString("context").orEmpty()
}
