package com.sonivo.provider.youtube

import com.sonivo.core.model.*
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class YouTubeTest {
    private val server = MockWebServer()
    private val asked = CopyOnWriteArrayList<RecordedRequest>()
    private var answer: (RecordedRequest) -> MockResponse = { json("{}") }
    private var now = Instant.parse("2026-12-31T10:00:00Z").toEpochMilli()

    @Before fun start() { server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest): MockResponse { asked += request; return answer(request) } }; server.start() }
    @After fun stop() = server.close()

    private fun json(body: String, code: Int = 200) = MockResponse.Builder().code(code).setHeader("Content-Type", "application/json").body(body).build()
    private fun api(key: String = "secret") = YouTubeApi(OkHttpClient(), YouTubeKey(key, "com.sonivo.audio", "AB12"), server.url("/v3/").toString(), { now }, 1)
    private fun calls(path: String) = asked.count { it.url.encodedPath.endsWith("/$path") }
    private fun RecordedRequest.q(name: String) = url.queryParameter(name)

    private fun video(id: String, title: String = "Song $id", category: String = "10", duration: String = "PT4M13S", extra: String = "", status: String = "", details: String = "") =
        """{"id":"$id","snippet":{"title":"$title","channelId":"UCx","channelTitle":"Label","publishedAt":"2026-12-01T10:00:00Z","categoryId":"$category","liveBroadcastContent":"none","thumbnails":{"default":{"url":"https://i.ytimg.com/d.jpg"},"medium":{"url":"https://i.ytimg.com/m.jpg"}}$extra},"contentDetails":{"duration":"$duration"$details},"status":{"embeddable":true,"privacyStatus":"public","uploadStatus":"processed","madeForKids":false$status}}"""
    private fun list(vararg items: String, next: String? = null) = """{"items":[${items.joinToString(",")}]${next?.let { ",\"nextPageToken\":\"$it\"" }.orEmpty()}}"""
    private fun error(code: Int, reason: String, status: String = "", details: String = "") = json("""{"error":{"code":$code,"message":"m","status":"$status","errors":[{"reason":"$reason"}],"details":[$details]}}""", code)
    private fun problem(block: suspend () -> Unit): VideoProblem = try { runBlocking { block() }; throw AssertionError("no failure") } catch (e: VideoException) { e.problem }

    @Test fun `reads a video with all that decides about playing it`() = runBlocking {
        answer = { json(list(video("aaaaaaaaaaa", "Tum Hi Ho &amp; मैं", status = ",\"madeForKids\":true", details = ""","regionRestriction":{"blocked":["DE"]},"contentRating":{"ytRating":"ytAgeRestricted"}"""), video("bbbbbbbbbbb", status = ",\"embeddable\":false"), video("ccccccccccc", details = ""","regionRestriction":{"allowed":["IN"]}"""), video("ddddddddddd", status = ",\"privacyStatus\":\"private\""))) }
        val l = api().videos(listOf("ccccccccccc", "aaaaaaaaaaa", "bbbbbbbbbbb", "ddddddddddd", "eeeeeeeeeee"))
        assertEquals("order of the request, without private and missing ones", listOf("ccccccccccc", "aaaaaaaaaaa", "bbbbbbbbbbb"), l.map { it.id })
        val a = l[1]
        assertEquals(253_000, a.durationMs); assertEquals("https://i.ytimg.com/m.jpg", a.thumbnailUrl); assertEquals(Instant.parse("2026-12-01T10:00:00Z").toEpochMilli(), a.publishedAt); assertTrue(a.madeForKids)
        assertEquals(VideoObstacle.AGE_RESTRICTED, a.obstacle("IN")); assertEquals(VideoObstacle.REGION, a.copy(ageRestricted = false).obstacle("DE")); assertNull(a.copy(ageRestricted = false).obstacle("IN"))
        assertEquals(VideoObstacle.EMBEDDING_OFF, l[2].obstacle("IN")); assertNull(l[0].obstacle("IN")); assertEquals(VideoObstacle.REGION, l[0].obstacle("US"))
    }

    @Test fun `search asks for embeddable music and pages on`() = runBlocking {
        answer = { r -> if (r.url.encodedPath.endsWith("search")) json("""{"items":[{"id":{"kind":"youtube#video","videoId":"aaaaaaaaaaa"}},{"id":{"kind":"youtube#channel","channelId":"UCx"}},{"id":{"videoId":"bbbbbbbbbbb"}}],"nextPageToken":"N2"}""") else json(list(video("bbbbbbbbbbb"), video("aaaaaaaaaaa"))) }
        val p = YouTubeHomeDataSource(api()).search("arijit singh", "IN", "hi", null)
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), p.videos.map { it.id }); assertEquals("N2", p.next)
        val s = asked.first(); assertEquals("arijit singh", s.q("q")); assertEquals("video", s.q("type")); assertEquals("true", s.q("videoEmbeddable")); assertEquals("10", s.q("videoCategoryId")); assertEquals("IN", s.q("regionCode")); assertEquals("hi", s.q("relevanceLanguage")); assertNull(s.q("pageToken"))
        YouTubeHomeDataSource(api()).search("arijit singh", "IN", null, "N2"); assertEquals("N2", asked.last { it.url.encodedPath.endsWith("search") }.q("pageToken"))
    }

    @Test fun `the key travels in a header with the identity of the app and never in an address`() = runBlocking {
        answer = { json(list(video("aaaaaaaaaaa"))) }; api().popular("IN", null)
        val r = asked.single(); assertFalse("secret" in r.url.toString()); assertEquals("secret", r.headers["X-Goog-Api-Key"]); assertEquals("com.sonivo.audio", r.headers["X-Android-Package"]); assertEquals("AB12", r.headers["X-Android-Cert"])
        assertEquals("mostPopular", r.q("chart")); assertEquals("10", r.q("videoCategoryId"))
    }

    @Test fun `without a key nothing is requested`() { assertEquals(VideoProblem.NOT_CONFIGURED, problem { api("").popular("IN", null) }); assertTrue(asked.isEmpty()); assertTrue(YouTubeHomeDataSource(api("")).access is ProviderAccess.Blocked) }

    @Test fun `a used up search budget stops searches until midnight in California but nothing else`() {
        val api = api(); answer = { r -> if (r.url.encodedPath.endsWith("search")) error(403, "quotaExceeded") else json(list(video("aaaaaaaaaaa"))) }
        assertEquals(VideoProblem.QUOTA, problem { api.search("a", "IN", null, null) }); assertEquals(VideoProblem.QUOTA, problem { api.search("b", "IN", null, null) }); assertEquals("the second one is not even sent", 1, calls("search"))
        runBlocking { assertEquals(1, api.popular("IN", null).videos.size) }
        now = Instant.parse("2027-01-01T08:00:01Z").toEpochMilli(); answer = { json("""{"items":[]}""") }; runBlocking { assertTrue(api.search("b", "IN", null, null).first.isEmpty()) }; assertEquals(2, calls("search"))
    }

    @Test fun `reset is midnight Pacific in winter and summer`() {
        assertEquals("2027-01-01T08:00:00Z", Instant.ofEpochMilli(YouTubeApi.nextReset(Instant.parse("2026-12-31T10:00:00Z").toEpochMilli())).toString())
        assertEquals("2026-07-02T07:00:00Z", Instant.ofEpochMilli(YouTubeApi.nextReset(Instant.parse("2026-07-01T10:00:00Z").toEpochMilli())).toString())
    }

    @Test fun `errors of Google become clear states`() {
        fun p(code: Int, body: String) = YouTubeApi.problem(code, body)
        fun b(reason: String, status: String = "", details: String = "") = """{"error":{"code":1,"status":"$status","errors":[{"reason":"$reason"}],"details":[$details]}}"""
        assertEquals(VideoProblem.KEY_REJECTED, p(400, b("badRequest", "INVALID_ARGUMENT", """{"@type":"t","reason":"API_KEY_INVALID"}""")))
        assertEquals(VideoProblem.KEY_REJECTED, p(403, b("forbidden", "PERMISSION_DENIED", """{"reason":"API_KEY_ANDROID_APP_BLOCKED"}"""))); assertEquals(VideoProblem.KEY_REJECTED, p(403, b("accessNotConfigured")))
        assertEquals(VideoProblem.QUOTA, p(403, b("quotaExceeded"))); assertEquals(VideoProblem.QUOTA, p(429, b("rateLimitExceeded", "RESOURCE_EXHAUSTED", """{"reason":"RATE_LIMIT_EXCEEDED","metadata":{"quota_limit":"SearchPerDayPerProject"}}""")))
        assertEquals("a limit per minute doesn't end the day", VideoProblem.BUSY, p(429, b("rateLimitExceeded", "RESOURCE_EXHAUSTED"))); assertEquals(VideoProblem.BUSY, p(503, "<html>"))
        assertEquals(VideoProblem.NOT_FOUND, p(404, b("playlistNotFound"))); assertEquals(VideoProblem.NOT_FOUND, p(403, b("playlistItemsNotAccessibleForbidden").replace("playlistItemsNotAccessibleForbidden", "channelForbidden"))); assertEquals(VideoProblem.UNEXPECTED, p(400, "nonsense"))
    }

    @Test fun `an invalid key is reported once and not retried`() { answer = { error(400, "badRequest", details = """{"reason":"API_KEY_INVALID"}""") }; assertEquals(VideoProblem.KEY_REJECTED, problem { api().popular("IN", null) }); assertEquals(1, asked.size) }
    @Test fun `a busy server is asked once more`() = runBlocking { var n = 0; answer = { if (n++ == 0) json("", 503) else json(list(video("aaaaaaaaaaa"))) }; assertEquals(1, api().popular("IN", null).videos.size); assertEquals(2, asked.size) }
    @Test fun `broken and empty answers`() { answer = { json("{\"items\": [") }; assertEquals(VideoProblem.UNEXPECTED, problem { api().popular("IN", null) }); answer = { json("{}") }; runBlocking { assertTrue(api().popular("IN", null).videos.isEmpty()) } }
    @Test fun `no connection`() { val a = api(); server.close(); assertEquals(VideoProblem.NETWORK, problem { a.popular("IN", null) }) }

    private fun labels(items: (String, String?) -> MockResponse) { answer = { r ->
        when (r.url.encodedPath.substringAfterLast('/')) {
            "channels" -> json(list(*r.q("id")!!.split(',').map { """{"id":"$it","snippet":{"title":"C $it"},"contentDetails":{"relatedPlaylists":{"uploads":"UU${it.drop(2)}"}}}""" }.toTypedArray()))
            "playlistItems" -> items(r.q("playlistId")!!, r.q("pageToken"))
            else -> json(list(*r.q("id")!!.split(',').map { id -> when (id.first()) { 's' -> video(id, duration = "PT45S"); 'g' -> video(id, category = "20"); 't' -> video(id, extra = ",\"defaultAudioLanguage\":\"ta\""); 'e' -> video(id, status = ",\"embeddable\":false"); else -> video(id) } }.toTypedArray()))
        }
    } }
    private fun items(vararg ids: String, next: String? = null) = json(list(*ids.map { """{"contentDetails":{"videoId":"$it"}}""" }.toTypedArray(), next = next))

    @Test fun `a language shelf mixes its labels without any search`() = runBlocking {
        val own = Curated.labels.getValue(LanguageFilter.HINDI).map { "UU" + it.id.drop(2) }; assertTrue(own.size >= 2)
        labels { list, page -> val n = own.indexOf(list); if (page == null) items("v$n-1", "s$n", "g$n", "t$n", "e$n", "v$n-2", next = if (n == 0) "P2" else null) else items("w$n") }
        val source = YouTubeHomeDataSource(api()); val p = source.section(HomeSectionType.HINDI, "IN")
        assertEquals("turn by turn; without shorts, other categories, other languages and videos that can't be embedded", own.indices.map { "v$it-1" } + own.indices.map { "v$it-2" }, p.videos.map { it.id })
        assertEquals(0, calls("search")); assertEquals(1, calls("channels")); assertEquals(1, calls("videos"))
        assertEquals((listOf("P2") + own.drop(1).map { "-" }).joinToString(","), p.next)
        assertEquals(listOf("w0"), source.section(HomeSectionType.HINDI, "IN", p.next).videos.map { it.id }); assertEquals("only the label that has more", own.size + 1, calls("playlistItems")); assertEquals(1, calls("channels"))
    }

    @Test fun `one closed channel doesn't empty the shelf`() = runBlocking {
        val own = Curated.labels.getValue(LanguageFilter.TAMIL).map { "UU" + it.id.drop(2) }
        labels { list, _ -> if (list == own[0]) error(404, "playlistNotFound") else items("v" + own.indexOf(list)) }
        assertEquals(own.size - 1, YouTubeHomeDataSource(api()).section(HomeSectionType.TAMIL, "IN").videos.size)
        labels { _, _ -> error(404, "playlistNotFound") }; assertEquals(VideoProblem.NOT_FOUND, try { YouTubeHomeDataSource(api()).section(HomeSectionType.TAMIL, "IN"); null } catch (e: VideoException) { e.problem })
    }

    @Test fun `labels that are only busy are not taken for empty`() = runBlocking {
        val own = Curated.labels.getValue(LanguageFilter.TELUGU).map { "UU" + it.id.drop(2) }; var broken = true
        labels { list, page -> if (list == own[0] && broken) json("", 503) else if (page == null) items("v" + own.indexOf(list), next = "P2") else items("w" + own.indexOf(list)) }
        val s = YouTubeHomeDataSource(api()); assertEquals("better an error than a short answer kept for hours", VideoProblem.BUSY, try { s.section(HomeSectionType.TELUGU, "IN"); null } catch (e: VideoException) { e.problem })
        broken = false; val first = s.section(HomeSectionType.TELUGU, "IN"); broken = true; val second = s.section(HomeSectionType.TELUGU, "IN", first.next); assertEquals(own.size - 1, second.videos.size); assertEquals("asked again later", "P2", second.next!!.substringBefore(',')); broken = false; assertEquals(listOf("w0"), s.section(HomeSectionType.TELUGU, "IN", second.next).videos.map { it.id })
    }
    @Test fun `a lost connection on the next page is an error and no end`() { val own = Curated.labels.getValue(LanguageFilter.TELUGU).size; labels { _, _ -> json("", 503) }; val s = YouTubeHomeDataSource(api()); assertEquals(VideoProblem.BUSY, problem { s.section(HomeSectionType.TELUGU, "IN", (listOf("P2") + List(own - 1) { "-" }).joinToString(",")) }) }
    @Test fun `teasers at the top don't empty a shelf`() = runBlocking { labels { _, page -> if (page == null) items("s1", next = "P2") else items("v1") }; assertEquals("v1", YouTubeHomeDataSource(api()).section(HomeSectionType.KANNADA, "IN").videos.first().id) }
    @Test fun `failed details don't cost a second search`() = runBlocking {
        var broken = true; answer = { r -> if (r.url.encodedPath.endsWith("search")) json("""{"items":[{"id":{"videoId":"aaaaaaaaaaa"}}]}""") else if (broken) json("", 503) else json(list(video("aaaaaaaaaaa"))) }
        val s = YouTubeHomeDataSource(api()); assertEquals(VideoProblem.BUSY, try { s.search("a", "IN", null, null); null } catch (e: VideoException) { e.problem }); broken = false; assertEquals(1, s.search("a", "IN", null, null).videos.size); assertEquals(1, calls("search"))
    }

    @Test fun `channels and playlists are found by name with one search each`() = runBlocking {
        answer = { r -> when (r.url.encodedPath.substringAfterLast('/')) { "search" -> json("""{"items":[{"id":{"${r.q("type")}Id":"X1"}},{"id":{"${r.q("type")}Id":"X2"}}]}"""); else -> json(list("""{"id":"X2","snippet":{"title":"Two"},"contentDetails":{"itemCount":4}}""", """{"id":"X1","snippet":{"title":"One"},"contentDetails":{"itemCount":3}}""")) } }
        val s = YouTubeHomeDataSource(api()); assertEquals(listOf("One", "Two"), s.searchChannels("zee").map { it.title }); assertEquals(listOf("One", "Two"), s.searchPlaylists("zee").map { it.title }); assertEquals(2, calls("search")); assertEquals(listOf("channel", "playlist"), asked.filter { it.url.encodedPath.endsWith("search") }.map { it.q("type") })
    }
    @Test fun `every language has channels and a search and no channel is listed twice`() {
        val all = LanguageFilter.entries.flatMap { l -> Curated.labels.getValue(l).also { assertTrue("$l", it.size >= 2) } }
        (all + Curated.artists).forEach { assertTrue("${it.name}: ${it.id}", Regex("UC[A-Za-z0-9_-]{22}").matches(it.id)) }
        assertEquals(all.size, all.distinctBy { it.id }.size); assertEquals(Curated.artists.size, Curated.artists.distinctBy { it.id }.size); assertTrue("one request holds 50 ids", all.size <= 50 && Curated.artists.size <= 50)
        val s = YouTubeHomeDataSource(api()); LanguageFilter.entries.forEach { assertFalse(s.query(HomeSectionType.of(it)).isNullOrBlank()) }
    }
}
