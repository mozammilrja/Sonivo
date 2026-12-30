package com.sonivo.core.network

import com.sonivo.core.model.CatalogException
import java.io.IOException
import java.time.Duration
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

object SecureHttp {
    const val USER_AGENT = "Sonivo/1.0 (Android)"

    /** Checks every request and every hop of a redirect. */
    fun client(policy: UrlPolicy): OkHttpClient {
        val guard = Interceptor { chain -> policy.check(chain.request().url); chain.proceed(chain.request()) }
        return OkHttpClient.Builder().followSslRedirects(false).dns(policy.dns).addInterceptor(guard).addNetworkInterceptor(guard)
            .connectTimeout(Duration.ofSeconds(15)).readTimeout(Duration.ofSeconds(20)).build()
    }

    /** For audio: an error page or a login form must never reach the player as if it were sound. */
    fun audioClient(base: OkHttpClient): OkHttpClient = base.newBuilder().addNetworkInterceptor { chain ->
        val r = chain.proceed(chain.request())
        val type = r.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase()
        if (r.isSuccessful && (type == "text/html" || type == "application/json" || type == "application/xhtml+xml" || type.startsWith("image/"))) { r.close(); throw UnexpectedContentException(type) }
        r
    }.build()
}

class UnexpectedContentException(type: String) : IOException("Expected audio, got $type")

/** Small text requests of one provider: one after another with a pause, limited in size, cancellable. */
class ProviderHttp(private val client: OkHttpClient, private val policy: UrlPolicy, private val pauseMs: Long = 250) {
    private val lock = Mutex()
    private var last = 0L

    suspend fun get(url: HttpUrl, accept: String = "application/json", maxBytes: Long = 8_000_000): String {
        policy.check(url)
        val request = Request.Builder().url(url).header("Accept", accept).header("User-Agent", SecureHttp.USER_AGENT).build()
        repeat(2) { attempt ->
            val response = lock.withLock {
                delay((last + pauseMs - System.nanoTime() / 1_000_000).coerceIn(0, pauseMs))
                try { client.newCall(request).await() } finally { last = System.nanoTime() / 1_000_000 }
            }
            response.use { r ->
                if (r.isSuccessful) return withContext(Dispatchers.IO) {
                    val source = r.body.source()
                    if (source.request(maxBytes + 1)) throw CatalogException("The answer is too large")
                    source.readString(r.body.contentType()?.charset() ?: Charsets.UTF_8)
                }
                when (r.code) {
                    401, 403 -> throw CatalogException("Access was refused")
                    404, 410 -> throw CatalogException("This is no longer available at the source")
                    429, 503 -> { val wait = r.header("Retry-After")?.toLongOrNull() ?: 2; if (attempt == 1 || wait > 5) throw CatalogException("The source is busy, please try again later") else delay(wait * 1000) }
                    in 300..399 -> throw CatalogException("The source redirects to an unsafe address")
                    else -> throw IOException("HTTP ${r.code}")
                }
            }
        }
        throw IOException("No answer")
    }
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { c ->
    c.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (c.isActive) c.resumeWithException(e) }
        override fun onResponse(call: Call, response: Response) { c.resume(response) { _, r, _ -> r.close() } }
    })
}
