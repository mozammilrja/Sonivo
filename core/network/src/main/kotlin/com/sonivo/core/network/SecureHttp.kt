package com.sonivo.core.network

import com.sonivo.core.model.CatalogException
import java.io.IOException
import java.nio.charset.Charset
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer

object SecureHttp {
    /** Names the version, so a source can tell a faulty release from a fixed one. Checked against versionName by scripts/verify-release.sh. */
    const val USER_AGENT = "Sonivo/1.3.0 (Android)"

    /** Checks every request and every hop of a redirect. */
    fun client(policy: UrlPolicy): OkHttpClient {
        val guard = Interceptor { chain -> policy.check(chain.request().url); chain.proceed(chain.request()) }
        return OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).dns(policy.dns).addInterceptor { follow(it, policy) }.addNetworkInterceptor(guard)
            .connectTimeout(Duration.ofSeconds(15)).readTimeout(Duration.ofSeconds(20)).build()
    }

    /** OkHttp would connect to the target of a redirect before anybody can object, so redirects are followed here. */
    private fun follow(chain: Interceptor.Chain, policy: UrlPolicy): Response {
        var request = chain.request()
        repeat(MAX_REDIRECTS) {
            policy.check(request.url)
            val r = chain.proceed(request)
            val target = r.takeIf { it.code in REDIRECTS }?.header("Location")?.let(request.url::resolve)
            // Never from a secure to an insecure address: the caller sees the unfinished answer.
            if (target == null || target.scheme != request.url.scheme) return r
            r.close()
            request = request.newBuilder().url(target).apply { if (target.host != request.url.host || target.port != request.url.port) removeHeader("Authorization") }.build()
        }
        throw java.net.ProtocolException("Too many redirects")
    }
    private val REDIRECTS = setOf(301, 302, 303, 307, 308)
    private const val MAX_REDIRECTS = 10

    /** For covers: anybody can write a feed, so a picture that never ends, or is none, must not fill memory or disk. */
    fun imageClient(base: OkHttpClient, maxBytes: Long = 10_000_000): OkHttpClient = base.newBuilder().callTimeout(Duration.ofMinutes(5)).addInterceptor { chain -> // sees the unpacked bytes
        val r = chain.proceed(chain.request())
        val type = r.body.contentType()
        if (r.isSuccessful && (type?.subtype == "html" || type?.subtype == "xhtml+xml" || type?.type == "audio" || type?.type == "video" || type?.subtype == "json" || r.body.contentLength() > maxBytes)) { r.close(); throw IOException("Not a usable picture") }
        val source = r.body.source()
        r.newBuilder().body(object : okio.ForwardingSource(source) {
            private var read = 0L
            override fun read(sink: okio.Buffer, byteCount: Long): Long = super.read(sink, byteCount).also { if (it > 0) { read += it; if (read > maxBytes) throw IOException("The picture is too large") } }
        }.buffer().asResponseBody(type, r.body.contentLength())).build()
    }.build()

    /** For audio: an error page or a login form must never reach the player as if it were sound. */
    fun audioClient(base: OkHttpClient): OkHttpClient = base.newBuilder().addNetworkInterceptor { chain ->
        val r = chain.proceed(chain.request())
        val type = r.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase()
        if (r.isSuccessful && (type == "text/html" || type == "application/json" || type == "application/xhtml+xml" || type.startsWith("image/"))) { r.close(); throw UnexpectedContentException(type) }
        r
    }.build()
}

class UnexpectedContentException(type: String) : IOException("Expected audio, got $type")

/** The source answered, but can't serve this right now. */
class BusyException(message: String) : CatalogException(message)

/**
 * Small text requests of one provider: a pause between them, at most [parallel] at once, limited in size and time, and cancellable
 * even while a slow server is still sending.
 */
class ProviderHttp(client: OkHttpClient, private val policy: UrlPolicy, private val pauseMs: Long = 250, parallel: Int = 1, timeoutMs: Long = 15_000) {
    private val client = client.newBuilder().callTimeout(Duration.ofMillis(timeoutMs)).build()
    private val slots = Semaphore(parallel)
    private val pacing = Mutex()
    private var last = 0L

    class Answer(val bytes: ByteArray, val charset: Charset?)

    suspend fun get(url: HttpUrl, accept: String = "application/json", maxBytes: Long = 8_000_000): String = fetch(url, accept, maxBytes).let { String(it.bytes, it.charset ?: Charsets.UTF_8) }

    suspend fun fetch(url: HttpUrl, accept: String, maxBytes: Long): Answer {
        policy.check(url)
        val request = Request.Builder().url(url).header("Accept", accept).header("User-Agent", SecureHttp.USER_AGENT).build()
        repeat(2) { attempt ->
            val r = slots.withPermit {
                pacing.withLock { delay((last + pauseMs - System.nanoTime() / 1_000_000).coerceIn(0, pauseMs)); last = System.nanoTime() / 1_000_000 }
                // The first request after a while often dies with a lost name lookup; the second one then finds the name.
                try { client.newCall(request).read(maxBytes) } catch (e: Unanswered) { if (attempt == 0) null else throw e.reason }
            }
            if (r == null) return@repeat
            when (r.code) {
                in 200..299 -> return Answer(r.body, r.charset)
                401, 403 -> throw CatalogException("Access was refused")
                404, 410 -> throw CatalogException("This is no longer available at the source")
                429, 503 -> if (attempt == 1 || r.retryAfter > 5) throw BusyException("The source is busy, please try again later") else delay(r.retryAfter * 1000)
                in 300..399 -> throw CatalogException("The source redirects to an unsafe address")
                else -> throw IOException("HTTP ${r.code}")
            }
        }
        throw IOException("No answer")
    }
}

/** Nothing at all came back, unlike a transfer that broke off. */
private class Unanswered(val reason: IOException) : IOException(reason)

/** One JSON request whose error answers matter too. Returns status and text; an answer over [maxBytes] is refused. */
suspend fun OkHttpClient.ask(request: Request, maxBytes: Long = 4_000_000): Pair<Int, String> = try { newCall(request).read(maxBytes, keepErrors = true).let { it.code to String(it.body, Charsets.UTF_8) } } catch (e: Unanswered) { throw e.reason }

private class Reply(val code: Int, val body: ByteArray, val charset: Charset?, val retryAfter: Long)

/** Reads the whole answer before resuming, so that cancelling also ends a transfer that never finishes. */
private suspend fun Call.read(maxBytes: Long, keepErrors: Boolean = false): Reply = suspendCancellableCoroutine { c ->
    c.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (c.isActive) c.resumeWith(Result.failure(if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.io.InterruptedIOException) Unanswered(e) else e)) }
        override fun onResponse(call: Call, response: Response) {
            val result = runCatching {
                response.use { r ->
                    val type = r.body.contentType()
                    if (!r.isSuccessful && !keepErrors) return@use Reply(r.code, ByteArray(0), null, r.header("Retry-After")?.toLongOrNull() ?: 2)
                    if (type?.type == "audio" || type?.type == "video") throw CatalogException("This address is a recording or station, not a list")
                    val source = r.body.source()
                    if (source.request(maxBytes + 1)) throw CatalogException("The answer is too large")
                    Reply(r.code, source.readByteArray(), type?.charset(), r.header("Retry-After")?.toLongOrNull() ?: 0)
                }
            }
            if (c.isActive) c.resumeWith(result)
        }
    })
}
