package com.sonivo.core.model

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Asks the sources, several at once and each with its own time limit, so a slow or broken one never holds up the rest. */
class ProviderManager(private val registry: ProviderRegistry, private val choices: Flow<Map<String, Boolean>>, private val timeoutMs: Long = 20_000, private val homeTimeoutMs: Long = 75_000, private val clock: () -> Long = System::currentTimeMillis, private val reports: SourceReports = MemoryReports()) {
    private data class Seen(val health: ProviderHealth, val detail: String = "")
    private val seen = MutableStateFlow<Map<String, Seen>>(emptyMap())
    /** Only what really came from a source counts as its answer: some calls need no request, and a home page may have come only in part. */
    private suspend fun note(id: String, r: Result<*>) {
        val now = clock()
        fun failed(why: String): (ProviderReport) -> ProviderReport = { it.copy(lastAnswerAt = now, lastErrorAt = now, lastError = why) }
        val change: (ProviderReport) -> ProviderReport = when (val x = r.getOrNull()) {
            null -> if (r.isSuccess) return else failed(SourceReports.reason(r.exceptionOrNull()))
            is HomePart -> if (x.asked == 0) return else if (x.series.isEmpty() && x.missing > 0) failed("Nothing could be loaded") else ({ it.copy(lastAnswerAt = now, lastSuccessAt = now, titles = x.series.size, lastErrorAt = if (x.missing > 0) now else it.lastErrorAt, lastError = if (x.missing > 0) "${x.missing} lists missing" else it.lastError) })
            is ProviderPage -> if (x.series.isEmpty() && x.tracks.isEmpty()) return else ({ it.copy(lastAnswerAt = now, lastSuccessAt = now) })
            is List<*> -> if (x.isEmpty()) return else ({ it.copy(lastAnswerAt = now, lastSuccessAt = now) })
            else -> return
        }
        reports.note(id, change)
    }

    val states: Flow<List<ProviderState>> = combine(choices, seen, reports.all) { chosen, seen, reports ->
        registry.all.map { p ->
            val on = isOn(p, chosen)
            val blocked = p.access as? ProviderAccess.Blocked
            val s = seen[p.info.id] ?: Seen(ProviderHealth.NOT_LOADED)
            ProviderState(p.info, on, if (blocked != null) ProviderHealth.BLOCKED else if (!on) ProviderHealth.OFF else s.health, blocked?.reason ?: if (on) s.detail else "", blocked?.need, reports[p.info.id] ?: ProviderReport())
        }
    }

    private fun isOn(p: AudioProvider, chosen: Map<String, Boolean>) = p.access == ProviderAccess.Ready && (chosen[p.info.id] ?: p.info.onByDefault)
    fun isEnabled(id: String, chosen: Map<String, Boolean>) = registry[id]?.let { isOn(it, chosen) } == true
    fun name(id: String) = registry[id]?.info?.name.orEmpty()
    fun info(id: String) = registry[id]?.info
    suspend fun enabled(): List<AudioProvider> = choices.first().let { c -> registry.all.filter { isOn(it, c) } }

    private suspend fun <T> ask(p: AudioProvider, limitMs: Long = timeoutMs, block: suspend AudioProvider.() -> T): Result<T> = answer(p, limitMs, block).also { note(p.info.id, it) }

