package com.sonivo.core.model

import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ProviderManagerTest {
    private class P(id: String, val series: List<String> = listOf("x"), val slow: Long = 0, val error: Exception? = null, on: Boolean = true, override val access: ProviderAccess = ProviderAccess.Ready) : AudioProvider {
        override val info = ProviderInfo(id, id.uppercase(), "", "", null, onByDefault = on)
        private suspend fun <T> go(v: T): T { delay(slow); error?.let { throw it }; return v }
        private fun s(i: String) = AudioSeries(i, i, artistId = "a", artistName = "A")
        override suspend fun categories() = emptyList<AudioCategory>()
        override suspend fun home() = go(ProviderHome(series.map(::s)))
        override suspend fun browse(categoryId: String, page: Int) = go(ProviderPage(series.map(::s)))
        override suspend fun series(id: String) = go(s(id))
        override suspend fun tracks(seriesId: String) = go(listOf(AudioTrack("$seriesId/1", seriesId, "", 1, "T", "", "a", "A")))
        override suspend fun search(request: SearchRequest) = go(ProviderPage(series.map(::s), hasMore = info.id == "one"))
        override suspend fun resolveStream(trackId: String): StreamResult = go(StreamResult.Available("https://$trackId"))
    }
    private val choices = MutableStateFlow(emptyMap<String, Boolean>())
    private fun manager(vararg p: P) = ProviderManager(ProviderRegistry { p.toList() }, choices, 1_000)

    @Test fun `one broken and one slow source leave the others alone`() = runTest {
        val o = manager(P("one", listOf("a", "b")), P("two", error = IOException("x")), P("three", slow = 5_000), P("four")).search(SearchRequest("q"))
        assertEquals(listOf("one:a", "four:x", "one:b"), o.results.series.map { it.id }); assertEquals(listOf("two", "three"), o.failures.map { it.providerId }); assertTrue(o.hasMore)
    }
    @Test fun `an empty source doesn't hide that the other one failed`() = runTest {
        assertThrows(IOException::class.java) { kotlinx.coroutines.runBlocking { manager(P("one", emptyList()), P("two", error = IOException("x"))).browse("c", 0) } }
        val p = manager(P("one"), P("two", error = IOException("x"))).browse("c", 0); assertEquals(1, p.series.size); assertTrue(p.incomplete)
    }
    @Test fun `ids stay apart and find their way back`() = runTest {
        val m = manager(P("one"), P("two")); assertEquals(listOf("one:x", "two:x"), m.search(SearchRequest("q")).results.series.map { it.id }); val t = m.tracks("two:x").single()
        assertEquals("two:x/1", t.id); assertEquals("two", t.providerId); assertEquals("https://x/1", (m.resolve(t.id) as StreamResult.Available).url)
        assertEquals("mock", ProviderIds.provider("ashtavakra-1")); assertEquals("a:b/c", ProviderIds.local("one:a:b/c")); assertEquals("mock", ProviderIds.provider("एक: दो"))
    }
    @Test fun `connected only after real data`() = runTest {
        val m = manager(P("one"), P("two", error = CatalogException("No")), P("off", on = false), P("blocked", access = ProviderAccess.Blocked("Permission")), P("empty", emptyList()))
        suspend fun health() = m.states.first().associate { it.info.id to it.health }
        assertEquals(ProviderHealth.NOT_LOADED, health()["one"]); m.home()
        assertEquals(mapOf("one" to ProviderHealth.CONNECTED, "two" to ProviderHealth.FAILED, "off" to ProviderHealth.OFF, "blocked" to ProviderHealth.BLOCKED, "empty" to ProviderHealth.NOT_LOADED), health()); assertEquals("No", m.states.first()[1].detail)
    }
    @Test fun `switched off means silent`() = runTest {
        val m = manager(P("one"), P("two", on = false), P("no", access = ProviderAccess.Blocked("x"))); choices.value = mapOf("one" to false, "two" to true, "no" to true)
        assertEquals(listOf("two"), m.enabled().map { it.info.id }); assertTrue(m.resolve("one:x/1") is StreamResult.Unavailable); assertTrue(m.resolve("no:x/1") is StreamResult.Unavailable); assertThrows(CatalogException::class.java) { kotlinx.coroutines.runBlocking { m.tracks("one:x") } }
    }
}
