package com.sonivo.core.network

import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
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
class UrlPolicy(private val testHost: String = "") {
    fun check(url: String): HttpUrl = check(url.trim().toHttpUrlOrNull() ?: throw UnsafeUrlException("Not a web address"))

    fun check(url: HttpUrl): HttpUrl {
        if (testHost.isNotEmpty() && url.host == testHost) return url
        if (!url.isHttps) throw UnsafeUrlException("Only secure (HTTPS) addresses are allowed")
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) throw UnsafeUrlException("Addresses with a password are not allowed")
        if (url.host == "localhost" || url.host.endsWith(".localhost") || url.host.endsWith(".local") || url.host.endsWith(".internal") || '.' !in url.host && ':' !in url.host) throw UnsafeUrlException("Addresses in a local network are not allowed")
        if (url.host.matches(Regex("[0-9.]+")) || ':' in url.host) InetAddress.getByName(url.host).let { if (!isPublic(it)) throw UnsafeUrlException("Addresses in a local network are not allowed") }
        return url
    }

    fun isAllowed(url: String?) = url != null && try { check(url); true } catch (_: UnsafeUrlException) { false }

    /** Many feeds still say http:// although the host also speaks HTTPS. Null when the address can't be used. */
    fun secured(url: String?): String? {
        val u = url?.trim().orEmpty()
        val https = if (testHost.isNotEmpty() && u.toHttpUrlOrNull()?.host == testHost) u else if (u.startsWith("http://", true)) "https://" + u.substring(7) else u
        return https.takeIf(::isAllowed)
    }

    /** A public name may still point into the local network, so the resolved addresses are checked too. */
    val dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = Dns.SYSTEM.lookup(hostname)
            if (hostname == testHost) return all
            return all.filter(::isPublic).ifEmpty { throw UnknownHostException("$hostname has no public address") }
        }
    }

    companion object {
        fun isPublic(a: InetAddress): Boolean {
            if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return false
            val b = a.address.map { it.toInt() and 0xff }
            return if (a is Inet6Address) b[0] and 0xfe != 0xfc else !(b[0] == 0 || b[0] == 100 && b[1] in 64..127 || b[0] >= 240)
        }
    }
}
