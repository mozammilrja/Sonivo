package com.sonivo.provider.youtube

import com.sonivo.core.model.*
import com.sonivo.core.network.SecureHttp
import com.sonivo.core.network.UrlPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs only through scripts/youtube-check.sh, with the owner's key. Uses one search and about 50 units of the day's budget. */
class YouTubeLiveCheck {
    @Test fun `channels, shelves and search with real answers`() = runBlocking {
        assumeTrue("no live check asked for", System.getenv("SONIVO_LIVE") == "youtube")
        val api = YouTubeApi(SecureHttp.client(UrlPolicy()), YouTubeKey(System.getenv("SONIVO_YOUTUBE_API_KEY").orEmpty(), "com.sonivo.audio.debug", System.getenv("SONIVO_YOUTUBE_CERT").orEmpty()))
        val source = YouTubeHomeDataSource(api); var bad = 0
        val listed = LanguageFilter.entries.flatMap { l -> Curated.labels.getValue(l).map { "$l" to it } } + Curated.artists.map { "ARTIST" to it }
        val found = listed.map { it.second.id }.chunked(50).flatMap { api.channels(it) }.associateBy { it.id }
        listed.forEach { (group, c) -> val f = found[c.id]; val ok = f?.title == c.name; if (!ok) bad++; println("LIVE ${if (ok) "ok  " else "LOOK"} $group ${c.id} expected \"${c.name}\", is \"${f?.title}\"") }
        HomeSectionType.entries.filter { it != HomeSectionType.ARTISTS && it != HomeSectionType.LATEST }.forEach { t ->
            val p = try { source.section(t, "IN") } catch (e: VideoException) { println("LIVE LOOK $t: ${e.problem}"); bad++; return@forEach }
            if (p.videos.size < 4) bad++; println("LIVE ${if (p.videos.size < 4) "LOOK" else "ok  "} $t: ${p.videos.size} videos, for example ${p.videos.take(3).joinToString(" / ") { it.title.take(50) }}")
        }
        println("LIVE search: ${source.search("arijit singh", "IN").videos.size} videos"); assertEquals("lines marked LOOK", 0, bad)
    }
}
