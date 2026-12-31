package com.sonivo.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.common.C
import androidx.media3.datasource.*
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sonivo.core.model.*
import com.sonivo.data.db.SonivoDatabase
import com.sonivo.data.db.toEntity
import com.sonivo.data.download.*
import com.sonivo.data.repo.*
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeSettings : SettingsRepository {
    override val settings = MutableStateFlow(UserSettings())
    override suspend fun update(transform: (UserSettings) -> UserSettings) { settings.value = transform(settings.value) }
}

private class FakeProvider(id: String = "mock", private val prefix: String = "s") : AudioProvider {
    override val info = ProviderInfo(id, "Fake $id", "", "", null)
    var failure: Exception? = null
    var series = (1..5).map { AudioSeries("$prefix$it", if (it == 1) "गीता दर्शन" else "Series $it", artistId = "a", artistName = "Osho", language = if (it % 2 == 1) ContentLanguage.HINDI else ContentLanguage.ENGLISH, trackCount = 3, categoryIds = listOf(if (it % 2 == 1) "hindi" else "english"), rights = Rights("CC BY 4.0", "https://l", "By A")) }
    var trackLoads = 0
    var delayMs = 0L
    var found = ProviderPage()
    private suspend fun <T> guarded(v: T): T { delay(delayMs); failure?.let { throw it }; return v }
    override suspend fun categories() = guarded(listOf(AudioCategory("hindi", "Hindi"), AudioCategory("english", "English")))
    override suspend fun artists() = guarded(listOf(Artist("a", "Osho", "Speaker")))
    var keep = emptySet<String>(); var keepShelves = emptySet<String>()
    var order = emptyMap<String, List<String>>(); var homes = 0
    override suspend fun home() = guarded(ProviderHome(series, keep, keepShelves, order)).also { homes++ }
    override suspend fun browse(categoryId: String, page: Int) = guarded(ProviderPage(listOf(AudioSeries("extra$page", "Extra $page", artistId = "b", artistName = "B")), hasMore = page < 1))
    override suspend fun series(id: String) = series.firstOrNull { it.id == id }
    override suspend fun tracks(seriesId: String): List<AudioTrack> { trackLoads++; return guarded((1..3).map { AudioTrack("$seriesId-$it", seriesId, "Series", it, "Track $it", "", "a", "Osho", 60_000, language = series.firstOrNull { s -> s.id == seriesId }?.language ?: ContentLanguage.NONE, downloadable = true, rights = Rights("CC BY 4.0")) }) }
    override suspend fun search(request: SearchRequest) = guarded(found)
    override suspend fun resolveStream(trackId: String): StreamResult = StreamResult.Available("mem://$trackId", downloadable = true)
    override suspend fun transcript(trackId: String) = guarded(listOf(TranscriptLine(0, "Line")))
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DataTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, SonivoDatabase::class.java).allowMainThreadQueries().build()
    private val provider = FakeProvider()
    private val settings = FakeSettings()
    private val second = FakeProvider("two", "t")
    private var providers = listOf<AudioProvider>(provider)
    private val catalog = CatalogRepositoryImpl(ProviderManager(ProviderRegistry { providers }, settings.settings.map { it.providerChoices }), db.catalog(), settings)
    private val library = LibraryRepositoryImpl(db.library())
    private val playlists = PlaylistRepositoryImpl(db.playlists())
    private val files = DownloadFiles(context)
    private val downloads = DownloadRepositoryImpl(db.downloads(), files) { }
    @get:Rule val temp = TemporaryFolder()
    @After fun close() = db.close()

    private suspend fun seed() { catalog.refresh().getOrThrow(); catalog.ensureTracks("s1").getOrThrow() }

    // Catalog
    @Test fun `refresh loads the home page and reports progress`() = runBlocking {
        catalog.refresh().getOrThrow()
        assertEquals(5, catalog.series().first().size); assertEquals(SyncState(false, 5, 5), catalog.sync.value); assertEquals(3, catalog.seriesInCategory("hindi").first().size); assertTrue(settings.settings.value.lastSyncAt > 0)
    }
    @Test fun `a failed refresh keeps the old catalog`() = runBlocking {
        seed(); provider.failure = IOException("down")
        assertTrue(catalog.refresh().isFailure); assertEquals(5, catalog.series().first().size); assertNotNull(catalog.sync.value.error)
    }
    @Test fun `a sync finishes although its screen was closed`() = runBlocking {
        provider.delayMs = 100; val screen = launch { catalog.refresh() }; delay(70); screen.cancelAndJoin()
        withTimeout(5_000) { catalog.sync.first { !it.running && it.done == 5 } }; assertEquals(5, catalog.series().first().size)
    }
    @Test fun `tracks load once and vanished series keep what the user owns`() = runBlocking {
        seed(); catalog.ensureTracks("s1"); assertEquals(1, provider.trackLoads)
        library.setLiked("s1-2", true); provider.series = provider.series.drop(1); catalog.refresh().getOrThrow()
        assertEquals(listOf("s1-2"), library.liked().first().map { it.id }); assertTrue(catalog.series().first().none { it.id == "s1" }); assertNotNull("its series stays complete", catalog.track("s1-1")); library.setLiked("s1-2", false); catalog.refresh(); assertNotNull("not deleted while the app is open", catalog.track("s1-1")); catalog.tidy(); assertNull(catalog.track("s1-1"))
    }
    @Test fun `hidden languages disappear`() = runBlocking { seed(); settings.update { it.copy(showHindi = false) }; assertTrue(catalog.series().first().all { it.language == ContentLanguage.ENGLISH }) }
    @Test fun `search works offline, in transliteration and reports failure only without matches`() = runBlocking {
        seed(); provider.failure = IOException("down")
        assertEquals("s1", catalog.search("geeta", 10).getOrThrow().series.single().id)
        assertTrue(catalog.search("zzz", 10).isFailure); provider.failure = null; assertTrue(catalog.search("zzz", 10).getOrThrow().isEmpty)
        assertTrue("wildcards are literal", catalog.search("%", 10).getOrThrow().isEmpty)
    }
    @Test fun `transcripts are kept for offline use`() = runBlocking { assertEquals(1, catalog.transcript("s1-1").size); provider.failure = IOException(); assertEquals("Line", catalog.transcript("s1-1").single().text) }

    // What is new
    @Test fun `new releases are sorted by date and leave when they are no longer new`() = runBlocking {
        fun album(id: String, day: Long, vararg c: String) = AudioSeries(id, id, artistId = "a", artistName = "A", kind = SeriesKind.ALBUM, publishedAt = day * 86_400_000, categoryIds = c.toList())
        providers = listOf(provider, second); provider.series = listOf(album("old", 1, "music"), album("mid", 5, CategoryIds.NEW, "music"), album("hit", 2, CategoryIds.TRENDING)); second.series = listOf(album("fresh", 9, CategoryIds.NEW), album("hit2", 3, CategoryIds.TRENDING))
        provider.order = mapOf(CategoryIds.TRENDING to listOf("hit")); catalog.refresh().getOrThrow(); assertEquals(listOf("two:fresh", "mid"), catalog.seriesInCategory(CategoryIds.NEW).first().map { it.id }); assertEquals(9 * 86_400_000L, catalog.seriesById("two:fresh").first()!!.publishedAt)
        provider.series = listOf(album("mid", 5, "music"), album("newest", 12, CategoryIds.NEW)); catalog.refresh().getOrThrow(); assertEquals(listOf("newest", "two:fresh"), catalog.seriesInCategory(CategoryIds.NEW).first().map { it.id }); assertTrue(catalog.seriesInCategory("music").first().any { it.id == "mid" })
        catalog.ensureTracks("newest").getOrThrow(); assertTrue("spoken tracks are no songs", catalog.firstTracks(CategoryIds.NEW, 5).first().isEmpty())
    }
    @Test fun `the same catalogue isn't fetched again and again, but a failed source is`() = runBlocking {
        var now = 1_000_000_000L; val minute = 60_000L; val hours = 6 * 60 * minute; catalog.clock = { now }; providers = listOf(provider, second)
        assertTrue(catalog.refreshIfOlder(minute)); assertFalse(catalog.refreshIfOlder(minute)); assertEquals(1, provider.homes); assertTrue("asked for by hand", catalog.refreshIfOlder(0)); assertEquals(2, provider.homes)
        now += 5 * 60 * minute; assertFalse("all answered", catalog.refreshIfOlder(hours)); second.failure = IOException("x"); now += 2 * 60 * minute; assertTrue(catalog.refreshIfOlder(hours))
        now += 9 * minute; assertFalse(catalog.refreshIfOlder(hours)); now += 2 * minute; assertTrue("a source is missing", catalog.refreshIfOlder(hours)); now += 11 * minute; assertFalse("waits longer each time", catalog.refreshIfOlder(hours)); now += 10 * minute; assertTrue(catalog.refreshIfOlder(hours))
        provider.failure = IOException("y"); now += 7 * 60 * minute; assertTrue(catalog.refreshIfOlder(hours)); assertNotNull(catalog.sync.value.error); val asked = provider.homes; repeat(3) { catalog.refreshIfOlder(hours) }; assertEquals("a failed attempt counts too", asked, provider.homes)
        provider.failure = null; second.failure = null; assertTrue(catalog.refreshIfOlder(0)); now -= 50 * minute; assertTrue("clock set back", catalog.refreshIfOlder(hours))
    }
    @Test fun `leafing through new releases doesn't change the home page`() = runBlocking {
        provider.series = listOf(AudioSeries("n1", "N1", artistId = "a", artistName = "A", kind = SeriesKind.ALBUM, publishedAt = 9, categoryIds = listOf(CategoryIds.NEW))); catalog.refresh().getOrThrow(); catalog.loadMore(CategoryIds.NEW, 0).getOrThrow()
        assertEquals(listOf("n1", "extra0"), catalog.seriesInCategory(CategoryIds.NEW).first().map { it.id }); assertEquals(listOf("n1"), catalog.homeShelf(CategoryIds.NEW).first().map { it.id })
        provider.series = listOf(AudioSeries("extra0", "E", artistId = "b", artistName = "B", kind = SeriesKind.ALBUM, publishedAt = 10, categoryIds = listOf(CategoryIds.NEW))) + provider.series; catalog.refresh().getOrThrow(); assertEquals("its real place counts", listOf("extra0", "n1"), catalog.homeShelf(CategoryIds.NEW).first().map { it.id })
    }
    @Test fun `people are found through their titles`() = runBlocking {
        seed(); provider.found = ProviderPage(tracks = listOf(AudioTrack("x", "y", "Y", 1, "Song", "", "by/z", "Zonii Beats", kind = TrackKind.MUSIC))); val o = catalog.search(SearchRequest("zonii")); assertEquals(listOf("Zonii Beats"), o.results.artists.map { it.name }); assertTrue(catalog.search(SearchRequest("zonii", AudioType.MUSIC)).results.artists.isEmpty())
    }
    @Test fun `reports survive a restart and name the kind of failure only`() = runBlocking {
        val r = SourceReportsImpl(db.reports()); val m = ProviderManager(ProviderRegistry { listOf(provider) }, settings.settings.map { it.providerChoices }, reports = r); m.home(); assertEquals(5, r.all.first().getValue("mock").titles); assertTrue(r.all.first().getValue("mock").lastSuccessAt > 0)
        provider.failure = java.net.UnknownHostException("secret.example.org"); m.home(); SourceReportsImpl(db.reports()).all.first().getValue("mock").let { assertEquals("Name not found (DNS)", it.lastError); assertEquals(5, it.titles); assertTrue(it.lastErrorAt >= it.lastSuccessAt) }
        assertEquals("Network failure", SourceReports.reason(IOException("https://secret.example.org/?key=1")))
    }

    // Several sources
    @Test fun `a failing source keeps its old titles and the others are updated`() = runBlocking {
        providers = listOf(provider, second); catalog.refresh().getOrThrow(); assertEquals(10, catalog.series().first().size); assertEquals(listOf("s1", "two:t1", "s2"), catalog.series().first().take(3).map { it.id })
        second.failure = IOException("down"); provider.series = provider.series.take(2); catalog.refresh().getOrThrow(); assertEquals(5, catalog.series().first().count { it.providerId == "two" }); assertEquals(2, catalog.series().first().count { it.providerId == "mock" }); assertNull(catalog.sync.value.error)
    }
    @Test fun `switching a source off hides it at once and forgets it with the next sync`() = runBlocking {
        providers = listOf(provider, second); seed(); settings.update { it.copy(providerChoices = mapOf("two" to false)) }; assertTrue(catalog.series().first().none { it.providerId == "two" }); assertTrue(catalog.search(SearchRequest("Series")).results.series.none { it.providerId == "two" })
        catalog.refresh(); catalog.tidy(); assertNull(db.catalog().seriesNow("two:t1")); settings.update { it.copy(providerChoices = mapOf("two" to false, "mock" to false)) }; assertTrue(catalog.refresh().isFailure); assertTrue(catalog.isEmpty())
    }
    @Test fun `search merges sources, names failures and remembers found series`() = runBlocking {
        providers = listOf(provider, second); seed(); second.failure = CatalogException("Busy"); provider.found = ProviderPage(listOf(AudioSeries("far", "Far away", artistId = "z", artistName = "Z", kind = SeriesKind.ALBUM)), hasMore = true)
        val o = catalog.search(SearchRequest("far")); assertEquals("far", o.results.series.single().id); assertEquals("Busy", o.failures.single().message); assertTrue(o.hasMore)
        catalog.ensureTracks("far").getOrThrow(); assertEquals(3, catalog.seriesById("far").first()!!.trackCount); assertTrue("not on the home page", catalog.series().first().none { it.id == "far" }); assertTrue(catalog.search(SearchRequest("far", AudioType.SPOKEN)).results.series.isEmpty())
        library.setLiked("far-1", true); provider.found = ProviderPage(); catalog.refresh(); assertNotNull("kept for the liked track", catalog.seriesById("far").first())
        library.setLiked("far-1", false); catalog.tidy(); assertNull(catalog.seriesById("far").first())
    }
    @Test fun `saved series and rights survive a sync`() = runBlocking {
        seed(); library.setSeriesSaved("s1", true); provider.series = provider.series.drop(1); catalog.refresh(); val s = library.savedSeries().first().single(); assertEquals(Rights("CC BY 4.0", "https://l", "By A"), s.rights); assertEquals("mock", s.providerId)
    }
    @Test fun `categories load further pages`() = runBlocking { seed(); assertTrue(catalog.loadMore("hindi", 0).getOrThrow().hasMore); assertFalse(catalog.loadMore("hindi", 1).getOrThrow().hasMore); assertTrue(catalog.seriesInCategory("hindi").first().map { it.id }.containsAll(listOf("s1", "extra0", "extra1"))) }
    @Test fun `clearing catalog data keeps the library`() = runBlocking { seed(); library.setLiked("s1-1", true); catalog.clearMetadata(); assertTrue(catalog.isEmpty()); assertEquals("s1-1", library.liked().first().single().id) }
    @Test fun `podcast feeds are stored`() = runBlocking { val f = FeedStoreImpl(db.feeds()); f.add(PodcastFeed("https://a", "A", 1)); assertEquals("A", f.feeds().first().single().title); f.remove("https://a"); assertTrue(f.feeds().first().isEmpty()) }

    @Test fun `what a source couldn't load keeps its place`() = runBlocking {
        seed(); provider.series = provider.series.drop(2); provider.keep = setOf("s1"); provider.keepShelves = setOf("english"); catalog.refresh().getOrThrow(); assertEquals(setOf("s1", "s2", "s3", "s4", "s5"), catalog.series().first().map { it.id }.toSet()); assertTrue(catalog.seriesInCategory("hindi").first().any { it.id == "s1" })
    }
    @Test fun `an unknown size is counted once and survives a sync`() = runBlocking {
        provider.series = provider.series.map { it.copy(trackCount = 0) }; seed(); assertEquals(3, catalog.seriesById("s1").first()!!.trackCount); catalog.refresh(); assertEquals(3, catalog.seriesById("s1").first()!!.trackCount); val loads = provider.trackLoads; catalog.ensureTracks("s1"); assertEquals(loads, provider.trackLoads)
    }
    @Test fun `a track found by searching gets its series`() = runBlocking {
        seed(); provider.found = ProviderPage(tracks = listOf(AudioTrack("s4-1", "s4", "", 1, "Found", "", "a", "Osho"))); db.catalog().leaveHome(listOf("s4")); catalog.tidy(); assertNull(db.catalog().seriesNow("s4")); catalog.search(SearchRequest("found")); catalog.ensureTracks("s4").getOrThrow(); assertNotNull(catalog.seriesById("s4").first()); assertEquals(3, catalog.tracks("s4").first().size)
    }
    @Test fun `followed artists keep their titles`() = runBlocking { seed(); library.setFollowed("a", true); provider.series = provider.series.take(1); catalog.refresh(); catalog.tidy(); assertEquals(5, catalog.seriesByArtist("a").first().size) }
    @Test fun `an unreachable only source is named, not called empty`() = runBlocking { provider.failure = IOException("x"); second.series = emptyList(); providers = listOf(provider, second); assertTrue(catalog.refresh().isFailure); assertTrue("reach" in catalog.sync.value.error!!) }
    @Test fun `a failing source doesn't stop the pages of the others`() = runBlocking { providers = listOf(provider, second); seed(); second.failure = IOException("x"); assertEquals(CategoryPage(true, true), catalog.loadMore("hindi", 0).getOrThrow()); assertEquals(CategoryPage(false, true), catalog.loadMore("hindi", 1).getOrThrow()) }
    @Test fun `many stored matches don't hide what sources find`() = runBlocking {
        seed(); db.catalog().putTracks((1..200).map { AudioTrack("mock:x$it", "s1", "Deep Talks", it, "T$it", "", "a", "Osho", 1, providerId = "mock").toEntity() })
        provider.found = ProviderPage(tracks = listOf(AudioTrack("live", "live", "Deep Radio", 1, "Deep Radio", "", "st", "Station", 0, kind = TrackKind.RADIO))); val r = catalog.search(SearchRequest("deep")).results.tracks; assertTrue(r.any { it.title == "Deep Radio" }); assertTrue(r.size <= 61)
    }
    @Test fun `a sync without any answer is no success`() = runBlocking { provider.keep = setOf("s1"); provider.series = emptyList(); assertTrue(catalog.refresh().isFailure); assertEquals(0, settings.settings.value.lastSyncAt); assertNotNull(catalog.sync.value.error) }
    @Test fun `a kept shelf only protects its own source`() = runBlocking { providers = listOf(provider, second); seed(); provider.keepShelves = setOf("hindi"); second.series = emptyList(); catalog.refresh().getOrThrow(); assertTrue(catalog.series().first().none { it.providerId == "two" }) }
    @Test fun `an unknown length doesn't erase a position`() = runBlocking { seed(); library.recordProgress("s1-1", 40_000, 0); library.recordProgress("s1-1", 0, 0); assertEquals(40_000, library.resumePosition("s1-1")) }
    @Test fun `passing a track keeps its position`() = runBlocking { seed(); library.recordProgress("s1-1", 40_000, 60_000); library.recordProgress("s1-1", 0, 60_000); assertEquals(40_000, library.resumePosition("s1-1")); library.recordProgress("s1-1", 60_000, 60_000); library.recordProgress("s1-1", 200, 60_000); assertTrue(library.history().first().single().completed) }

    // Library
    @Test fun `history remembers positions and forgets finished ones`() = runBlocking {
        seed(); library.recordProgress("s1-1", 20_000, 60_000); assertEquals(20_000, library.resumePosition("s1-1"))
        library.recordProgress("s1-1", 60_000, 60_000); assertEquals(0, library.resumePosition("s1-1")); assertTrue(library.history().first().single().completed)
        library.clearHistory(); assertTrue(library.history().first().isEmpty())
    }
    @Test fun `clearing the history forgets the queue and the place in it`() = runBlocking {
        seed(); library.recordProgress("s1-1", 20_000, 60_000); library.savePlayback(PlaybackSnapshot(listOf("s1-1", "s1-2"), 1, 20_000, "Ctx", false, RepeatSetting.OFF)); library.clearHistory()
        assertNull(library.loadPlayback()); assertEquals(0, library.resumePosition("s1-1")); assertNull(db.library().queueState())
    }
    @Test fun `clearing the library takes everything and leaves the history`() = runBlocking {
        seed(); library.setLiked("s1-1", true); library.setSeriesSaved("s1", true); library.setFollowed("a", true); playlists.create("P").let { playlists.addTrack(it, "s1-2") }; library.recordProgress("s1-3", 20_000, 60_000); library.clearCollected()
        assertTrue(library.liked().first().isEmpty() && library.savedSeries().first().isEmpty() && library.followedArtists().first().isEmpty() && playlists.playlists().first().isEmpty()); assertEquals(1, library.history().first().size)
    }
    @Test fun `a removed series goes but not with what was liked`() = runBlocking {
        seed(); library.setSeriesSaved("s1", true); library.setLiked("s1-1", true); catalog.forget("s1")
        assertTrue(catalog.series().first().none { it.id == "s1" } && library.savedSeries().first().isEmpty()); assertEquals(listOf("s1-1"), catalog.tracks("s1").first().map { it.id }); assertEquals(1, library.liked().first().size)
        catalog.ensureTracks("s2").getOrThrow(); catalog.forget("s2"); assertNull(catalog.seriesById("s2").first()); assertTrue(catalog.tracks("s2").first().isEmpty())
        db.catalog().replaceTracks("s2", provider.tracks("s2").map { it.toEntity() }); assertTrue("a late answer brings nothing back", catalog.tracks("s2").first().isEmpty())
    }
    @Test fun `the same search in another spelling is kept once`() = runBlocking { listOf("Kabir", "zen", "kabir").forEach { library.addSearch(it); Thread.sleep(3) }; assertEquals(listOf("kabir", "zen"), library.recentSearches().first()) }
    @Test fun `queue survives`() = runBlocking {
        assertNull(library.loadPlayback()); val s = PlaybackSnapshot(listOf("a", "b", "a"), 2, 1234, "Ctx", true, RepeatSetting.ONE); library.savePlayback(s); assertEquals(s, library.loadPlayback())
        library.savePlayback(s.copy(index = 0, positionMs = 9), queueChanged = false); assertEquals(s.copy(index = 0, positionMs = 9), library.loadPlayback())
    }
    @Test fun `playlist operations`() = runBlocking {
        seed(); val id = playlists.create("  Morning  "); listOf("s1-1", "s1-2", "s1-3", "s1-2").forEach { playlists.addTrack(id, it) }
        assertEquals(3, playlists.playlist(id).first()!!.trackCount); assertEquals("Morning", playlists.playlist(id).first()!!.name)
        playlists.setTracks(id, listOf("s1-3", "s1-1")); assertEquals(listOf("s1-3", "s1-1"), playlists.tracks(id).first().map { it.id })
        playlists.removeTrack(id, "s1-3"); assertEquals(setOf(id), playlists.playlistsContaining("s1-1").first()); playlists.rename(id, "Evening"); assertEquals("Evening", playlists.playlists().first().single().name)
        playlists.delete(id); assertTrue(playlists.playlists().first().isEmpty()); assertTrue(playlists.playlistsContaining("s1-1").first().isEmpty())
    }

    // Preferences
    @Test fun `settings survive a restart`() = runBlocking {
        val file = File(temp.root, "t.preferences_pb")
        val changed = UserSettings(ThemeMode.LIGHT, showHindi = false, crossfadeSec = 4, discourseSpeed = 1.5f, eqEnabled = true, eqPreset = EqPreset.CUSTOM, eqBands = listOf(.1f, .2f, .3f, .4f, .5f), providerChoices = mapOf("radio" to true, "archive" to false))
        val first = CoroutineScope(Dispatchers.IO + SupervisorJob()); SettingsRepositoryImpl(PreferenceDataStoreFactory.create(scope = first) { file }).update { changed }; first.coroutineContext.job.cancelAndJoin()
        val second = CoroutineScope(Dispatchers.IO + SupervisorJob()); assertEquals(changed, SettingsRepositoryImpl(PreferenceDataStoreFactory.create(scope = second) { file }).settings.first()); second.cancel()
    }

    // Downloads
    private val audio = ByteArray(300_000) { (it % 251).toByte() }
    /** Serves [audio] and drops the connection after [breakAfter] bytes, [breaks] times. */
    private inner class Source(var breaks: Int = 0, val breakAfter: Int = 100_000, val error: Int? = null, val onRead: () -> Unit = {}) : DataSource.Factory {
        val starts = mutableListOf<Long>()
        override fun createDataSource() = object : BaseDataSource(true) {
            private var at = 0; private var end = 0; private var uri: Uri? = null
            override fun open(s: DataSpec): Long { error?.let { throw HttpDataSource.InvalidResponseCodeException(it, null, null, emptyMap(), s, ByteArray(0)) }; uri = s.uri; starts += s.position; at = s.position.toInt(); end = if (breaks > 0) at + breakAfter else audio.size; return (audio.size - at).toLong() }
            override fun read(b: ByteArray, o: Int, l: Int): Int { onRead(); if (at >= audio.size) return C.RESULT_END_OF_INPUT; if (at >= end) { breaks--; throw IOException("dropped") }; val n = minOf(l, end - at, audio.size - at); audio.copyInto(b, o, at, at + n); at += n; return n }
            override fun getUri() = uri
            override fun close() { uri = null }
        }
    }
    private fun runner(s: DataSource.Factory, free: Long = 1L shl 40, stream: suspend (String) -> StreamResult = provider::resolveStream) = DownloadRunner(db.downloads(), files, stream, s, retryDelayMs = 1, freeBytes = { free })
    private suspend fun item(id: String) = downloads.status(id).first()

    @Test fun `downloads the queue and removes files`() = runBlocking {
        seed(); downloads.enqueue(listOf("s1-1", "s1-2")); assertEquals(DownloadStatus.QUEUED, item("s1-1")!!.status)
        assertEquals(2, runner(Source()).run()); val f = File(downloads.localPath("s1-1")!!); assertArrayEquals(audio, f.readBytes()); assertEquals(DownloadStatus.COMPLETED, item("s1-2")!!.status)
        downloads.remove("s1-1"); assertFalse(f.exists()); assertNull(item("s1-1"))
    }
    @Test fun `a restored backup lists no missing files`() = runBlocking {
        seed(); downloads.enqueue(listOf("s1-1", "s1-2")); runner(Source()).run(); File(downloads.localPath("s1-1")!!).delete(); downloads.enqueue(listOf("s1-3")); downloads.forgetMissing()
        assertNull(item("s1-1")); assertEquals(DownloadStatus.COMPLETED, item("s1-2")!!.status); assertEquals(DownloadStatus.QUEUED, item("s1-3")!!.status)
    }
    @Test fun `the start removes files nobody knows and continues waiting downloads`() = runBlocking {
        var started = 0; val again = DownloadRepositoryImpl(db.downloads(), files) { started++ }
        seed(); again.enqueue(listOf("s1-1", "s1-2")); runner(Source()).run(); val lost = files.final("gone").apply { writeText("x") }; started = 0; again.forgetMissing(); assertFalse(lost.exists()); assertTrue(files.final("s1-1").exists()); assertEquals(0, started)
        again.enqueue(listOf("s1-3")); val part = files.partial("s1-3").apply { writeText("x") }; started = 0; again.forgetMissing(); assertTrue(part.exists()); assertEquals(1, started)
    }
    @Test fun `continues after a dropped connection`() = runBlocking { seed(); downloads.enqueue(listOf("s1-1")); val s = Source(breaks = 2); runner(s).run(); assertEquals(listOf(0L, 100_000L, 200_000L), s.starts); assertArrayEquals(audio, File(downloads.localPath("s1-1")!!).readBytes()) }
    @Test fun `fails after repeated drops and can be retried`() = runBlocking {
        seed(); downloads.enqueue(listOf("s1-1")); runner(Source(breaks = 99, breakAfter = 10)).run(); assertEquals(DownloadError.NETWORK, item("s1-1")!!.error)
        downloads.retryFailed(); runner(Source()).run(); assertEquals(DownloadStatus.COMPLETED, item("s1-1")!!.status); assertArrayEquals(audio, File(downloads.localPath("s1-1")!!).readBytes())
    }
    @Test fun `streaming only sources are refused`() = runBlocking {
        seed(); downloads.enqueue(listOf("s1-1", "s1-2")); runner(Source()) { if (it == "s1-1") StreamResult.Available("x", downloadable = false) else StreamResult.Unavailable("gone") }.run()
        assertEquals(DownloadError.NOT_PERMITTED, item("s1-1")!!.error); assertEquals(DownloadError.UNAVAILABLE, item("s1-2")!!.error)
    }
    @Test fun `a full disk is reported before downloading`() = runBlocking { seed(); downloads.enqueue(listOf("s1-1")); runner(Source(), free = 40_000_000).run(); assertEquals(DownloadError.STORAGE_FULL, item("s1-1")!!.error) }
    @Test fun `a busy source is asked again`() = runBlocking {
        seed(); downloads.enqueue(listOf("s1-1")); var asked = 0
        runner(Source()) { if (++asked < 3) throw com.sonivo.core.network.BusyException("busy") else provider.resolveStream(it) }.run(); assertEquals(3, asked); assertEquals(DownloadStatus.COMPLETED, downloads.downloads().first().single().status)
    }
    @Test fun `forbidden is final`() = runBlocking { seed(); downloads.enqueue(listOf("s1-1")); runner(Source(error = 403)).run(); assertEquals(DownloadError.NOT_PERMITTED, item("s1-1")!!.error) }
    @Test fun `cancelling while running leaves nothing behind`() = runBlocking {
        seed(); downloads.enqueue(listOf("s1-1")); var done = false
        runner(Source { if (!done) { done = true; runBlocking { db.downloads().delete("s1-1") } } }).run()
        assertNull(item("s1-1")); assertFalse(files.partial("s1-1").exists()); assertFalse(files.final("s1-1").exists())
    }
    @Test fun `pausing keeps the partial file for later`() = runBlocking {
        seed(); downloads.enqueue(listOf("s1-1")); var done = false
        runner(Source { if (!done) { done = true; runBlocking { downloads.pause("s1-1") } } }).run(); assertEquals(DownloadStatus.PAUSED, item("s1-1")!!.status)
        downloads.resume("s1-1"); runner(Source()).run(); assertArrayEquals(audio, File(downloads.localPath("s1-1")!!).readBytes())
    }

    // Streams
    @Test fun `a stream address is reused briefly and renewed after a failure`() {
        var asked = 0; val file = temp.newFile("a.bin").apply { writeBytes(audio) }
        val source = AudioSource(context, object : AudioStreamRepository { override suspend fun stream(trackId: String): StreamResult = when (trackId) { "gone" -> StreamResult.Unavailable("Gone"); "busy" -> throw CatalogException("Busy"); else -> { asked++; StreamResult.Available(Uri.fromFile(file).toString()) } } }, db.downloads(), okhttp3.OkHttpClient())
        fun open(id: String) = source.playback.createDataSource().let { d -> try { d.open(DataSpec(AudioSource.uri(id))).also { val b = ByteArray(8192); while (d.read(b, 0, b.size) != C.RESULT_END_OF_INPUT) Unit } } finally { d.close() } }
        assertEquals(audio.size.toLong(), open("x")); open("x"); assertEquals(1, asked); source.forget("x"); open("x"); assertEquals(2, asked)
        assertThrows(TrackUnavailableException::class.java) { open("gone") }; assertThrows(TrackUnavailableException::class.java) { open("busy") }
        assertTrue("nothing on disk", context.cacheDir.walk().none { it.isFile && it.length() > 100_000 })
    }

    // Migration
    @get:Rule val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SonivoDatabase::class.java)
    @Test fun `after an update from 1_0 the catalog is loaded again`() = runBlocking {
        migrations.createDatabase("u", 2).use { it.execSQL("INSERT INTO series VALUES ('old','Old','','','a','A',NULL,'SERIES','HINDI',3,5,NULL,0,'old')"); it.execSQL("INSERT INTO track VALUES ('old-1','old','Old',1,'T','','a','A',5,NULL,'DISCOURSE','HINDI',1,'t')"); it.execSQL("INSERT INTO liked VALUES ('old-1', 5)") }
        migrations.runMigrationsAndValidate("u", 5, true, *SonivoDatabase.MIGRATIONS).close()
        val updated = Room.databaseBuilder(context, SonivoDatabase::class.java, context.getDatabasePath("u").path).addMigrations(*SonivoDatabase.MIGRATIONS).allowMainThreadQueries().build()
        try { val c = CatalogRepositoryImpl(ProviderManager(ProviderRegistry { providers }, settings.settings.map { it.providerChoices }), updated.catalog(), settings); assertTrue(c.isEmpty()); c.tidy(); assertEquals("old-1", LibraryRepositoryImpl(updated.library()).liked().first().single().id); c.refresh().getOrThrow(); assertEquals(5, c.series().first().size) } finally { updated.close() }
    }
    @Test fun `version 1 data survives the update`() {
        migrations.createDatabase("m", 1).use { it.execSQL("INSERT INTO liked VALUES ('x', 5)"); it.execSQL("INSERT INTO playlist (name, createdAt) VALUES ('P', 1)"); it.execSQL("INSERT INTO track VALUES ('x','s','S',1,'T','','a','A',5,NULL,'DISCOURSE','HINDI',1,'t')") }
        migrations.runMigrationsAndValidate("m", 5, true, *SonivoDatabase.MIGRATIONS).use { d -> d.query("SELECT trackId FROM liked").use { c -> assertTrue(c.moveToFirst()); assertEquals("x", c.getString(0)) }; d.query("SELECT streamType, downloadable, title FROM track").use { c -> assertTrue(c.moveToFirst()); assertEquals("PROGRESSIVE", c.getString(0)); assertEquals(0, c.getInt(1)); assertEquals("T", c.getString(2)) }; d.query("SELECT COUNT(*) FROM transcript_line").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) } }
    }
}
