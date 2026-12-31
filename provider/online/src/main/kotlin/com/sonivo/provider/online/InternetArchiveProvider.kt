package com.sonivo.provider.online

import com.sonivo.core.model.*
import com.sonivo.core.network.ProviderHttp
import com.sonivo.core.network.UrlPolicy
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Two curated collections of the Internet Archive: LibriVox audiobooks (public domain) and netlabel music (Creative Commons).
 * Other uploads are left out on purpose: anyone can claim a licence there. An item without a licence address is never shown.
 */
class InternetArchiveProvider(private val http: ProviderHttp, private val policy: UrlPolicy, baseUrl: String = "https://archive.org/", private val today: () -> LocalDate = { LocalDate.now(ZoneOffset.UTC) }) : AudioProvider {
    private val base = baseUrl.toHttpUrl()
    override val info = ProviderInfo(
        "archive", "Internet Archive", "Public-domain audiobooks from LibriVox volunteers and Creative Commons music from independent netlabels",
        "Audiobooks read by LibriVox volunteers (librivox.org) and netlabel music, hosted by the Internet Archive (archive.org).", "https://archive.org",
        licensing = "Creative Commons or public domain, stated per title. Titles without a licence are left out.",
    )

    private class Shelf(val id: String, val title: String, val description: String, val color: Long, val query: String, val atHome: Int, val music: Boolean, val sort: String = POPULAR, /** Only what was released in the last so many days. */ val days: Long = 0)

    private val shelves = listOf(
        // What is new comes first: when the time runs out, only the timeless shelves are missing.
        Shelf(CategoryIds.NEW, "New releases", "The latest from independent labels", 0xFFE8115B, NETLABELS, 24, true, NEWEST, RECENT_DAYS),
        Shelf(CategoryIds.POPULAR_NEW, "Popular new music", "Released in the last months and played most", 0xFFB02897, NETLABELS, 16, true, POPULAR, RECENT_DAYS),
        Shelf(CategoryIds.NEW_BOOKS, "New audiobooks", "Just finished by LibriVox volunteers", 0xFF27856A, LIBRIVOX, 20, false, "addeddate desc"),
        Shelf(CategoryIds.HINDI, "Hindi", "Audiobooks read in Hindi", 0xFF8D67AB, "$LIBRIVOX AND (language:(hin OR hindi) OR subject:hindi)", 20, false),
        Shelf(CategoryIds.ENGLISH, "English", "Classic audiobooks in English", 0xFF1E3264, "$LIBRIVOX AND language:(eng OR english)", 24, false),
        Shelf(CategoryIds.MUSIC, "Music", "Free music from independent labels", 0xFFE8115B, NETLABELS, 24, true),
        Shelf(CategoryIds.MEDITATION, "Meditation", "Ambient and meditative music", 0xFF148A08, "$NETLABELS AND subject:(meditation OR meditative OR drone OR \"dark ambient\" OR ambient)", 16, true),
        Shelf("philosophy", "Philosophy", "Stoics, Buddhism, Hinduism and more", 0xFF503750, "$LIBRIVOX AND subject:(philosophy OR buddhism OR hinduism OR stoicism OR religion)", 12, false),
        Shelf("mystery", "Mystery", "Detectives and suspense", 0xFF477D95, "$LIBRIVOX AND subject:(mystery OR detective)", 0, false),
        Shelf("poetry", "Poetry", "Poems read aloud", 0xFFBC5900, "$LIBRIVOX AND subject:poetry", 0, false),
        Shelf("children", "Children", "Stories for young listeners", 0xFFD84000, "$LIBRIVOX AND subject:(children OR \"fairy tales\")", 0, false),
        Shelf("history", "History", "Accounts of other times", 0xFF777777, "$LIBRIVOX AND subject:history", 0, false),
        Shelf("jazz", "Jazz", "Jazz from netlabels", 0xFF0D73EC, "$NETLABELS AND subject:jazz", 0, true),
        Shelf("electronic", "Electronic", "Electronic music", 0xFFB02897, "$NETLABELS AND subject:electronic", 0, true),
        Shelf("classical", "Classical and piano", "Classical and piano music", 0xFF27856A, "$NETLABELS AND subject:(classical OR piano)", 0, true),
    )

    override suspend fun categories() = shelves.map { AudioCategory(it.id, it.title, it.description, it.color) }

