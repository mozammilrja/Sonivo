package com.sonivo.provider.online

import com.sonivo.core.model.CatalogException
import com.sonivo.core.model.Durations
import com.sonivo.core.model.StreamType
import com.sonivo.core.network.UrlPolicy
import java.io.StringReader
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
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
    fun parse(xml: String, policy: UrlPolicy): ParsedFeed {
        val text = xml.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (Regex("<!DOCTYPE|<!ENTITY", RegexOption.IGNORE_CASE).containsMatchIn(text)) throw CatalogException("This is not a podcast feed")
        val h = Handler(policy)
        try {
            val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
            factory.newSAXParser().xmlReader.apply { contentHandler = h; errorHandler = h; setEntityResolver { _, _ -> InputSource(StringReader("")) } }.parse(InputSource(StringReader(text)))
        } catch (e: SAXException) { throw CatalogException("This is not a podcast feed", e) }
        if (!h.isFeed) throw CatalogException("This is not a podcast feed")
        return h.result()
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
            episodes += Episode(hash(key), plain(i["title"] ?: i["itunes:title"] ?: "Untitled episode").take(300), policy.secured(raw), duration(i["itunes:duration"]), date(i["pubDate"] ?: i["published"] ?: i["updated"] ?: i["dc:date"]),
                policy.secured(i["image"]), if (i["hls"] != null) StreamType.HLS else StreamType.PROGRESSIVE)
        }

        fun result() = ParsedFeed(
            plain(channel["title"] ?: "Podcast").take(200), plain(channel["itunes:author"] ?: channel["author-name"] ?: "").take(200), plain(channel["description"] ?: channel["itunes:summary"] ?: channel["subtitle"] ?: "").take(800),
            policy.secured(channel["image"] ?: channel["rss-image"] ?: channel["logo"]), policy.secured(channel["link"]), channel["language"].orEmpty(), plain(channel["copyright"] ?: channel["rights"] ?: "").take(200),
            episodes.distinctBy { it.id }.sortedByDescending { it.publishedAt }, policy.secured(channel["next"]),
        )
    }

    private val AUDIO = listOf(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".m3u8")
    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    /** `1:02:03`, `62:03` or plain seconds. */
    internal fun duration(s: String?): Long = when { s == null -> 0; ':' in s -> Durations.parse(s); else -> (s.toDoubleOrNull()?.toLong() ?: 0) * 1000 }
    internal fun date(s: String?): Long {
        val t = s?.trim() ?: return 0
        for (f in listOf<(String) -> Long>({ ZonedDateTime.parse(it.replace("GMT", "+0000").replace("UTC", "+0000").replace(Regex(" (EST|PST|EDT|PDT)$"), { m -> when (m.groupValues[1]) { "EST" -> " -0500"; "EDT" -> " -0400"; "PST" -> " -0800"; else -> " -0700" } }), RFC).toInstant().toEpochMilli() }, { OffsetDateTime.parse(it).toInstant().toEpochMilli() })) try { return f(t) } catch (_: DateTimeParseException) { }
        return 0
    }
    private val RFC = DateTimeFormatter.ofPattern("[EEE, ]d MMM yyyy H:mm[:ss] Z", Locale.ENGLISH)
}
