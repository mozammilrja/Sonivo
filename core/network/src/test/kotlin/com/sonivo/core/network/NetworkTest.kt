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
}
