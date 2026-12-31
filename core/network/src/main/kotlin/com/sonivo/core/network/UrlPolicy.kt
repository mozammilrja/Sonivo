package com.sonivo.core.network

import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.URI
import java.net.UnknownHostException
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class UnsafeUrlException(message: String) : IOException(message)

/**
 * Which addresses the app may contact. Addresses come from feeds and directories anyone can write to, so only HTTPS to public hosts
 * is allowed: no other scheme, no embedded passwords and nothing inside the listener's own network.
 * [testHost] is the one exception for local test servers; release builds leave it empty.
 */
class UrlPolicy(private val testHost: String = "", private val names: Dns = Dns.SYSTEM, private val ticks: () -> Long = { System.nanoTime() / 1_000_000 }) {
    fun check(url: String): HttpUrl = check(url.trim().toHttpUrlOrNull() ?: throw UnsafeUrlException("Not a web address"))

    fun check(url: HttpUrl): HttpUrl {
        if (testHost.isNotEmpty() && url.host == testHost) return url
        if (!url.isHttps) throw UnsafeUrlException("Only secure (HTTPS) addresses are allowed")
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) throw UnsafeUrlException("Addresses with a password are not allowed")
        if (url.host == "localhost" || url.host.endsWith(".localhost") || url.host.endsWith(".local") || url.host.endsWith(".internal") || '.' !in url.host && ':' !in url.host) throw UnsafeUrlException("Addresses in a local network are not allowed")
        if (url.host.matches(Regex("[0-9.]+"))) {
            // Read here instead of by InetAddress, which would send a malformed number to the name server.
            val parts = url.host.split('.').map { it.toIntOrNull() ?: -1 }
            if (parts.size != 4 || parts.any { it !in 0..255 }) throw UnsafeUrlException("Not a valid address")
            if (!isPublic(InetAddress.getByAddress(ByteArray(4) { parts[it].toByte() }))) throw UnsafeUrlException("Addresses in a local network are not allowed")
        } else if (':' in url.host && !isPublic(InetAddress.getByName(url.host))) throw UnsafeUrlException("Addresses in a local network are not allowed")
        return url
    }

    fun isAllowed(url: String?) = url != null && try { check(url); true } catch (_: IOException) { false }

    /** Many feeds still say http:// although the host also speaks HTTPS. Null when the address can't be used. */
    fun secured(url: String?): String? {
        val u = url?.trim().orEmpty()
        val https = if (testHost.isNotEmpty() && u.toHttpUrlOrNull()?.host == testHost) u else if (u.startsWith("http://", true)) "https://" + u.substring(7) else u
        return https.takeIf(::isAllowed)
    }

    private class Known(val addresses: List<InetAddress>, val at: Long)
    private val known = java.util.concurrent.ConcurrentHashMap<String, Known>()
    private val lookups by lazy { java.util.concurrent.Executors.newCachedThreadPool { Thread(it, "names").apply { isDaemon = true } } }

    /** A public name may still point into the local network, so the resolved addresses are checked too. */
    private fun ask(hostname: String): List<InetAddress> {
        val all = names.lookup(hostname)
        if (hostname == testHost || isProxy(hostname)) return all
        return all.filter(::isPublic).ifEmpty { throw UnknownHostException("$hostname has no public address") }
    }

    /**
     * Home routers lose a name lookup now and then, which costs 5 to 15 seconds. A name that worked today gets three seconds for a new
     * answer; after that its last public address has to do. A new answer always wins, so a change of network is noticed.
     */
    val dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val old = known[hostname]?.takeIf { ticks() - it.at < DAY_MS }
            val new = if (old == null) ask(hostname) else try { lookups.submit(java.util.concurrent.Callable { ask(hostname) }).get(PATIENCE_MS, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: java.util.concurrent.TimeoutException) { return old.addresses } catch (_: java.util.concurrent.ExecutionException) { return old.addresses } catch (e: InterruptedException) { throw java.io.InterruptedIOException("Interrupted").initCause(e) as IOException }
            if (known.size > 200) known.clear()
            known[hostname] = Known(new, ticks())
            return new
        }
    }

    /** Company and school networks route everything through a proxy, which itself has a local address. */
    private fun isProxy(host: String) = try {
        ProxySelector.getDefault()?.select(URI("https://example.com/")).orEmpty().any { (it.address() as? InetSocketAddress)?.hostString == host }
    } catch (_: RuntimeException) { false }

    companion object {
        private const val PATIENCE_MS = 3_000L
        private const val DAY_MS = 24 * 3_600_000L
        private val NAT64 = listOf(0, 0x64, 0xff, 0x9b, 0, 0, 0, 0, 0, 0, 0, 0)
        private val NAT64_LOCAL = listOf(0, 0x64, 0xff, 0x9b, 0, 1)
        fun isPublic(a: InetAddress): Boolean {
            if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return false
            val b = a.address.map { it.toInt() and 0xff }
            // 198.18.0.0/15 stays allowed: VPN and ad-block apps answer every name with an address from there.
            if (a !is Inet6Address) return !(b[0] == 0 || b[0] == 100 && b[1] in 64..127 || b[0] >= 240 || b[0] == 192 && b[1] == 0 && b[2] == 0)
            fun inner(from: Int) = isPublic(InetAddress.getByAddress(ByteArray(4) { b[from + it].toByte() }))
            return when {
                b[0] and 0xfe == 0xfc -> false
                // Addresses that carry an IPv4 address are as public as that one. Networks without IPv4 need the first kind.
                b.subList(0, 12) == NAT64 -> inner(12)
                b.subList(0, 6) == NAT64_LOCAL -> false
                b[0] == 0x20 && b[1] == 0x02 -> inner(2)
                else -> true
            }
        }
    }
}