    /** Every shelf has its own time limit; a slow one never costs the others. */
    override suspend fun home(): ProviderHome {
        val found = LinkedHashMap<String, AudioSeries>()
        val order = HashMap<String, List<String>>()
        val failed = mutableSetOf<String>()
        var error: Exception? = null
        val wanted = shelves.filter { it.atHome > 0 }
        val pages = HashMap<String, List<AudioSeries>>()
        val end = System.nanoTime() / 1_000_000 + HOME_MS
        val lock = Mutex()
        suspend fun load(s: Shelf) {
            val r = try { Result.success(if (System.nanoTime() / 1_000_000 > end) throw IOException("Too slow") else withTimeoutOrNull(SHELF_MS) { shelf(s, 0, s.atHome) }?.series ?: throw IOException("Too slow")) } catch (e: IOException) { Result.failure(e) } catch (e: CatalogException) { Result.failure(e) }
            lock.withLock { r.onSuccess { pages[s.id] = it; failed -= s.id }.onFailure { error = it as Exception; failed += s.id } }
        }
        /** A few at once: one slow answer must not hold up all the others. */
        suspend fun all(shelves: List<Shelf>) = coroutineScope { val turns = Semaphore(PARALLEL); shelves.forEach { launch { turns.withPermit { load(it) } } } }
        all(wanted)
        // A lost request must not cost a whole shelf until the next refresh. When nothing at all came, there is no point in asking on.
        if (pages.isNotEmpty()) all(wanted.filter { it.id in failed })
        for (s in wanted) pages[s.id]?.let { l ->
            order[s.id] = l.map { it.id }
            for (item in l) found[item.id] = (found[item.id] ?: item).let { it.copy(categoryIds = it.categoryIds + s.id) }
        }
        if (failed.size == wanted.size) throw error!!
        return ProviderHome(found.values.toList(), keepCategories = failed, order = order)
    }

    override suspend fun browse(categoryId: String, page: Int): ProviderPage = shelves.firstOrNull { it.id == categoryId }?.let { s -> shelf(s, page, PAGE, all = true).let { p -> p.copy(series = p.series.map { it.copy(categoryIds = listOf(s.id)) }) } } ?: ProviderPage()

    private suspend fun shelf(s: Shelf, page: Int, size: Int, all: Boolean = false): ProviderPage {
        val now = today()
        val q = if (s.days > 0) "${s.query} AND date:[${now.minusDays(s.days)} TO $now]" else s.query
        // Some artists upload every day. On Home each gets [PER_ARTIST] places, so others are seen too.
        if (all || s.sort != NEWEST) return query(q, page, size, s.music, s.sort)
        val p = query(q, page, size * 4, s.music, s.sort)
        return p.copy(series = p.series.groupBy { it.artistId }.values.flatMap { it.take(PER_ARTIST) }.toSet().let { keep -> p.series.filter { it in keep } }.take(size))
    }

    override suspend fun search(request: SearchRequest): ProviderPage {
        if (request.type == AudioType.RADIO) return ProviderPage()
        // Only letters, digits and spaces: the rest has a meaning in the Archive's query language.
        val words = request.query.map { if (it.isLetterOrDigit() || Character.getType(it).let { t -> t == Character.NON_SPACING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt() }) it else ' ' }.joinToString("").split(' ').filter { it.isNotBlank() && it.uppercase() !in setOf("AND", "OR", "NOT", "TO") }.take(8)
        if (words.isEmpty()) return ProviderPage()
        // Each word may be in another field: "tolstoy war peace" is an author and a title.
        val terms = words.joinToString(" AND ") { "(title:$it OR creator:$it OR subject:$it)" }
        val language = request.language?.let { l -> l.stated.takeIf { it.isNotEmpty() } }?.let { " AND language:(${it.joinToString(" OR ")})" }.orEmpty()
        val where = when (request.type) { AudioType.MUSIC -> NETLABELS; AudioType.SPOKEN -> LIBRIVOX; else -> "(($LIBRIVOX) OR ($NETLABELS))" }
        return query("$where AND $terms$language", request.page, PAGE, null, POPULAR)
    }

    private suspend fun query(q: String, page: Int, rows: Int, music: Boolean?, sort: String): ProviderPage {
        val url = base.newBuilder().addPathSegment("advancedsearch.php").addQueryParameter("q", "$q AND mediatype:audio").apply { FIELDS.forEach { addQueryParameter("fl[]", it) } }
            .addQueryParameter("sort[]", sort).addQueryParameter("rows", rows.toString()).addQueryParameter("page", (page + 1).toString()).addQueryParameter("output", "json").build()
        val r = parse(http.get(url)).obj()?.get("response").obj() ?: throw CatalogException("The Internet Archive didn't understand the request")
        val docs = r["docs"].list()
        return ProviderPage(docs.mapNotNull { series(it, music) }, hasMore = docs.size == rows && (page + 1L) * rows < (r["numFound"].text().toLongOrNull() ?: 0))
    }

