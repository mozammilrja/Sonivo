package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.*
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import mockwebserver3.*
import org.junit.*
import org.junit.Assert.*

class MemoryFeeds : FeedStore {
    val list = MutableStateFlow(emptyList<PodcastFeed>())
    override fun feeds() = list
    override suspend fun add(feed: PodcastFeed) { list.value = list.value.filter { it.url != feed.url } + feed }
    override suspend fun remove(url: String) { list.value = list.value.filter { it.url != url } }
}

class ProvidersTest {
    private val server = MockWebServer()
    private val policy = UrlPolicy("localhost")
    private val asked = java.util.Collections.synchronizedList(mutableListOf<RecordedRequest>())
    private var answer: (RecordedRequest) -> Any? = { null }
    private lateinit var base: String
    private fun http() = ProviderHttp(SecureHttp.client(policy), policy, 0)

    @Before fun up() {
        server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest): MockResponse { asked += request; return when (val a = answer(request)) { null -> MockResponse(404); is Int -> MockResponse(a); else -> MockResponse(200, body = a.toString()) } } }
        server.start(); base = server.url("/").newBuilder().host("localhost").build().toString()
    }
    @After fun down() = server.close()

    // Internet Archive
    private val book = """{"identifier":"gita_librivox","title":"पंचतंत्र","creator":["A. Writer","B. Reader"],"licenseurl":"http://creativecommons.org/publicdomain/mark/1.0/","language":"hin","runtime":"10:47:26","collection":["librivoxaudio"]}"""
    private fun meta(collection: String = "librivoxaudio", licence: String = "http://creativecommons.org/publicdomain/mark/1.0/") = """{"metadata":{"identifier":"gita_librivox","title":"T","creator":"A","collection":["$collection"],"licenseurl":"$licence"},"files":[
        {"name":"b_02.mp3","format":"128Kbps MP3","source":"original","track":"2","length":"998.75","title":"02 - Second"},{"name":"b_02_vbr.mp3","format":"VBR MP3","original":"b_02.mp3","track":"2","length":"16:38","title":"02 - Second"},
        {"name":"sub dir/b_01.mp3","format":"128Kbps MP3","source":"original","track":"1/2","length":"60","title":"01. First"},{"name":"hidden.mp3","format":"VBR MP3","private":"true"},{"name":"cover.jpg","format":"JPEG"}]}"""
    private fun archive() = InternetArchiveProvider(http(), policy, base)

    @Test fun `archive lists only items with a stated licence`() = runBlocking {
        answer = { """{"response":{"numFound":3,"docs":[$book,{"identifier":"no_licence","title":"X"},{"identifier":"odd","title":"Y","licenseurl":"https://example.com/licence"},{"identifier":"../evil","title":"Z","licenseurl":"https://creativecommons.org/licenses/by/4.0/"}]}}""" }
        val s = archive().browse("hindi", 0).series.single()
        assertEquals("gita_librivox", s.id); assertEquals("A. Writer, B. Reader", s.artistName); assertEquals(ContentLanguage.HINDI, s.language); assertEquals(SeriesKind.AUDIOBOOK, s.kind); assertEquals("Public Domain", s.rights.licence); assertEquals(38_846_000, s.durationMs)
        assertTrue("licenseurl:*creativecommons.org*" in asked[0].url.queryParameter("q")!!)
    }
    @Test fun `archive picks one good format per recording in order`() = runBlocking {
        answer = { meta() }; val t = archive().tracks("gita_librivox")
        assertEquals(listOf("gita_librivox/sub dir/b_01.mp3", "gita_librivox/b_02_vbr.mp3"), t.map { it.id }); assertEquals(listOf("First", "Second"), t.map { it.title }); assertEquals(listOf(60_000L, 998_000L), t.map { it.durationMs }); assertTrue(t.none { it.downloadable })
        assertEquals(base + "download/gita_librivox/sub%20dir/b_01.mp3", (archive().resolveStream(t[0].id) as StreamResult.Available).url)
    }
    @Test fun `archive refuses items outside the curated collections or without licence`() {
        answer = { meta(collection = "opensource_audio") }; assertThrows(CatalogException::class.java) { runBlocking { archive().tracks("gita_librivox") } }; assertNull(runBlocking { archive().series("gita_librivox") })
        answer = { meta(licence = "") }; assertThrows(CatalogException::class.java) { runBlocking { archive().tracks("gita_librivox") } }
    }
    @Test fun `archive search can't be steered by query syntax`() = runBlocking {
        answer = { """{"response":{"numFound":0,"docs":[]}}""" }; archive().search(SearchRequest("jazz) OR collection:(evil", AudioType.MUSIC)); val q = asked.last().url.queryParameter("q")!!
        assertTrue(q, "title:(jazz AND collection AND evil)" in q); assertTrue("collection:netlabels" in q); assertEquals(ProviderPage(), archive().search(SearchRequest(" :*() "))); assertEquals(ProviderPage(), archive().search(SearchRequest("x", AudioType.RADIO))); archive().search(SearchRequest("गीता")); assertTrue("गीता" in asked.last().url.queryParameter("q")!!)
    }
    @Test fun `licence names`() { assertEquals("CC BY-NC-SA 3.0", Licences.name("http://creativecommons.org/licenses/by-nc-sa/3.0/de/")); assertEquals("CC0 (no rights reserved)", Licences.name("https://creativecommons.org/publicdomain/zero/1.0/")); assertNull(Licences.name("https://evil.org/creativecommons.org/licenses/by/4.0")); assertNull(Licences.name("")) }

    // Radio
    private val id = "7dd71b85-139b-4362-81b1-4206133a517c"
    private fun station(url: String = "https://a.example.org/live", extra: String = "") = """{"stationuuid":"$id","name":" Hindi Gold ","url_resolved":"$url","hls":1,"country":"India","language":"hindi,urdu","tags":"music","favicon":"http://a.example.org/i.png","homepage":"","lastcheckok":1$extra}"""
    private fun radio() = RadioBrowserProvider(http(), policy, listOf(base, base))
    @Test fun `radio lists secure stations and counts a start`() = runBlocking {
        answer = { r -> if ("/url/" in r.url.encodedPath) """{"ok":true}""" else "[${station()},${station("http://b.example.org/live").replace(id, "8dd71b85-139b-4362-81b1-4206133a517c")},${station(extra = ""","tags":"adult"""").replace(id, "9dd71b85-139b-4362-81b1-4206133a517c").replace("\"tags\":\"music\",", "")}]" }
        val t = radio().search(SearchRequest("gold stations")).tracks.single(); assertEquals("Hindi Gold", t.title); assertEquals(TrackKind.RADIO, t.kind); assertEquals(StreamType.HLS, t.streamType); assertEquals("https://a.example.org/i.png", t.artworkUrl)
        assertEquals("https://a.example.org/live", (radio().resolveStream(id) as StreamResult.Available).url); assertTrue(asked.any { it.url.encodedPath == "/json/url/$id" }); assertFalse(radio().info.onByDefault)
    }
    @Test fun `radio still plays when counting fails and changes server on trouble`() = runBlocking {
        var first = true; answer = { r -> if ("/url/" in r.url.encodedPath) 500 else if (first) { first = false; 500 } else "[${station()}]" }; assertTrue(radio().resolveStream(id) is StreamResult.Available); assertTrue(radio().resolveStream("nonsense") is StreamResult.Unavailable)
        answer = { "[]" }; assertTrue(radio().resolveStream(id) is StreamResult.Unavailable)
    }

    // Podcasts
    private val rss get() = """<?xml version="1.0"?><rss version="2.0" xmlns:itunes="x"><channel><title>Talks &amp; Tea</title><itunes:author>Radio One</itunes:author><language>hi-IN</language><copyright>(c) One</copyright><itunes:image href="http://p.example.org/c.jpg"/><image><title>Wrong</title><url>https://x</url></image>
        <item><title>Old</title><guid>1</guid><pubDate>Mon, 02 Jan 2023 10:00:00 GMT</pubDate><itunes:duration>01:02:03</itunes:duration><enclosure url="http://p.example.org/1.mp3?t=1" type="audio/mpeg"/></item>
        <item><title>New</title><guid>2</guid><pubDate>Tue, 3 Jan 2023 10:00:00 +0530</pubDate><itunes:duration>90</itunes:duration><enclosure url="https://p.example.org/2.m3u8" type="application/x-mpegURL"/></item>
        <item><title>Local</title><guid>3</guid><enclosure url="https://192.168.1.4/3.mp3" type="audio/mpeg"/></item><item><title>Text only</title></item><item><title>Video</title><enclosure url="https://p.example.org/v.mp4" type="video/mp4"/></item></channel></rss>"""
    @Test fun `podcast feeds are read newest first`() = runBlocking {
        answer = { rss }; val feeds = MemoryFeeds(); val p = PodcastProvider(http(), policy, feeds); val gid = p.add("feed://localhost:${server.port}/feed.xml".replace("feed://", "http://")); assertEquals("Talks & Tea", feeds.list.value.single().title)
        val sid = ProviderIds.local(gid); val s = p.series(sid); assertEquals("Radio One", s.artistName); assertEquals(ContentLanguage.HINDI, s.language); assertEquals("https://p.example.org/c.jpg", s.artworkUrl); assertEquals("(c) One", s.rights.licence)
        val t = p.tracks(sid); assertEquals(listOf("New", "Old", "Local"), t.map { it.title }); assertEquals(listOf(true, true, false), t.map { it.available }); assertEquals(listOf(90_000L, 3_723_000L, 0L), t.map { it.durationMs }); assertEquals(StreamType.HLS, t[0].streamType)
        assertEquals("https://p.example.org/1.mp3?t=1", (p.resolveStream(t[1].id) as StreamResult.Available).url); assertTrue(p.resolveStream(t[2].id) is StreamResult.Unavailable); assertEquals(1, p.home().size); assertEquals(1, asked.size)
    }
    @Test fun `atom feeds and further pages`() = runBlocking {
        fun page(n: Int, next: String) = """<feed xmlns="http://www.w3.org/2005/Atom"><title>A</title><author><name>Me</name></author>$next<entry><id>$n</id><title>E$n</title><published>2024-01-0${n}T10:00:00Z</published><link rel="enclosure" type="audio/mpeg" href="https://a.example.org/$n.mp3"/></entry></feed>"""
        answer = { r -> if (r.url.queryParameter("p") == "2") page(1, "") else page(2, """<link rel="next" href="${base}f?p=2"/>""") }; val p = PodcastProvider(http(), policy, MemoryFeeds()); assertEquals(listOf("E2", "E1"), p.tracks(ProviderIds.local(p.add(base + "f"))).map { it.title })
    }
    @Test fun `hostile or wrong feeds are refused`() {
        val p = PodcastProvider(http(), policy, MemoryFeeds())
        listOf("<html><body>hi</body></html>", "not xml", """<!DOCTYPE rss [<!ENTITY x SYSTEM "file:///etc/passwd">]><rss><channel><title>&x;</title></channel></rss>""", "<rss><channel><title>Empty</title></channel></rss>", "<rss><channel>").forEach { a -> answer = { a }; assertThrows(a, CatalogException::class.java) { runBlocking { p.add(base + "f") } } }
        listOf("file:///etc/passwd", "https://192.168.0.1/feed", "https://u:p@a.org/f", "nonsense words").forEach { a -> assertThrows(a, CatalogException::class.java) { runBlocking { p.add(a) } } }
    }

    // Jamendo
    @Test fun `jamendo needs a registration and shows licences`() = runBlocking {
        assertTrue(JamendoProvider(http(), policy, "").access is ProviderAccess.Blocked); val j = JamendoProvider(http(), policy, "key", base)
        answer = { """{"headers":{"code":0},"results":[{"id":"5","name":"Album","artist_id":"9","artist_name":"Band","image":"https://i.example.org/a.jpg","tracks":[{"id":"1","position":"1","name":"Song","duration":"200","license_ccurl":"http://creativecommons.org/licenses/by-nc-nd/3.0/","audio":"https://s.example.org/1"},{"id":"2","position":"2","name":"No licence","duration":"1","audio":"https://s.example.org/2"}]}]}""" }
        val t = j.tracks("5").single(); assertEquals("CC BY-NC-ND 3.0", t.rights.licence); assertEquals("Band via Jamendo", t.rights.attribution); assertFalse(t.downloadable); assertEquals("key", asked.last().url.queryParameter("client_id"))
        answer = { """{"headers":{"code":5},"results":[]}""" }; assertThrows(CatalogException::class.java) { runBlocking { j.tracks("5") } }; answer = { 500 }; assertThrows(IOException::class.java) { runBlocking { j.home() } }; Unit
    }
}
