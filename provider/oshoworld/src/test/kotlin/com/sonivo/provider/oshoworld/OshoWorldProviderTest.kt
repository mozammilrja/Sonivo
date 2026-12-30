package com.sonivo.provider.oshoworld

import com.sonivo.core.model.*
import java.io.IOException
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.*
import org.junit.Assert.*

class OshoWorldProviderTest {
    private val server = MockWebServer()
    private lateinit var provider: OshoWorldProvider
    private var status = 200
    private val token = mutableListOf<String?>()

    private fun answer(r: RecordedRequest): String? = when (r.url.encodedPath) {
        "/feed/audio/series-home/hindi" -> if (r.url.queryParameter("page") == "1") """{"total":2,"items":[{"slug":"adhyatam","title":"Adhyatam Upanishad (अध्यात्म उपनिषद्)","image":"uploads/a.jpg","count":3,"unknown":1}]}""" else """{"total":2,"items":[]}"""
        "/feed/audio/series-home/english" -> r.url.queryParameter("page")!!.toInt().let { p -> """{"total":3,"items":[${if (p <= 3) """{"slug":"bird-$p","title":"A Bird on the Wing","image":null,"count":11}""" else ""}]}""" }
        "/feed/audio/series/adhyatam" -> {
            val rows = listOf("""{"slug":"a-1","title":"One","duration":"01:56:17","audio_index":1,"file":"/media/One%201.mp3"}""", """{"slug":"a-2","title":"Two","duration":"bad","audio_index":2,"file":"https://evil.example/x.mp3"}""", """{"slug":"a-3","title":"Three","audio_index":3,"file":null}""")
            val page = if (r.url.queryParameter("page") == "1") rows.take(2) else rows.drop(2)
            """{"total":3,"categoryData":{"slug":"adhyatam","title":"Adhyatam","language":"hindi"},"listData":[${page.joinToString(",")}]}"""
        }
        "/feed/audio/item/a-1" -> """{"slug":"a-1","title":"One","file":"/media/fresh.mp3"}"""
        "/feed/audio/series/broken" -> "<html>"
        else -> null
    }

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse { token += request.headers["Authorization"]; if (status != 200) return MockResponse(status); return answer(request)?.let { MockResponse(200, body = it) } ?: MockResponse(404) }
        }
        server.start()
        provider = create()
    }
    @After fun tearDown() = server.close()
    private fun create(downloads: Boolean = false) = OshoWorldProvider(OkHttpClient(), OshoWorldProvider.Config(server.url("/feed").toString(), server.url("/").toString(), downloads, "secret"))

    @Test fun `the longer language is loaded completely`() = runBlocking {
        val all = mutableListOf<AudioSeries>(); var p = 0
        do { val r = provider.getSeriesPage(p++); all += r.items } while (r.hasMore)
        assertEquals(4, provider.home().series.size); assertEquals(listOf("adhyatam", "bird-1", "bird-2", "bird-3"), all.map { it.id }); assertEquals(ContentLanguage.HINDI, all[0].language); assertEquals(server.url("/uploads/a.jpg").toString(), all[0].artworkUrl)
        assertEquals("https://oshoworld.com/adhyatam", all[0].sourceUrl); assertTrue(token.all { it == "Bearer secret" })
    }

    @Test fun `tracks come from all pages and foreign hosts are refused`() = runBlocking {
        val t = provider.tracks("adhyatam")
        assertEquals(listOf(1, 2, 3), t.map { it.number }); assertEquals(6_977_000, t[0].durationMs); assertEquals(0, t[1].durationMs)
        assertEquals(listOf(true, false, false), t.map { it.available })
        assertEquals(server.url("/media/One%201.mp3").toString(), (provider.resolveStream("a-1") as StreamResult.Available).url)
    }

    @Test fun `downloads need permission`() = runBlocking {
        assertFalse((provider.resolveStream("a-1") as StreamResult.Available).downloadable)
        assertTrue((create(true).resolveStream("a-1") as StreamResult.Available).downloadable)
    }

    @Test fun `failures are distinguished`() = runBlocking {
        assertNull(provider.series("missing"))
        assertThrows(CatalogException::class.java) { runBlocking { provider.tracks("broken") } }
        status = 403; assertThrows(CatalogException::class.java) { runBlocking { provider.getSeriesPage(0) } }
        status = 500; assertThrows(IOException::class.java) { runBlocking { provider.getSeriesPage(0) } }
        val off = OshoWorldProvider(OkHttpClient(), OshoWorldProvider.Config(""))
        assertTrue(off.access is ProviderAccess.Blocked); assertEquals(ProviderAccess.Ready, provider.access);
        assertEquals(OshoWorldProvider.NOT_CONFIGURED, assertThrows(CatalogException::class.java) { runBlocking { off.getSeriesPage(0) } }.message)
    }
}