    private fun series(d: JsonObject, music: Boolean?): AudioSeries? {
        val id = d["identifier"].text().takeIf(::validId) ?: return null
        val rights = rights(d) ?: return null
        val spoken = if (music != null) !music else "librivoxaudio" in d["collection"].texts()
        val creators = d["creator"].texts().joinToString(", ").ifEmpty { if (spoken) "LibriVox" else "Various artists" }
        return AudioSeries(
            id, title(plain(d["title"].text()), creators).ifEmpty { id }, description = plain(d["description"].texts().joinToString("\n")).take(600), artistId = "by/" + creators.lowercase(), artistName = creators,
            artworkUrl = base.newBuilder().addPathSegments("services/img").addPathSegment(id).build().toString(), kind = if (spoken) SeriesKind.AUDIOBOOK else SeriesKind.ALBUM,
            language = ContentLanguage.of(d["language"].texts().joinToString(",")),
            durationMs = Durations.parse(d["runtime"].text()), sourceUrl = base.newBuilder().addPathSegment("details").addPathSegment(id).build().toString(), rights = rights,
            publishedAt = listOf("date", "addeddate").firstNotNullOfOrNull { day(d[it].text()) } ?: 0,
        )
    }

    /** Labels put their catalogue number and the artist into the title: "(PCR 113) Sascha Müller - Aphrodite [pcr113]". The artist is shown anyway. */
    private fun title(full: String, creator: String): String {
        val bare = full.replace(CATALOGUE_FIRST, "").replace(CATALOGUE_LAST, "").trim()
        val name = listOf(" - ", " – ", ": ").firstNotNullOfOrNull { dash -> bare.takeIf { it.startsWith(creator + dash, true) }?.substring(creator.length + dash.length)?.trim() } ?: bare
        return name.ifEmpty { full }
    }

    /** "2026-12-31T04:12:00Z" or "2026-12-31". A date in the future is a typing error or a trick to stand first. */
    private fun day(s: String): Long? = try { LocalDate.parse(s.take(10)).takeIf { it <= today().plusDays(1) && it.year > 1900 }?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli() } catch (_: DateTimeParseException) { null }

    /** Null unless the item states a Creative Commons licence or public-domain mark. */
    private fun rights(d: JsonObject): Rights? {
        val url = d["licenseurl"].text().replace("http://", "https://").trim()
        val name = Licences.name(url) ?: return null
        val by = d["creator"].texts().joinToString(", ")
        val credit = if ("librivoxaudio" in d["collection"].texts()) listOfNotNull(by.takeIf { it.isNotEmpty() }?.let { "Written by $it." }, "Read by ${reader(d) ?: "LibriVox volunteers"} for LibriVox, via Internet Archive") .joinToString(" ")
            else if (by.isEmpty()) "Artists are named with each track, via Internet Archive" else "$by, via Internet Archive"
        return Rights(name, url, credit)
    }

    /** LibriVox names the reader only in the description; `creator` is the author. */
    private fun reader(d: JsonObject): String? = Regex("(?i)\\bread (?:in \\p{L}+ )?by (.{2,90}?)(?=(?<!\\b\\p{Lu})\\.(?:\\s|$)|\\n|;|$)").find(plain(d["description"].texts().joinToString("\n").take(6_000)))?.groupValues?.get(1)?.trim()?.takeIf { !it.contains("volunteers", true) }

    private suspend fun item(id: String): JsonObject {
        if (!validId(id)) throw CatalogException("Unknown item")
        return parse(http.get(base.newBuilder().addPathSegment("metadata").addPathSegment(id).build())).obj()?.takeIf { it["metadata"] is JsonObject } ?: throw CatalogException("This item is no longer available at the source")
    }

    private fun permitted(meta: JsonObject) = meta["collection"].texts().any { it in COLLECTIONS } && rights(meta) != null && meta["access-restricted-item"].text() != "true"

    override suspend fun series(id: String): AudioSeries? = item(id)["metadata"].obj()?.takeIf(::permitted)?.let { series(it, null) }

