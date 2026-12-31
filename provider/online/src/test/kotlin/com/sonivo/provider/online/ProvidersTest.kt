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
    private val book = """{"identifier":"gita_librivox","title":"पंचतंत्र","creator":["A. Writer","B. Reader"],"licenseurl":"http://creativecommons.org/publicdomain/mark/1.0/","language":"hin","runtime":"10:47:26","collection":["librivoxaudio"],"description":"LibriVox recording of X by A. Writer.<br />Read in English by J. M. Smallheer<div>More text</div>"}"""
    private fun meta(collection: String = "librivoxaudio", licence: String = "http://creativecommons.org/publicdomain/mark/1.0/") = """{"metadata":{"identifier":"gita_librivox","title":"T","creator":"A","collection":["$collection"],"licenseurl":"$licence"},"files":[
        {"name":"b_02.mp3","format":"128Kbps MP3","source":"original","track":"2","length":"998.75","title":"02 - Second"},{"name":"b_02_vbr.mp3","format":"VBR MP3","original":"b_02.mp3","track":"2","length":"16:38","title":"02 - Second"},
        {"name":"sub dir/b_01.mp3","format":"128Kbps MP3","source":"original","track":"1/2","length":"60","title":"01. First"},{"name":"hidden.mp3","format":"VBR MP3","private":"true"},{"name":"cover.jpg","format":"JPEG"}]}"""
    private fun archive() = InternetArchiveProvider(http(), policy, base)

    @Test fun `archive lists only items with a stated licence`() = runBlocking {
        answer = { """{"response":{"numFound":3,"docs":[$book,{"identifier":"no_licence","title":"X"},{"identifier":"odd","title":"Y","licenseurl":"https://example.com/licence"},{"identifier":"../evil","title":"Z","licenseurl":"https://creativecommons.org/licenses/by/4.0/"}]}}""" }
        val s = archive().browse("hindi", 0).series.single()
        assertEquals("gita_librivox", s.id); assertEquals("A. Writer, B. Reader", s.artistName); assertEquals("Written by A. Writer, B. Reader. Read by J. M. Smallheer for LibriVox, via Internet Archive", s.rights.attribution); assertEquals(ContentLanguage.HINDI, s.language); assertEquals(SeriesKind.AUDIOBOOK, s.kind); assertEquals("Public Domain", s.rights.licence); assertEquals(38_846_000, s.durationMs)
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
    @Test fun `languages are whole words`() = runBlocking {
        for ((given, wanted) in listOf("Chinese" to ContentLanguage.NONE, "Bengali" to ContentLanguage.BENGALI, "Chinese, Tamil" to ContentLanguage.TAMIL, "Hindi; English" to ContentLanguage.HINDI, "eng" to ContentLanguage.ENGLISH)) { answer = { """{"response":{"numFound":1,"docs":[${book.replace("\"hin\"", "\"$given\"")}]}}""" }; assertEquals(given, wanted, archive().browse("philosophy", 0).series.single().language) }
    }
    @Test fun `archive search can't be steered by query syntax`() = runBlocking {
        answer = { """{"response":{"numFound":0,"docs":[]}}""" }; archive().search(SearchRequest("jazz) OR collection:(evil", AudioType.MUSIC)); val q = asked.last().url.queryParameter("q")!!
        assertTrue(q, "(title:jazz OR creator:jazz OR subject:jazz) AND (title:collection OR creator:collection OR subject:collection) AND (title:evil" in q); assertTrue("collection:netlabels" in q); assertEquals(ProviderPage(), archive().search(SearchRequest(" :*() "))); assertEquals(ProviderPage(), archive().search(SearchRequest("x", AudioType.RADIO))); archive().search(SearchRequest("गीता")); assertTrue("गीता" in asked.last().url.queryParameter("q")!!)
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
        val t = p.tracks(sid); assertEquals(listOf("New", "Local", "Old"), t.map { it.title }); assertEquals(listOf(true, false, true), t.map { it.available }); assertEquals(listOf(90_000L, 0L, 3_723_000L), t.map { it.durationMs }); assertEquals(StreamType.HLS, t[0].streamType)
        assertFalse("the private address must not be readable from the id", "localhost" in String(java.util.Base64.getUrlDecoder().decode(sid.padEnd(32, 'A').take(32)))); assertEquals("https://p.example.org/1.mp3?t=1", (p.resolveStream(t[2].id) as StreamResult.Available).url); assertTrue(p.resolveStream(t[1].id) is StreamResult.Unavailable); assertEquals(1, p.home().series.size); assertEquals(1, asked.size)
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

    @Test fun `a document type can't hide behind a comment`() {
        val bomb = """<?xml version="1.0"?><!-- <a --><!DOCTYPE rss [<!ENTITY a "x"><!ENTITY b "&a;&a;">]><rss><channel><title>&b;</title></channel></rss>"""; assertThrows(CatalogException::class.java) { FeedParser.parse(bomb, policy) }
        listOf("<!-- open", "<?xml", "", "text", "<!doctype html><rss/>").forEach { s -> assertThrows(s, CatalogException::class.java) { FeedParser.parse(s, policy) } }
        assertEquals("T", FeedParser.parse("""<?xml version="1.0"?><!-- a --><?style x?><!--b--><rss><channel><title>T</title></channel></rss>""", policy).title)
    }
    @Test fun `a gap in a long archive doesn't withdraw its episodes`() = runBlocking {
        fun page(n: Int, next: String) = """<rss><channel><title>A</title>$next<item><title>E$n</title><guid>$n</guid><enclosure url="https://a.example.org/$n.mp3" type="audio/mpeg"/></item></channel></rss>"""
        var down = false; answer = { r -> if (r.url.encodedPath == "/p2") { if (down) 500 else page(2, "") } else page(1, """<atom:link rel="next" href="${base}p2"/>""") }
        val feeds = MemoryFeeds(); val id = ProviderIds.local(PodcastProvider(http(), policy, feeds).add(base + "p1")); val t = PodcastProvider(http(), policy, feeds).tracks(id); assertEquals(2, t.size)
        down = true; assertThrows(IOException::class.java) { runBlocking { PodcastProvider(http(), policy, feeds).resolveStream(t.first { it.title == "E2" }.id) } }; Unit
    }
    @Test fun `one dead feed costs only itself`() = runBlocking {
        val feeds = MemoryFeeds(); listOf("good", "bad", "good2").forEach { feeds.add(PodcastFeed(base + it, it, 1)) }; answer = { r -> if ("bad" in r.url.encodedPath) 500 else rss }
        val h = PodcastProvider(http(), policy, feeds).home(); assertEquals(2, h.series.size); assertEquals(1, h.keepSeries.size)
    }
    @Test fun `encodings, harmless markup and odd dates`() {
        fun feed(enc: String, title: String, extra: String = "") = """<?xml version="1.0" encoding="$enc"?><rss><channel><title>$title</title><item><title>E</title><description><![CDATA[<!DOCTYPE html><p>notes</p>]]></description>$extra<enclosure url="https://a.example.org/1.mp3" type="audio/mpeg"/></item></channel></rss>"""
        assertEquals("Café für Hörer", FeedParser.parse(feed("ISO-8859-1", "Café für Hörer").toByteArray(Charsets.ISO_8859_1), null, policy).title); assertEquals("गीता", FeedParser.parse(feed("UTF-8", "गीता").toByteArray(), Charsets.UTF_8, policy).title); assertEquals("गीता", FeedParser.parse(feed("UTF-16", "गीता").toByteArray(Charsets.UTF_16), null, policy).title)
        val at = 1_672_740_000_000; listOf("Tue, 03 Jan 2023 10:00:00 GMT", "Mon, 03 Jan 2023 10:00:00 +0000", "Tuesday, 3 Jan 2023 04:00:00 CST", "03 Jan 2023 15:30:00 +05:30", "2023-01-03T10:00:00Z", "Tue,  3 Jan 2023 10:00 UT").forEach { assertEquals(it, at, FeedParser.date(it)) }; listOf("+999999999-01-01T00:00:00Z", "soon", "", null).forEach { assertEquals(0, FeedParser.date(it)) }
    }
    @Test fun `hostile titles don't keep the phone busy`() { val t = System.nanoTime(); plain("<br".repeat(7_000)); plain("\r\n ".repeat(7_000)); plain("<".repeat(20_000)); assertTrue((System.nanoTime() - t) / 1_000_000 < 1_500) }

    @Test fun `archive keeps shelves that loaded and orders discs`() = runBlocking {
        answer = { r -> if ("dark ambient" in r.url.queryParameter("q").orEmpty()) 500 else """{"response":{"numFound":1,"docs":[$book]}}""" }; val h = archive().home(); assertEquals(1, h.series.size); assertEquals(setOf("meditation"), h.keepCategories); answer = { 500 }; assertThrows(IOException::class.java) { runBlocking { archive().home() } }
        fun f(n: String, t: Int) = """{"name":"$n","format":"VBR MP3","track":"$t","artist":"Band $t","length":"5"}"""
        answer = { """{"metadata":{"identifier":"x","title":"T","collection":["netlabels"],"licenseurl":"http://creativecommons.org/licenses/by/4.0/"},"files":[${f("cd1/a.mp3", 1)},${f("cd2/a.mp3", 1)},${f("cd1/b.mp3", 2)},${f("cd2/b.mp3", 2)}]}""" }
        val t = archive().tracks("x"); assertEquals(listOf("x/cd1/a.mp3", "x/cd1/b.mp3", "x/cd2/a.mp3", "x/cd2/b.mp3"), t.map { it.id }); assertEquals("Band 1, via Internet Archive", t[0].rights.attribution)
    }

    // Jamendo
    @Test fun `jamendo needs a registration and shows licences`() = runBlocking {
        assertTrue(JamendoProvider(http(), policy, "").access is ProviderAccess.Blocked); val j = JamendoProvider(http(), policy, "key", base)
        answer = { """{"headers":{"code":0},"results":[{"id":"5","name":"Album","artist_id":"9","artist_name":"Band","image":"https://i.example.org/a.jpg","tracks":[{"id":"1","position":"1","name":"Song","duration":"200","license_ccurl":"http://creativecommons.org/licenses/by-nc-nd/3.0/","audio":"https://s.example.org/1"},{"id":"2","position":"2","name":"No licence","duration":"1","audio":"https://s.example.org/2"}]}]}""" }
        val t = j.tracks("5").single(); assertEquals("CC BY-NC-ND 3.0", t.rights.licence); assertEquals("Band via Jamendo", t.rights.attribution); assertFalse(t.downloadable); assertEquals("key", asked.last().url.queryParameter("client_id"))
        answer = { """{"headers":{"code":5},"results":[]}""" }; assertThrows(CatalogException::class.java) { runBlocking { j.tracks("5") } }; answer = { 500 }; assertThrows(IOException::class.java) { runBlocking { j.home() } }; Unit
    }

    // What is new
    private fun item(id: String, by: String, date: String, language: String = "") = """{"identifier":"$id","title":"$id","creator":"$by","collection":["netlabels"],"licenseurl":"http://creativecommons.org/licenses/by/4.0/","date":"$date","addeddate":"2026-12-31T04:00:00Z","language":"$language"}"""
    @Test fun `new releases are asked for by date and shared fairly`() = runBlocking {
        answer = { r -> """{"response":{"numFound":5,"docs":[${listOf(item("a1", "A", "2026-12-31T00:00:00Z"), item("a2", "A", "2026-12-30"), item("a3", "A", "2026-12-29"), item("b1", "B", "2026-12-28", "Tamil"), item("c1", "C", "2031-01-01")).joinToString()}]}}""" }
        val p = InternetArchiveProvider(http(), policy, base, { java.time.LocalDate.of(2026, 12, 31) }); val h = p.home(); assertEquals("two per artist", listOf("a1", "a2", "b1", "c1"), h.order[CategoryIds.NEW])
        val first = asked.first().url; assertEquals("date desc", first.queryParameter("sort[]")); assertTrue(first.queryParameter("q")!!, "date:[2026-07-04 TO 2026-12-31]" in first.queryParameter("q")!!)
        val byId = h.series.associateBy { it.id }; assertEquals(java.time.Instant.parse("2026-12-31T00:00:00Z").toEpochMilli(), byId.getValue("a1").publishedAt); assertEquals(ContentLanguage.TAMIL, byId.getValue("b1").language)
        assertEquals("a date in the future doesn't count", java.time.Instant.parse("2026-12-31T00:00:00Z").toEpochMilli(), byId.getValue("c1").publishedAt)
        assertEquals("the page of the shelf shows everything", 5, p.browse(CategoryIds.NEW, 0).series.size)
    }
    @Test fun `titles lose catalogue numbers and the repeated artist`() = runBlocking {
        for ((given, wanted) in listOf("(PCR 113) Sascha Müller - Aphrodite" to "Aphrodite", "Ghost Radio - zOOOmworld [phokes161]" to "Ghost Radio - zOOOmworld", "Toucan Music presents 2026" to "Toucan Music presents 2026", "The New Blood (EP)(2026)" to "The New Blood (EP)(2026)", "[45rpm039/2010] Nameless Dancers - Rain Cafe" to "Nameless Dancers - Rain Cafe", "(DFS 045)" to "(DFS 045)", "(I Can't Get No) 7 Songs" to "(I Can't Get No) 7 Songs", "Sascha Müller" to "Sascha Müller")) {
            answer = { """{"response":{"numFound":1,"docs":[${item("x", "Sascha Müller", "2026-12-01").replace("\"title\":\"x\"", "\"title\":\"$given\"")}]}}""" }; assertEquals(wanted, archive().browse(CategoryIds.MUSIC, 0).series.single().title)
        }
    }
    @Test fun `a lost request gets a second chance`() = runBlocking {
        var lost = 0; answer = { r -> if (r.url.queryParameter("sort[]") == "date desc" && lost++ < 1) 500 else """{"response":{"numFound":1,"docs":[$book]}}""" }; val h = archive().home(); assertTrue(CategoryIds.NEW in h.order); assertTrue(h.keepCategories.isEmpty())
    }
    private fun song(id: String, extra: String = "", verified: Boolean = true, title: String = "Song $id") = """{"id":"$id","title":"$title","duration":200,"user":{"id":"U$id","name":"Artist $id","is_verified":$verified},"access":{"stream":true},"release_date":"2026-12-24T23:51:03Z","created_at":"2026-12-24T23:51:03Z","permalink":"/x/$id","license":null,"allowed_api_keys":null,"remix_of":{"tracks":[]},"artwork":{"480x480":"https://i.example.org/$id.jpg"}$extra}"""
    @Test fun `audius needs a key and shows only what may be played`() = runBlocking {
        assertTrue(AudiusProvider(http(), policy, "").access is ProviderAccess.Blocked); val p = AudiusProvider(http(), policy, "key", base); assertFalse(p.info.onByDefault)
        val bad = listOf(song("bad1", verified = false), song("bad2", ""","is_stream_gated":true"""), song("bad3", ""","allowed_api_keys":["other"]""").replace("\"allowed_api_keys\":null,", ""), song("bad4", ""","license":"All rights reserved"""").replace("\"license\":null,", ""),
            song("bad5", ""","remix_of":{"tracks":[{"parent_track_id":"1"}]}""").replace("\"remix_of\":{\"tracks\":[]},", ""), song("bad6", title = "Hit (Somebody Remix)"), song("bad7", ""","access":{"stream":false}""").replace("\"access\":{\"stream\":true},", ""), song("bad8", ""","is_unlisted":true"""))
        answer = { r -> if ("playlists" in r.url.encodedPath) """{"data":[]}""" else """{"data":[${(bad + song("good")).joinToString()}]}""" }
        val h = p.home(); assertEquals(listOf("s/good"), h.series.map { it.id }); val s = h.series.single(); assertEquals(SeriesKind.SINGLE, s.kind); assertEquals("Open Music License", s.rights.licence); assertEquals("Artist good, via Audius", s.rights.attribution); assertEquals(setOf(CategoryIds.TRENDING, CategoryIds.NEW), s.categoryIds.toSet())
        assertEquals("key", asked.last().url.queryParameter("api_key")); assertEquals(listOf("good"), p.search(SearchRequest("song")).tracks.map { it.id }); assertTrue("no language is promised", p.search(SearchRequest("song", language = ContentLanguage.TAMIL)).tracks.isEmpty())
        answer = { """{"data":${song("good")}}""" }; assertEquals("Song good", p.tracks("s/good").single().title); assertTrue((p.resolveStream("good") as StreamResult.Available).url.contains("tracks/good/stream"))
        answer = { """{"data":${song("good", ""","is_stream_gated":true""")}}""" }; assertTrue("sold meanwhile", p.resolveStream("good") is StreamResult.Unavailable); assertTrue(p.resolveStream("../x") is StreamResult.Unavailable)
    }
    @Test fun `radio has a page for every indian language`() = runBlocking {
        val ids = radio().categories().map { it.id }; listOf("hindi", "punjabi", "bengali", "marathi", "tamil", "telugu", "malayalam", "kannada", "bhojpuri").forEach { assertTrue(it, it in ids) }
        answer = { "[]" }; radio().browse("tamil", 0); assertEquals("tamil", asked.last().url.queryParameter("language"))
        answer = { "[${station().replace("hindi,urdu", "english,tamil")}]" }; assertEquals(ContentLanguage.TAMIL, radio().browse("tamil", 0).series.single().language); assertEquals("English is named beside it", ContentLanguage.TAMIL, radio().browse("radio", 0).series.single().language); assertEquals(ContentLanguage.HINDI, radio().search(SearchRequest("gold", language = ContentLanguage.HINDI)).tracks.single().language); assertTrue(asked.last { it.url.queryParameter("name") != null }.url.queryParameter("language") == "hindi"); radio().browse("bengali", 0); assertEquals("bengali", asked.last().url.queryParameter("language"))
    }
    @Test fun `podcasts are found by name and play without being added`() = runBlocking {
        val feeds = MemoryFeeds(); feeds.add(PodcastFeed("https://mine.example.org/f", "Mine", 1)); val pod = PodcastProvider(http(), policy, feeds); val d = PodcastDirectory(http(), policy, pod, feeds, base)
        fun hit(name: String, url: String) = """{"collectionName":"$name","artistName":"Radio One","feedUrl":"$url","artworkUrl600":"http://p.example.org/c.jpg"}"""
        answer = { r -> if (r.url.encodedPath == "/search") """{"resultCount":4,"results":[${hit("Talks", base + "feed")},${hit("Mine", "https://mine.example.org/f")},${hit("Inside", "https://192.168.1.4/f")},${hit("", base + "x")}]}""" else rss }
        val s = d.search(SearchRequest("talks")).series.single(); assertEquals("Talks", s.title); assertEquals(SeriesKind.PODCAST, s.kind); assertEquals("https://p.example.org/c.jpg", s.artworkUrl); assertEquals("talks", asked.last().url.queryParameter("term"))
        assertEquals(s.id, d.series(s.id).id); val t = d.tracks(s.id); assertEquals("New", t.first().title); assertEquals(s.id, t.first().seriesId); assertTrue(d.resolveStream(t.first().id) is StreamResult.Available); assertEquals("nothing was subscribed", 1, feeds.list.value.size)
        val n = asked.size; d.search(SearchRequest("talks", AudioType.MUSIC)); d.search(SearchRequest("talks", language = ContentLanguage.TAMIL)); assertEquals("not asked in vain", n, asked.size)
        listOf("d.", "d.!!", "d." + java.util.Base64.getUrlEncoder().encodeToString("https://192.168.1.4/f".toByteArray())).forEach { x -> assertTrue(x, runCatching { d.series(x) }.exceptionOrNull() is Exception) }
    }
}
