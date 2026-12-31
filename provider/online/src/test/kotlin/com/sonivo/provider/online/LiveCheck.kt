package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.*
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Talks to the real services with a handful of requests. Only runs with SONIVO_LIVE=1; see scripts/live-check.sh. */
class LiveCheck {
    private val policy = UrlPolicy(); private val client = SecureHttp.client(policy)
    private fun http() = ProviderHttp(client, policy, 1_000)
    private fun live() = assumeTrue(System.getenv("SONIVO_LIVE") == "1")
    private fun hear(r: StreamResult): String {
        val url = (r as StreamResult.Available).url
        SecureHttp.audioClient(client).newCall(Request.Builder().url(url).header("Range", "bytes=0-65535").header("User-Agent", SecureHttp.USER_AGENT).build()).execute().use { a -> assertTrue("HTTP ${a.code}", a.isSuccessful); assertTrue(a.body.source().request(8_000)); return "${a.code} ${a.header("Content-Type")} from ${a.request.url.host}" }
    }
    private fun say(s: String) = println("LIVE $s")

    @Test fun archive() = runBlocking {
        live(); val p = InternetArchiveProvider(http(), policy); val home = p.home().series; say("archive home ${home.size} titles, ${home.count { it.kind == SeriesKind.AUDIOBOOK }} audiobooks, Hindi ${home.count { "hindi" in it.categoryIds }}")
        assertTrue(home.size > 30); assertTrue(home.all { it.rights.licence.isNotEmpty() })
        for (s in listOf(home.first { "hindi" in it.categoryIds }, home.first { it.kind == SeriesKind.ALBUM })) { val t = p.tracks(s.id); assertTrue(t.isNotEmpty()); say("archive '${s.title}' ${t.size} tracks, ${s.rights.licence}, first '${t[0].title}' ${Durations.clock(t[0].durationMs)}: ${hear(p.resolveStream(t[0].id))}") }
        val f = p.search(SearchRequest("sherlock holmes")); say("archive search 'sherlock holmes' ${f.series.size}, more=${f.hasMore}: ${f.series.take(2).map { it.title }}"); assertTrue(f.series.isNotEmpty())
    }
    @Test fun radio() = runBlocking {
        live(); val p = RadioBrowserProvider(http(), policy); val s = p.browse("hindi", 0).series; say("radio Hindi ${s.size} secure stations"); assertTrue(s.isNotEmpty())
        val ok = s.take(6).count { x -> runCatching { hear(p.resolveStream(x.id)) }.onSuccess { say("radio '${x.title}': $it") }.onFailure { say("radio '${x.title}': ${it.javaClass.simpleName} ${it.message}") }.isSuccess }; assertTrue(ok > 0)
    }
    @Test fun podcast() = runBlocking { live(); val f = MemoryFeeds(); val p = PodcastProvider(http(), policy, f); val id = ProviderIds.local(p.add(System.getenv("SONIVO_LIVE_FEED") ?: "https://feeds.npr.org/510289/podcast.xml")); val t = p.tracks(id); say("podcast '${f.list.value[0].title}' ${t.size} episodes, '${t[0].title}' ${Durations.clock(t[0].durationMs)}: ${hear(p.resolveStream(t[0].id))}") }
    /** New music has to be new, and has to sound. */
    @Test fun newReleases() = runBlocking {
        live(); val p = InternetArchiveProvider(http(), policy); val h = p.home(); val byId = h.series.associateBy { it.id }; val now = System.currentTimeMillis()
        fun age(id: String) = (now - byId.getValue(id).publishedAt) / 86_400_000
        val new = h.order.getValue(CategoryIds.NEW); say("new releases ${new.size}, days old: ${new.map(::age)}"); new.take(5).forEach { say("  '${byId.getValue(it).title}' by ${byId.getValue(it).artistName}, ${byId.getValue(it).rights.licence}") }
        assertTrue(new.size >= 10); assertTrue("newest is ${age(new.first())} days old", age(new.first()) <= 7); assertTrue(new.all { age(it) <= 181 })
        val popular = h.order.getValue(CategoryIds.POPULAR_NEW); say("popular new ${popular.size}, days old: ${popular.map(::age)}"); val books = h.order.getValue(CategoryIds.NEW_BOOKS); say("new audiobooks ${books.size}, days old: ${books.map(::age)}"); assertTrue(age(books.first()) <= 14)
        val ok = new.take(4).count { id -> runCatching { val t = p.tracks(id); hear(p.resolveStream(t.first().id)) }.onSuccess { say("  sound of '$id': $it") }.onFailure { say("  '$id': ${it.javaClass.simpleName} ${it.message}") }.isSuccess }; assertTrue("$ok of 4 play", ok >= 2)
        val next = p.browse(CategoryIds.NEW, 1); assertTrue("second page", next.series.isNotEmpty() && next.series.none { it.id == new.first() })
    }
    @Test fun languages() = runBlocking {
        live(); val p = RadioBrowserProvider(http(), policy); val n = ContentLanguage.entries.filter { it != ContentLanguage.NONE }.associateWith { l -> runCatching { p.browse(CategoryIds.language(l), 0).series.size }.getOrDefault(-1) }; say("radio stations on the first page: $n"); assertTrue(n.values.all { it > 0 })
    }
    @Test fun podcastDirectory() = runBlocking {
        live(); val f = MemoryFeeds(); val pod = PodcastProvider(http(), policy, f); val d = PodcastDirectory(http(), policy, pod, f); val r = d.search(SearchRequest("ranveer show")).series; say("podcast directory ${r.size}: ${r.take(3).map { it.title }}"); assertTrue(r.isNotEmpty())
        val t = d.tracks(r.first().id); say("'${r.first().title}' ${t.size} episodes, newest ${(System.currentTimeMillis() - t.first().publishedAt) / 86_400_000} days old: ${hear(d.resolveStream(t.first().id))}")
    }
}
