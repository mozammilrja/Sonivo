package com.sonivo.service.playback

import android.content.Context
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import com.sonivo.core.model.*
import com.sonivo.core.ui.R
import com.sonivo.core.ui.count
import com.sonivo.core.ui.subtitle
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** What Android Auto and other media browsers see. Tabs as in the design: Home, Hindi, English, Library. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Singleton
class BrowseTree @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val catalog: CatalogRepository, private val library: LibraryRepository, private val playlists: PlaylistRepository, private val downloads: DownloadRepository,
) {
    fun gridHints() = Bundle().apply {
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    fun root() = folder(ROOT, "Sonivo")

    private fun folder(id: String, title: String, subtitle: String? = null, art: String? = null, type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setArtworkUri(MediaItems.artworkUri(context, art)).setIsBrowsable(true).setIsPlayable(false).setMediaType(type).setExtras(gridHints()).build(),
    ).build()

    private fun AudioSeries.folder() = folder("series/$id", title, subtitle(context.resources), artworkUrl, if (kind == SeriesKind.SERIES) MediaMetadata.MEDIA_TYPE_PODCAST else MediaMetadata.MEDIA_TYPE_ALBUM)

    /** Null when the folder doesn't exist. */
    suspend fun children(id: String): List<MediaItem>? = when (id) {
        ROOT -> listOf(folder("home", text(R.string.home)), folder("hindi", text(R.string.language_hindi)), folder("english", text(R.string.language_english)), folder("library", text(R.string.library)))
        "home" -> listOf(folder("recent", text(R.string.recently_played))) + catalog.series().first().take(30).map { it.folder() }
        "hindi" -> catalog.seriesInCategory(CategoryIds.HINDI).first().map { it.folder() }
        "english" -> catalog.seriesInCategory(CategoryIds.ENGLISH).first().map { it.folder() }
        "library" -> listOf(folder("liked", text(R.string.liked)), folder("downloads", text(R.string.downloads)), folder("recent", text(R.string.history))) +
            playlists.playlists().first().map { folder("playlist/${it.id}", it.name, text(R.string.playlist, context.resources.count(R.plurals.tracks, it.trackCount)), it.artworkUrl, MediaMetadata.MEDIA_TYPE_PLAYLIST) } + library.savedSeries().first().map { it.folder() }
        else -> tracks(id)?.filter { it.available }?.map { MediaItems.of(context, it, mediaId = "$id~${it.id}") }
    }

    private suspend fun tracks(parent: String): List<AudioTrack>? = when {
        parent == "liked" -> library.liked().first()
        parent == "recent" -> library.history(50).first().map { it.track }
        parent == "downloads" -> downloads.downloads().first().filter { it.status == DownloadStatus.COMPLETED }.map { it.track }
        parent.startsWith("series/") -> parent.removePrefix("series/").let { catalog.ensureTracks(it); catalog.tracks(it).first() }
        parent.startsWith("playlist/") -> parent.removePrefix("playlist/").toLongOrNull()?.let { playlists.tracks(it).first() }
        else -> null
    }

    suspend fun item(id: String): MediaItem? = when {
        '~' in id && catalog.track(id) == null -> catalog.track(id.substringAfter('~'))?.let { MediaItems.of(context, it, mediaId = id) }
        id == ROOT -> root()
        id.startsWith("series/") -> catalog.seriesById(id.removePrefix("series/")).first()?.folder()
        else -> catalog.track(id)?.let { MediaItems.of(context, it) }
    }

    suspend fun search(query: String): List<MediaItem> = catalog.search(query, 40).getOrNull()?.let { r -> r.series.map { it.folder() } + r.tracks.filter { it.available }.map { MediaItems.of(context, it) } }.orEmpty()

    /** The playable queue for a requested item and where to start in it. */
    suspend fun resolve(item: MediaItem): Pair<List<MediaItem>, Int> {
        // Items of our own app are complete except for the address, which Media3 strips between processes.
        MediaItems.track(item)?.let { t -> if (item.mediaId == t.id) return listOf(MediaItems.of(context, t, MediaItems.context(item))) to 0 }
        val query = item.requestMetadata.searchQuery
        if (item.mediaId.isEmpty() && query != null) {
            val found = catalog.search(query, 40).getOrNull()
            val list = found?.series?.firstOrNull()?.let { tracks("series/${it.id}") } ?: found?.tracks ?: emptyList()
            return queue(list.ifEmpty { tracks("recent").orEmpty() }, null)
        }
        val id = item.mediaId
        if ('~' in id && catalog.track(id) == null) return queue(tracks(id.substringBefore('~')).orEmpty(), id.substringAfter('~'))
        tracks(id)?.let { return queue(it, null) }
        val track = catalog.track(id) ?: return emptyList<MediaItem>() to 0
        return queue(tracks("series/${track.seriesId}").orEmpty().ifEmpty { listOf(track) }, id)
    }

    private fun queue(tracks: List<AudioTrack>, startId: String?): Pair<List<MediaItem>, Int> {
        val playable = tracks.filter { it.available }
        return playable.map { MediaItems.of(context, it, it.seriesTitle) } to playable.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    }

    companion object { const val ROOT = "root" }
}
