package com.sonivo.provider.online

import com.sonivo.core.model.CatalogException
import com.sonivo.core.model.Durations
import com.sonivo.core.model.StreamType
import com.sonivo.core.network.UrlPolicy
import java.io.StringReader
import java.nio.charset.Charset
import java.security.MessageDigest
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

data class Episode(val id: String, val title: String, val url: String?, val durationMs: Long, val publishedAt: Long, val artwork: String?, val streamType: StreamType)
data class ParsedFeed(val title: String, val author: String, val description: String, val artwork: String?, val website: String?, val language: String, val copyright: String, val episodes: List<Episode>, val next: String?)

/** RSS 2.0 with iTunes tags, and Atom. Feeds are untrusted: document types and external entities are refused. */
object FeedParser {
    /** The encoding comes from the byte order mark, the server, the XML declaration, or is UTF-8. */
    fun parse(bytes: ByteArray, declared: Charset?, policy: UrlPolicy): ParsedFeed {
        val b = bytes.take(3).map { it.toInt() and 0xff }
        val charset = when {
            b == listOf(0xEF, 0xBB, 0xBF) -> Charsets.UTF_8
            b.take(2) == listOf(0xFE, 0xFF) || b.take(2) == listOf(0xFF, 0xFE) -> Charsets.UTF_16
            else -> declared ?: Regex("^\\s*<\\?xml[^>]{0,200}encoding=[\"']([A-Za-z0-9_-]{2,30})").find(String(bytes, 0, minOf(bytes.size, 300), Charsets.ISO_8859_1))?.let { m -> try { Charset.forName(m.groupValues[1]) } catch (_: IllegalArgumentException) { null } } ?: Charsets.UTF_8
        }
        return parse(String(bytes, charset), policy)
    }

    fun parse(xml: String, policy: UrlPolicy): ParsedFeed {
        val text = xml.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        // A document type can only stand before the first element. Further down the same characters are harmless show notes.
        if (!plainStart(text)) throw CatalogException("This is not a podcast feed")
        val h = Handler(policy)
        try {
            val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
            factory.newSAXParser().xmlReader.apply { contentHandler = h; errorHandler = h; setEntityResolver { _, _ -> InputSource(StringReader("")) } }.parse(InputSource(StringReader(text)))
        } catch (e: SAXException) { throw CatalogException("This is not a podcast feed", e) }
        if (!h.isFeed) throw CatalogException("This is not a podcast feed")
        return h.result()
    }

    /** Only the XML declaration, instructions and comments may come before the first element. */
    private fun plainStart(s: String): Boolean {
        var i = 0
        while (true) {
            while (i < s.length && s[i].isWhitespace()) i++
            val end = when {
                s.startsWith("<!--", i) -> s.indexOf("-->", i + 4)
                s.startsWith("<?", i) -> s.indexOf("?>", i + 2).let { if (it < 0) it else it - 1 }
                else -> return s.startsWith("<", i) && s.getOrNull(i + 1)?.isLetter() == true
            }
            if (end < 0) return false
            i = end + 3
        }
    }

    private class Handler(private val policy: UrlPolicy) : DefaultHandler() {
        var isFeed = false
        private val path = ArrayDeque<String>()
        private val text = StringBuilder()
        private val channel = HashMap<String, String>()
        private var item: HashMap<String, String>? = null
        private val episodes = ArrayList<Episode>()

        override fun startElement(uri: String?, local: String?, name: String, a: Attributes) {
            if (path.isEmpty()) isFeed = name == "rss" || name == "feed" || name == "rdf:RDF"
            path.addLast(name); text.clear()
            val target = item ?: channel
            when (name) {
                "item", "entry" -> item = HashMap()
                "enclosure" -> audio(a.getValue("url"), a.getValue("type"))
                "itunes:image" -> a.getValue("href")?.let { target.putIfAbsent("image", it) }
                "link", "atom:link" -> a.getValue("href")?.let { href ->
                    when (a.getValue("rel") ?: "alternate") { "enclosure" -> audio(href, a.getValue("type")); "next" -> if (item == null) channel["next"] = href; "alternate" -> target.putIfAbsent("link", href) }
                }
            }
        }

        private fun audio(url: String?, type: String?) {
            val i = item ?: return
            val path = url.orEmpty().substringBefore('?').lowercase()
            val hls = type.orEmpty().contains("mpegurl", true) || path.endsWith(".m3u8")
            if (url == null || !(hls || type.orEmpty().startsWith("audio/", true) || AUDIO.any(path::endsWith))) return
            if (i.putIfAbsent("url", url) == null && hls) i["hls"] = "1"
        }