    private suspend fun <T> answer(p: AudioProvider, limitMs: Long, block: suspend AudioProvider.() -> T): Result<T> = try {
        // Never on the main thread: some answers take a while to read.
        Result.success(withContext(Dispatchers.Default) { withTimeout(limitMs) { p.block() } })
    } catch (e: TimeoutCancellationException) {
        Result.failure(IOException("${p.info.name} took too long to answer"))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun <T> askAll(only: String? = null, limitMs: Long = timeoutMs, block: suspend AudioProvider.() -> T): List<Pair<AudioProvider, Result<T>>> = coroutineScope {
        enabled().filter { only == null || it.info.id == only }.map { p -> async { p to ask(p, minOf(limitMs, timeoutMs), block) } }.awaitAll()
    }

    class HomePart(val provider: ProviderInfo, val series: List<AudioSeries>, val categories: List<AudioCategory>, val artists: List<Artist>, val keepSeries: Set<String>, val keepCategories: Set<String>, /** Place of each id in a category. */ val places: Map<String, Map<String, Int>> = emptyMap()) {
        val missing get() = keepSeries.size + keepCategories.size
        /** Zero for a source that has nothing to ask for, such as podcasts before the first one was added. */
        val asked get() = series.size + missing
    }

    /** A source only counts as connected once it has really delivered series. */
    suspend fun home(onDone: (loaded: Int) -> Unit = {}): List<Result<HomePart>> = coroutineScope {
        enabled().map { p ->
            async {
                val id = p.info.id
                seen.update { it + (id to Seen(ProviderHealth.LOADING)) }
                val r = ask(p, homeTimeoutMs) { val h = home(); HomePart(info, h.series.map { it.global(info) }, categories(), artists().map { a -> a.copy(id = ProviderIds.global(id, a.id)) }, h.keepSeries.map { ProviderIds.global(id, it) }.toSet(), h.keepCategories, h.order.mapValues { (_, l) -> l.withIndex().associate { (i, x) -> ProviderIds.global(id, x) to i } }) }
                val part = r.getOrNull()
                seen.update { it + (id to when {
                    part == null -> Seen(ProviderHealth.FAILED, describe(r.exceptionOrNull()))
                    part.series.isEmpty() && part.keepSeries.isNotEmpty() -> Seen(ProviderHealth.FAILED, "Couldn't be reached")
                    part.series.isEmpty() -> Seen(ProviderHealth.NOT_LOADED, "Nothing here yet")
                    else -> Seen(ProviderHealth.CONNECTED, if (part.series.size == 1) "1 title loaded" else "${part.series.size} titles loaded")
                }) }
                part?.let { onDone(it.series.size) }
                r
            }
        }.awaitAll()
    }

    suspend fun search(request: SearchRequest, only: String? = null): SearchOutcome {
        val answers = askAll(only, SEARCH_MS) { search(request) }
        val pages = answers.mapNotNull { (p, r) -> r.getOrNull()?.let { p to it } }
        return SearchOutcome(
            // One from each source in turn, so a big catalog doesn't bury the others.
            SearchResults(interleave(pages.map { (p, x) -> x.tracks.map { it.global(p.info) } }), interleave(pages.map { (p, x) -> x.series.map { it.global(p.info) } }), emptyList()),
            answers.mapNotNull { (p, r) -> r.exceptionOrNull()?.let { ProviderFailure(p.info.id, p.info.name, describe(it)) } }, pages.any { it.second.hasMore },
        )
    }

    suspend fun browse(categoryId: String, page: Int): ProviderPage {
        val answers = askAll { browse(categoryId, page) }
        val pages = answers.mapNotNull { (p, r) -> r.getOrNull()?.let { p to it } }
        val series = interleave(pages.map { (p, x) -> x.series.map { it.global(p.info) } })
        val failure = answers.firstNotNullOfOrNull { it.second.exceptionOrNull() }
        // An empty page of one source must not hide that the one with the titles failed.
        if (failure != null && series.isEmpty()) throw failure
        return ProviderPage(series, emptyList(), pages.any { it.second.hasMore }, incomplete = failure != null)
    }

    suspend fun series(globalId: String): AudioSeries? = owner(globalId)?.let { p -> ask(p) { series(ProviderIds.local(globalId)) }.getOrThrow()?.global(p.info) }
    suspend fun tracks(globalId: String): List<AudioTrack> {
        val p = owner(globalId) ?: throw CatalogException("This audio source is switched off")
        return ask(p) { tracks(ProviderIds.local(globalId)) }.getOrThrow().map { it.global(p.info) }
    }
    suspend fun transcript(globalId: String) = owner(globalId)?.let { p -> ask(p) { transcript(ProviderIds.local(globalId)) }.getOrThrow() }.orEmpty()
    suspend fun resolve(globalId: String): StreamResult {
        val p = owner(globalId) ?: return StreamResult.Unavailable("This audio source is switched off")
        return ask(p) { resolveStream(ProviderIds.local(globalId)) }.getOrThrow()
    }

    private suspend fun owner(globalId: String): AudioProvider? = ProviderIds.provider(globalId).let { id -> enabled().firstOrNull { it.info.id == id } }

    private fun AudioSeries.global(p: ProviderInfo) = copy(id = ProviderIds.global(p.id, id), artistId = ProviderIds.global(p.id, artistId), providerId = p.id)
    private fun AudioTrack.global(p: ProviderInfo) = copy(id = ProviderIds.global(p.id, id), seriesId = ProviderIds.global(p.id, seriesId), artistId = ProviderIds.global(p.id, artistId), providerId = p.id)

    companion object {
        /** Nobody waits longer for a slow source while the others have answered. */
        private const val SEARCH_MS = 12_000L
        fun describe(e: Throwable?) = when (e) {
            is CatalogException -> e.message ?: "Unexpected answer"
            is IOException -> "Couldn't be reached"
            else -> "Something went wrong"
        }
        fun <T> interleave(lists: List<List<T>>): List<T> = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
    }
}
