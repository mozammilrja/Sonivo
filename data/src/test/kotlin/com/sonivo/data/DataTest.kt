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
import com.sonivo.data.download.*
import com.sonivo.data.repo.*
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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

private class FakeProvider : AudioCatalogProvider {
    override val info = ProviderInfo("fake", "Fake", "", null, true)
    var failure: Exception? = null
    var series = (1..5).map { AudioSeries("s$it", if (it == 1) "गीता दर्शन" else "Series $it", artistId = "a", artistName = "Osho", language = if (it % 2 == 1) ContentLanguage.HINDI else ContentLanguage.ENGLISH, trackCount = 3, categoryIds = listOf(if (it % 2 == 1) "hindi" else "english")) }
    var trackLoads = 0
    var pageDelay = 0L
    private fun <T> guarded(v: T): T { failure?.let { throw it }; return v }
    override suspend fun getCategories() = guarded(listOf(AudioCategory("hindi", "Hindi"), AudioCategory("english", "English")))
    override suspend fun getArtists() = guarded(listOf(Artist("a", "Osho", "Speaker")))
    override suspend fun getSeriesPage(page: Int): SeriesPage { delay(pageDelay); return guarded(SeriesPage(series.drop(page * 2).take(2), series.size, (page + 1) * 2 < series.size)) }
    override suspend fun getSeries(id: String) = series.firstOrNull { it.id == id }
    override suspend fun getTracks(seriesId: String): List<AudioTrack> { trackLoads++; return guarded((1..3).map { AudioTrack("$seriesId-$it", seriesId, "Series", it, "Track $it", "", "a", "Osho", 60_000, language = series.first { s -> s.id == seriesId }.language) }) }
    override suspend fun search(query: String): List<AudioTrack> = guarded(emptyList())
    override suspend fun getStreamUrl(trackId: String): StreamResult = StreamResult.Available("mem://$trackId", downloadable = true)
    override suspend fun getTranscript(trackId: String) = guarded(listOf(TranscriptLine(0, "Line")))
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DataTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, SonivoDatabase::class.java).allowMainThreadQueries().build()
    private val provider = FakeProvider()
    private val settings = FakeSettings()
    private val catalog = CatalogRepositoryImpl(provider, db.catalog(), settings)
    private val library = LibraryRepositoryImpl(db.library())
    private val playlists = PlaylistRepositoryImpl(db.playlists())
    private val files = DownloadFiles(context)
    private val downloads = DownloadRepositoryImpl(db.downloads(), files) { }
    @get:Rule val temp = TemporaryFolder()
    @After fun close() = db.close()

    private suspend fun seed() { catalog.refresh().getOrThrow(); catalog.ensureTracks("s1").getOrThrow() }

    // Catalog
    @Test fun `refresh reads every page and reports progress`() = runBlocking {
        catalog.refresh().getOrThrow()
        assertEquals(5, catalog.series().first().size); assertEquals(SyncState(false, 5, 5), catalog.sync.value); assertEquals(3, catalog.seriesInCategory("hindi").first().size); assertTrue(settings.settings.value.lastSyncAt > 0)
    }
    @Test fun `a failed refresh keeps the old catalog`() = runBlocking {
        seed(); provider.failure = IOException("down")
        assertTrue(catalog.refresh().isFailure); assertEquals(5, catalog.series().first().size); assertNotNull(catalog.sync.value.error)
    }
    @Test fun `a sync finishes although its screen was closed`() = runBlocking {
        provider.pageDelay = 50; val screen = launch { catalog.refresh() }; delay(70); screen.cancelAndJoin()
        withTimeout(5_000) { catalog.sync.first { !it.running && it.done == 5 } }; assertEquals(5, catalog.series().first().size)
    }
    @Test fun `tracks load once and vanished series keep what the user owns`() = runBlocking {
        seed(); catalog.ensureTracks("s1"); assertEquals(1, provider.trackLoads)
        library.setLiked("s1-2", true); provider.series = provider.series.drop(1); catalog.refresh().getOrThrow()
        assertEquals(listOf("s1-2"), library.liked().first().map { it.id }); assertNull(catalog.track("s1-1"))
    }
    @Test fun `hidden languages disappear`() = runBlocking { seed(); settings.update { it.copy(showHindi = false) }; assertTrue(catalog.series().first().all { it.language == ContentLanguage.ENGLISH }) }
    @Test fun `search works offline, in transliteration and reports failure only without matches`() = runBlocking {
        seed(); provider.failure = IOException("down")
        assertEquals("s1", catalog.search("geeta", 10).getOrThrow().series.single().id)
        assertTrue(catalog.search("zzz", 10).isFailure); provider.failure = null; assertTrue(catalog.search("zzz", 10).getOrThrow().isEmpty)
        assertTrue("wildcards are literal", catalog.search("%", 10).getOrThrow().isEmpty)
    }
    @Test fun `transcripts are kept for offline use`() = runBlocking { assertEquals(1, catalog.transcript("s1-1").size); provider.failure = IOException(); assertEquals("Line", catalog.transcript("s1-1").single().text) }

    // Library
    @Test fun `history remembers positions and forgets finished ones`() = runBlocking {
        seed(); library.recordProgress("s1-1", 20_000, 60_000); assertEquals(20_000, library.resumePosition("s1-1"))
        library.recordProgress("s1-1", 60_000, 60_000); assertEquals(0, library.resumePosition("s1-1")); assertTrue(library.history().first().single().completed)
        library.clearHistory(); assertTrue(library.history().first().isEmpty())
    }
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
        val changed = UserSettings(ThemeMode.LIGHT, showHindi = false, crossfadeSec = 4, discourseSpeed = 1.5f, eqEnabled = true, eqPreset = EqPreset.CUSTOM, eqBands = listOf(.1f, .2f, .3f, .4f, .5f))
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
    private fun runner(s: DataSource.Factory, free: Long = 1L shl 40, stream: suspend (String) -> StreamResult = provider::getStreamUrl) = DownloadRunner(db.downloads(), files, stream, s, retryDelayMs = 1, freeBytes = { free })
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

    // Migration
    @get:Rule val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SonivoDatabase::class.java)
    @Test fun `version 1 data survives the update`() {
        migrations.createDatabase("m", 1).use { it.execSQL("INSERT INTO liked VALUES ('x', 5)"); it.execSQL("INSERT INTO playlist (name, createdAt) VALUES ('P', 1)") }
        migrations.runMigrationsAndValidate("m", 2, true, *SonivoDatabase.MIGRATIONS).use { d -> d.query("SELECT trackId FROM liked").use { c -> assertTrue(c.moveToFirst()); assertEquals("x", c.getString(0)) }; d.query("SELECT COUNT(*) FROM transcript_line").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) } }
    }
}