    override suspend fun tracks(seriesId: String): List<AudioTrack> {
        val item = item(seriesId)
        val meta = item["metadata"].obj()!!
        if (!permitted(meta)) throw CatalogException("This item has no licence that allows playing it here")
        val s = series(meta, null)!!
        // Each recording exists in several formats; `original` names the file they were made from.
        val best = item["files"].list().filter { FORMATS.containsKey(it["format"].text()) && it["private"].text() != "true" }.groupBy { it["original"].text().ifEmpty { it["name"].text() } }
            .map { (_, same) -> same.minBy { FORMATS.getValue(it["format"].text()) } }
        fun number(f: JsonObject) = f["track"].text().substringBefore('/').trim().toIntOrNull() ?: Int.MAX_VALUE
        // Repeated numbers mean several discs, which are kept in folders.
        val discs = best.map(::number).filter { it != Int.MAX_VALUE }.let { it.size != it.toSet().size }
        val sorted = best.sortedWith(compareBy({ if (discs) it["name"].text().substringBeforeLast('/', "") else "" }, ::number, { it["name"].text() }))
        return sorted.mapIndexed { i, f ->
            val name = f["name"].text()
            val title = plain(f["title"].text()).ifEmpty { name.substringAfterLast('/').substringBeforeLast('.').replace('_', ' ') }.replace(Regex("^\\d{1,3}\\s*[-–.:]\\s*"), "")
            val artist = plain(f["artist"].text().ifEmpty { f["creator"].text() }.take(300)).ifEmpty { s.artistName }
            val rights = if (s.kind == SeriesKind.ALBUM && meta["creator"].text().isEmpty()) s.rights.copy(attribution = "$artist, via Internet Archive") else s.rights
            AudioTrack(
                "$seriesId/$name", seriesId, s.title, i + 1, title, "", s.artistId, if (s.kind == SeriesKind.AUDIOBOOK) s.artistName else artist, length(f["length"].text()), s.artworkUrl,
                if (s.kind == SeriesKind.AUDIOBOOK) TrackKind.DISCOURSE else TrackKind.MUSIC, s.language, rights = rights,
            )
        }
    }

    override suspend fun resolveStream(trackId: String): StreamResult {
        val id = trackId.substringBefore('/'); val file = trackId.substringAfter('/', "")
        if (!validId(id) || file.isEmpty()) return StreamResult.Unavailable("Unknown track")
        val url = base.newBuilder().addPathSegment("download").addPathSegment(id).apply { file.split('/').forEach(::addPathSegment) }.build()
        return if (policy.isAllowed(url.toString())) StreamResult.Available(url.toString()) else StreamResult.Unavailable("Unsafe address")
    }

    private fun length(s: String) = if (':' in s) Durations.parse(s) else ((s.toDoubleOrNull() ?: 0.0) * 1000).toLong()
    private fun validId(id: String) = id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,150}"))

    private companion object {
        const val PAGE = 30
        const val SHELF_MS = 14_000L
        /** Nothing is asked after this; the whole page has 75 seconds. */
        const val HOME_MS = 58_000L
        const val PARALLEL = 3
        const val PER_ARTIST = 2
        /** Letters and a number in brackets, such as "(PCR 113)", "[NS0010]", "[treetrunk 810]". Years stay: "(2026)" has no letters. */
        private const val CODE = "(?=[^)\\]]*\\p{L})(?=[^)\\]]*\\d)[\\p{L}\\d./_-]{2,20}(?: [\\p{L}\\d./_-]{1,12})?"
        val CATALOGUE_FIRST = Regex("^[(\\[]$CODE[)\\]]\\s*")
        val CATALOGUE_LAST = Regex("\\s*\\[$CODE]$")
        /** Free labels publish about 80 records a month. */
        const val RECENT_DAYS = 180L
        const val POPULAR = "downloads desc"
        const val NEWEST = "date desc"
        const val CC = "licenseurl:*creativecommons.org*"
        const val LIBRIVOX = "collection:librivoxaudio AND $CC"
        const val NETLABELS = "collection:netlabels AND $CC"
        val COLLECTIONS = setOf("librivoxaudio", "netlabels")
        val FIELDS = listOf("identifier", "title", "creator", "licenseurl", "language", "runtime", "collection", "description", "date", "addeddate")
        /** Lower is better: good quality without wasting mobile data. */
        val FORMATS = mapOf("VBR MP3" to 0, "128Kbps MP3" to 1, "MP3" to 2, "Ogg Vorbis" to 3, "256Kbps MP3" to 4, "192Kbps MP3" to 4, "160Kbps MP3" to 4, "320Kbps MP3" to 5, "64Kbps MP3" to 6, "Flac" to 9)
    }
}

object Licences {
    private val cc = Regex("^https?://(?:www\\.)?creativecommons\\.org/(licenses|publicdomain)/([a-z+-]+)/?([0-9.]*).*", RegexOption.IGNORE_CASE)

    /** Readable name of a Creative Commons address; null for anything else. */
    fun name(url: String): String? {
        val (type, code, version) = cc.find(url.trim())?.destructured ?: return null
        return when {
            type.equals("licenses", true) && code.equals("publicdomain", true) -> "Public Domain"
            type.equals("licenses", true) -> "CC ${code.uppercase()} $version".trim()
            code.equals("zero", true) -> "CC0 (no rights reserved)"
            code.equals("mark", true) -> "Public Domain"
            else -> null
        }
    }
}
