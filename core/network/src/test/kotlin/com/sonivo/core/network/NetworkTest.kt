package com.sonivo.core.network

import com.sonivo.core.model.CatalogException
import java.net.InetAddress
import kotlinx.coroutines.*
import mockwebserver3.*
import okhttp3.HttpUrl
import okhttp3.Request
import org.junit.*
import org.junit.Assert.*

class NetworkTest {
    private val policy = UrlPolicy()
    private val server = MockWebServer()
    private val local = UrlPolicy("localhost")
    @Before fun up() = server.start()
    @After fun down() = server.close()
    private fun url(p: String): HttpUrl = server.url(p).newBuilder().host("localhost").build()
    private fun http(pause: Long = 0) = ProviderHttp(SecureHttp.client(local), local, pause)

    @Test fun `only public https addresses pass`() {
        listOf("https://archive.org/x", "https://stream.example.com:8000/live", "https://8.8.8.8/a").forEach { assertTrue(it, policy.isAllowed(it)) }
        listOf("http://archive.org/x", "ftp://a.org/x", "file:///etc/passwd", "javascript:alert(1)", "content://x", "https://user:pw@a.org/", "https://localhost/", "https://127.0.0.1/", "https://10.0.0.5/", "https://192.168.1.1/", "https://172.16.3.4/", "https://169.254.169.254/latest", "https://100.64.0.1/", "https://[::1]/", "https://[fc00::1]/", "https://router/", "https://nas.local/", "https://300.1.1.1/", "https://1.2.3/", "https://1.2.3.400/", "https://[::ffff:192.168.1.1]/", "", null).forEach { assertFalse("$it", policy.isAllowed(it)) }
    }
    @Test fun `old http links are upgraded, not trusted`() { assertEquals("https://a.org/x.mp3", policy.secured("http://a.org/x.mp3")); assertNull(policy.secured("http://192.168.0.2/x.mp3")); assertNull(policy.secured("rtsp://a.org/x")) }
    @Test fun `addresses that carry another one are as public as that`() {
        listOf("64:ff9b::a01:101", "64:ff9b::7f00:1", "64:ff9b:1::1", "2002:a01:101::1", "2002:c0a8:101::", "192.0.0.8").forEach { assertFalse(it, UrlPolicy.isPublic(java.net.InetAddress.getByName(it))) }
        listOf("64:ff9b::808:808", "2002:808:808::1", "2606:4700::1111", "192.0.2.1", "198.18.0.1").forEach { assertTrue(it, UrlPolicy.isPublic(java.net.InetAddress.getByName(it))) }
    }
    @Test fun `pictures have a limit and must be pictures`() {
        val c = SecureHttp.imageClient(okhttp3.OkHttpClient(), maxBytes = 1_000); fun get(b: mockwebserver3.MockResponse) = runCatching { server.enqueue(b); c.newCall(okhttp3.Request.Builder().url(server.url("/p")).build()).execute().use { it.body.bytes().size } }
        fun answer(type: String, n: Int, chunked: Boolean = false) = mockwebserver3.MockResponse.Builder().addHeader("Content-Type", type).let { b -> okio.Buffer().write(ByteArray(n)).let { if (chunked) b.chunkedBody(it, 100) else b.body(it) } }.build()
        assertEquals(900, get(answer("image/png", 900)).getOrThrow()); assertEquals(900, get(answer("application/octet-stream", 900, true)).getOrThrow())
        assertTrue(get(answer("image/png", 1_100)).isFailure); assertTrue("without a stated length", get(answer("image/png", 5_000, true)).isFailure); assertTrue(get(answer("text/html", 10)).isFailure); assertEquals("some servers know no pictures", 10, get(answer("text/plain", 10)).getOrThrow())
        val packed = okio.Buffer().also { b -> okio.GzipSink(b).use { it.write(okio.Buffer().write(ByteArray(50_000)), 50_000) } }; assertTrue(packed.size < 1_000)
        assertTrue("packed small, unpacked large", get(mockwebserver3.MockResponse.Builder().addHeader("Content-Type", "image/png").addHeader("Content-Encoding", "gzip").body(packed).build()).isFailure)
    }
    @Test fun `private addresses are recognised`() { listOf("10.1.1.1", "127.0.0.1", "0.0.0.0", "100.100.0.1", "fd12::1", "fe80::1", "255.255.255.255").forEach { assertFalse(it, UrlPolicy.isPublic(InetAddress.getByName(it))) }; assertTrue(UrlPolicy.isPublic(InetAddress.getByName("2606:4700::1111"))) }
    @Test fun `a redirect to an unsafe address is refused`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "http://127.0.0.1:${server.port}/secret").build()); server.enqueue(MockResponse(200, body = "secret"))
        assertThrows(UnsafeUrlException::class.java) { runBlocking { http().get(url("/a")) } }; assertEquals(1, server.requestCount)
    }
    @Test fun `redirects are followed and checked before connecting`() = runBlocking {
        fun to(l: String) = MockResponse.Builder().code(302).addHeader("Location", l).build()
        server.enqueue(to("/b?x=1")); server.enqueue(MockResponse(200, body = "there")); assertEquals("there", http().get(url("/a"))); assertEquals(2, server.requestCount)
        repeat(12) { server.enqueue(to("/loop")) }; assertThrows(java.net.ProtocolException::class.java) { runBlocking { http().get(url("/a")) } }; Unit
    }
    @Test fun `web pages never count as audio`() {
        val client = SecureHttp.audioClient(SecureHttp.client(local)); fun open(type: String) { server.enqueue(MockResponse.Builder().addHeader("Content-Type", type).body("x").build()); client.newCall(Request.Builder().url(url("/s")).build()).execute().close() }
        open("audio/mpeg"); open("application/octet-stream"); open("application/vnd.apple.mpegurl"); assertThrows(UnexpectedContentException::class.java) { open("text/html; charset=utf-8") }; assertThrows(UnexpectedContentException::class.java) { open("application/json") }
    }
    @Test fun `errors, size limit and waiting`() = runBlocking {
        server.enqueue(MockResponse(404)); assertThrows(CatalogException::class.java) { runBlocking { http().get(url("/")) } }
        server.enqueue(MockResponse(200, body = "x".repeat(2000))); assertThrows(CatalogException::class.java) { runBlocking { http().get(url("/"), maxBytes = 1000) } }
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "0").build()); server.enqueue(MockResponse(200, body = "ok")); assertEquals("ok", http().get(url("/")))
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "3600").build()); assertThrows(CatalogException::class.java) { runBlocking { http().get(url("/")) } }; Unit
    }
    @Test fun `an endless answer ends with its time limit or when cancelled`() = runBlocking {
        repeat(2) { server.enqueue(MockResponse.Builder().body("x".repeat(100_000)).throttleBody(10, 200, java.util.concurrent.TimeUnit.MILLISECONDS).build()) }
        var t = System.nanoTime(); assertThrows(java.io.IOException::class.java) { runBlocking { ProviderHttp(SecureHttp.client(local), local, 0, timeoutMs = 800).get(url("/")) } }; assertTrue((System.nanoTime() - t) / 1_000_000 < 3_000)
        t = System.nanoTime(); assertNull(withTimeoutOrNull(500) { http().get(url("/")) }); assertTrue((System.nanoTime() - t) / 1_000_000 < 2_000)
        server.enqueue(MockResponse.Builder().addHeader("Content-Type", "audio/mpeg").body("x").build()); assertThrows(CatalogException::class.java) { runBlocking { http().get(url("/")) } }; Unit
    }
    @Test fun `requests keep their distance`() = runBlocking { repeat(3) { server.enqueue(MockResponse(200, body = "x")) }; val h = http(150); val t = System.nanoTime(); (1..3).map { async(Dispatchers.IO) { h.get(url("/")) } }.awaitAll(); assertTrue((System.nanoTime() - t) / 1_000_000 >= 300) }

    @Test fun `a lost name lookup uses the address from before, but never one inside the home`() {
        var now = 0L; var answer: List<java.net.InetAddress>? = listOf(java.net.InetAddress.getByName("93.184.216.34")); var slow = 0L
        val p = UrlPolicy(names = { Thread.sleep(slow); answer ?: throw java.net.UnknownHostException(it) }, ticks = { now }); assertEquals(1, p.dns.lookup("a.example").size)
        answer = listOf(java.net.InetAddress.getByName("93.184.216.35")); assertEquals("a new answer wins", "93.184.216.35", p.dns.lookup("a.example").single().hostAddress)
        slow = 6_000; val t = System.nanoTime(); assertEquals(1, p.dns.lookup("a.example").size); assertTrue((System.nanoTime() - t) / 1_000_000 < 5_000); slow = 0
        answer = listOf(java.net.InetAddress.getByName("10.0.0.1")); assertEquals("a login page doesn't replace it", "93.184.216.35", p.dns.lookup("a.example").single().hostAddress)
        answer = null; now = 25 * 3_600_000L; assertThrows(java.net.UnknownHostException::class.java) { p.dns.lookup("a.example") }
        answer = listOf(java.net.InetAddress.getByName("192.168.1.1")); assertThrows(java.net.UnknownHostException::class.java) { p.dns.lookup("b.example") }
    }
}