        override fun characters(ch: CharArray, start: Int, length: Int) { if (text.length < 20_000) text.appendRange(ch, start, start + length) }

        override fun endElement(uri: String?, local: String?, name: String) {
            val value = text.toString().trim(); text.clear()
            path.removeLastOrNull()
            val parent = path.lastOrNull()
            val i = item
            if (name == "item" || name == "entry") { i?.let(::finish); item = null; return }
            if (value.isEmpty()) return
            if (i != null) { if (parent == "item" || parent == "entry") i.putIfAbsent(name, value) }
            else if (parent == "channel" || parent == "feed" || parent == "rdf:RDF") channel.putIfAbsent(name, value)
            else if (parent == "image" && name == "url") channel.putIfAbsent("rss-image", value)
            else if (parent == "author" && name == "name") channel.putIfAbsent("author-name", value)
        }

        private fun finish(i: Map<String, String>) {
            val raw = i["url"] ?: return // text posts have no audio
            if (episodes.size >= 5_000) return
            val key = i["guid"] ?: i["id"] ?: raw
            episodes += Episode(hash(key), plain((i["title"] ?: i["itunes:title"] ?: "Untitled episode").take(2_000)).take(300), policy.secured(raw), duration(i["itunes:duration"]), date(i["pubDate"] ?: i["published"] ?: i["updated"] ?: i["dc:date"]),
                policy.secured(i["image"]), if (i["hls"] != null) StreamType.HLS else StreamType.PROGRESSIVE)
        }

        fun result() = ParsedFeed(
            plain((channel["title"] ?: "Podcast").take(5_000)).take(200), plain((channel["itunes:author"] ?: channel["author-name"] ?: "").take(5_000)).take(200), plain((channel["description"] ?: channel["itunes:summary"] ?: channel["subtitle"] ?: "").take(5_000)).take(800),
            policy.secured(channel["image"] ?: channel["rss-image"] ?: channel["logo"]), policy.secured(channel["link"]), channel["language"].orEmpty(), plain((channel["copyright"] ?: channel["rights"] ?: "").take(5_000)).take(200),
            order(episodes.distinctBy { it.id }), policy.secured(channel["next"]),
        )
    }

    private val AUDIO = listOf(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".m3u8")
    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    /** `1:02:03`, `62:03` or plain seconds. */
    internal fun duration(s: String?): Long = when { s == null -> 0; ':' in s -> Durations.parse(s); else -> (s.toDoubleOrNull()?.toLong() ?: 0) * 1000 }
    internal fun date(s: String?): Long {
        // The weekday is often wrong and never needed.
        val t = s?.trim()?.replace(Regex("^\\p{L}{2,10},?\\s+(?=\\d)"), "")?.replace(Regex("\\s+"), " ")?.take(60) ?: return 0
        val zoned = t.replace(Regex("(?<= )(\\p{Lu}{1,4})$")) { m -> ZONES[m.value] ?: m.value }.replace(Regex("(?<= [+-]\\d{2}):(?=\\d{2}$)"), "")
        return try { ZonedDateTime.parse(zoned, RFC).toInstant().toEpochMilli() } catch (_: DateTimeException) { try { OffsetDateTime.parse(t).toInstant().toEpochMilli() } catch (_: DateTimeException) { 0 } catch (_: ArithmeticException) { 0 } } catch (_: ArithmeticException) { 0 }
    }
    private val ZONES = mapOf("GMT" to "+0000", "UTC" to "+0000", "UT" to "+0000", "Z" to "+0000", "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600", "CDT" to "-0500", "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700", "IST" to "+0530", "BST" to "+0100", "CET" to "+0100", "CEST" to "+0200")
    private val RFC = DateTimeFormatter.ofPattern("d MMM yyyy H:mm[:ss] Z", Locale.ENGLISH)

    /** Newest first. An episode without a usable date takes the one of its neighbour in the feed. */
    private fun order(all: List<Episode>): List<Episode> {
        var near = all.firstOrNull { it.publishedAt > 0 }?.publishedAt ?: return all
        return all.map { e -> (if (e.publishedAt > 0) e.publishedAt.also { near = it } else near) to e }.sortedByDescending { it.first }.map { (at, e) -> e.copy(publishedAt = at) }
    }
}
