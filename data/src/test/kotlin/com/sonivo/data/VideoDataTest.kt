package com.sonivo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sonivo.core.model.*
import com.sonivo.data.db.SonivoDatabase
import com.sonivo.data.repo.LibraryRepositoryImpl
import com.sonivo.data.repo.VideoRepositoryImpl
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class Videos : VideoSource {
    override var access: ProviderAccess = ProviderAccess.Ready
    override val topics = listOf(VideoTopic("Rock", "rock", 0))
    override fun query(section: HomeSectionType) = "more"
    val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    var problem: VideoProblem? = null
    var pause = 0L
    var title = "Song"
    private suspend fun <T> say(what: String, v: T): T { asked += what; delay(pause); problem?.let { throw VideoException(it) }; return v }
    fun v(id: String) = Video(id, "$title $id", "UC1", "Label", "https://p", 200_000, 5, allowedIn = setOf("IN", "US"), blockedIn = setOf("DE"), language = "hi")
    override suspend fun section(type: HomeSectionType, region: String, page: String?) = say("$type $region ${page ?: 1}", VideoPage(listOf(v("a$page"), v("b$page")), if (page == null) "2" else null))
    override suspend fun artists() = say("artists", listOf(VideoChannel("UC1", "Label", null, "", "UU1")))
    override suspend fun search(query: String, region: String, language: String?, page: String?) = say("search $query", VideoPage(listOf(v("s"))))
    override suspend fun videos(ids: List<String>) = say("videos ${ids.joinToString()}", ids.filter { it != "gone" }.map(::v))
    override suspend fun channel(id: String) = say("channel", if (id == "UC1") VideoChannel(id, "Label", null, "", "UU1") else null)
    override suspend fun uploads(channel: VideoChannel, page: String?) = say("uploads ${channel.uploads}", VideoPage(listOf(v("u"))))
    override suspend fun playlists(channelId: String) = say("playlists", listOf(VideoPlaylist("PL", "Best", "Label", null, 3)))
    override suspend fun labelPlaylists() = say("label playlists", listOf(VideoPlaylist("PL", "Best", "Label", null, 3)))
    override suspend fun searchChannels(query: String) = say("channels $query", listOf(VideoChannel("UC1", "Label")))
    override suspend fun searchPlaylists(query: String) = say("playlists $query", listOf(VideoPlaylist("PL", "Best", "Label", null, 3)))
    override suspend fun playlist(id: String, page: String?) = say("playlist", VideoPage(listOf(v("p"))))
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class VideoDataTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SonivoDatabase::class.java).allowMainThreadQueries().build()
    private val source = Videos()
    private val settings = object : SettingsRepository { override val settings = MutableStateFlow(UserSettings(youTubeAgreedAt = 1)); override suspend fun update(transform: (UserSettings) -> UserSettings) { settings.value = transform(settings.value) } }
    private var now = 1_800_000_000_000L
    private val repo = VideoRepositoryImpl(source, db.videos(), settings, { "in" }, { now })
    private val hour = 3_600_000L; private val day = 24 * hour
    private fun Result<*>.problem() = (exceptionOrNull() as? VideoException)?.problem
    private fun count(table: String) = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }
    @After fun close() = db.close()

    @Test fun `nothing is requested before the listener agrees`() = runBlocking {
        settings.settings.value = UserSettings(); assertEquals(VideoAccess.ASK, repo.access.first())
        assertEquals(VideoProblem.OFF, repo.section(HomeSectionType.HINDI).problem()); assertEquals(VideoProblem.OFF, repo.search("x").problem()); assertEquals(VideoProblem.OFF, repo.playlists("UC1").problem()); assertEquals(VideoProblem.OFF, repo.video("a").problem()); assertTrue(source.asked.isEmpty())
        repo.agree(); assertEquals(VideoAccess.ON, repo.access.first()); assertTrue(repo.section(HomeSectionType.HINDI).isSuccess)
        source.access = ProviderAccess.Blocked("no key"); assertEquals(VideoAccess.MISSING, repo.access.first()); assertEquals(VideoProblem.NOT_CONFIGURED, repo.section(HomeSectionType.HINDI).problem())
    }

    @Test fun `switching off deletes what came from YouTube but keeps the listener's choice`() = runBlocking {
        repo.section(HomeSectionType.HINDI); repo.artists(); repo.search("words"); repo.setSaved("a", true); repo.switchOff()
        assertEquals(VideoAccess.OFF, repo.access.first()); listOf("video", "video_page", "video_channel").forEach { assertEquals(it, 0, count(it)) }; assertEquals(listOf("a" to null), repo.saved().first())
    }

    @Test fun `a shelf costs one request for hours and pages are kept apart`() = runBlocking {
        val p = repo.section(HomeSectionType.HINDI).getOrThrow(); assertEquals(p, repo.section(HomeSectionType.HINDI).getOrThrow()); assertEquals(listOf("HINDI IN 1"), source.asked)
        assertEquals(listOf("a2", "b2"), repo.more(HomeSectionType.HINDI, p.next!!).getOrThrow().videos.map { it.id }); assertNull(repo.more(HomeSectionType.HINDI, "2").getOrThrow().next); assertEquals(2, source.asked.size)
        assertEquals("restrictions survive the database", source.v("anull"), p.videos[0]); assertEquals(source.v("anull"), repo.section(HomeSectionType.HINDI).getOrThrow().videos[0])
        now += 13 * hour; repo.section(HomeSectionType.HINDI); assertEquals(3, source.asked.size)
    }

    @Test fun `a new first page drops the old following pages`() = runBlocking { repo.section(HomeSectionType.HINDI); repo.more(HomeSectionType.HINDI, "2"); repo.section(HomeSectionType.TAMIL); repo.more(HomeSectionType.TAMIL, "2"); now += 6 * 60_000; repo.section(HomeSectionType.HINDI, refresh = true); repo.more(HomeSectionType.HINDI, "2"); repo.more(HomeSectionType.TAMIL, "2"); assertEquals(2, source.asked.count { it == "HINDI IN 2" }); assertEquals(1, source.asked.count { it == "TAMIL IN 2" }) }
    @Test fun `opening videos leaves no record`() = runBlocking { repo.section(HomeSectionType.HINDI); repo.video("anull").getOrThrow(); assertEquals("known from the shelf", 1, source.asked.size); repo.video("x").getOrThrow(); assertEquals("only the shelf", 1, count("video_page")) }
    @Test fun `deleting the library also deletes saved videos that a build without a key hides`() = runBlocking { repo.setSaved("a", true); source.access = ProviderAccess.Blocked("no key"); assertTrue(repo.saved().first().isEmpty()); assertEquals(1, count("saved_video")); repo.clearSaved(); assertEquals(0, count("saved_video")) }
    @Test fun `undo puts a saved video back in its place`() = runBlocking { repo.setSaved("a", true); now++; repo.setSaved("b", true); now++; repo.setSaved("a", false); now++; repo.setSaved("a", true); assertEquals(listOf("b", "a"), repo.saved().first().map { it.first }) }
    @Test fun `an answer that arrives after switching off is not stored`() = runBlocking { repo.setSaved("a", true); source.pause = 100; val late = listOf(async { repo.refreshSaved() }, async { repo.section(HomeSectionType.HINDI) }, async { repo.video("v") }); delay(40); repo.switchOff(); assertTrue(late.awaitAll().all { it.isFailure }); assertEquals(0, count("video")) }
    @Test fun `channels and playlists are searched once and forgotten with the consent`() = runBlocking { repeat(2) { repo.searchChannels("Zee "); repo.searchPlaylists("zee"); repo.labelPlaylists() }; assertEquals(3, source.asked.size); repo.switchOff(); assertEquals(VideoProblem.OFF, repo.searchChannels("zee").problem()); repo.agree(); repo.searchChannels("zee"); assertEquals(4, source.asked.size) }
    @Test fun `asking again and again doesn't burn the budget`() = runBlocking { repo.section(HomeSectionType.HINDI); repo.section(HomeSectionType.HINDI, refresh = true); assertEquals(1, source.asked.size); now += 6 * 60_000; repo.section(HomeSectionType.HINDI, refresh = true); assertEquals(2, source.asked.size) }

    @Test fun `two screens asking at once cause one request`() = runBlocking { source.pause = 50; List(5) { async(Dispatchers.Default) { repo.section(HomeSectionType.TAMIL) } }.awaitAll().forEach { assertTrue(it.isSuccess) }; assertEquals(1, source.asked.size) }

    @Test fun `a failure shows the older answer and only its own shelf suffers`() = runBlocking {
        repo.section(HomeSectionType.HINDI); now += 2 * day; source.problem = VideoProblem.QUOTA
        val p = repo.section(HomeSectionType.HINDI).getOrThrow(); assertTrue(p.stale); assertEquals(VideoProblem.QUOTA, p.problem); assertEquals(2, p.videos.size)
        assertEquals(VideoProblem.QUOTA, repo.section(HomeSectionType.TAMIL).problem()); now += 28 * day; assertEquals("too old to show", VideoProblem.QUOTA, repo.section(HomeSectionType.HINDI).problem())
    }

    @Test fun `nothing from YouTube outlives thirty days`() = runBlocking {
        repo.section(HomeSectionType.HINDI); repo.artists(); repo.setSaved("anull", true); now += 25 * day; repo.tidy(); assertTrue(count("video") > 0)
        now += 2 * day; assertEquals("hidden even before the clean-up", null, repo.saved().first().single().second); repo.tidy(); listOf("video", "video_page", "video_channel").forEach { assertEquals(it, 0, count(it)) }; assertEquals(listOf("anull" to null), repo.saved().first())
        repo.refreshSaved(); assertEquals("Song anull", repo.saved().first().single().second!!.title)
        now -= 40 * day; repo.tidy(); assertEquals("the clock was wrong", 0, count("video"))
    }

    @Test fun `the same words are searched once a day and can be forgotten`() = runBlocking {
        repo.search("Arijit  Singh "); repo.search("arijit singh"); assertEquals(listOf("search arijit singh"), source.asked)
        LibraryRepositoryImpl(db.library()).clearSearches(); assertEquals(0, count("video_page")); repo.search("arijit singh"); assertEquals(2, source.asked.size)
    }

    @Test fun `saved videos come newest first and vanished ones stay as numbers`() = runBlocking {
        repo.setSaved("a", true); now++; repo.setSaved("gone", true); now++; repo.setSaved("b", true); repo.refreshSaved(); assertEquals(listOf("b", "gone", "a"), repo.saved().first().map { it.first }); assertEquals(listOf(true, false, true), repo.saved().first().map { it.second != null })
        assertTrue(repo.isSaved("a").first()); repo.setSaved("a", false); assertFalse(repo.isSaved("a").first())
    }

    @Test fun `video and channel pages`() = runBlocking {
        assertEquals("Song x", repo.video("x").getOrThrow().title); assertEquals(VideoProblem.NOT_FOUND, repo.video("gone").problem()); assertEquals("Label", repo.channel("UC1").getOrThrow().title); assertEquals(VideoProblem.NOT_FOUND, repo.channel("UC2").problem())
        assertEquals("u", repo.uploads("UC1").getOrThrow().videos.single().id); assertTrue("uploads UU1" in source.asked); assertEquals("PL", repo.playlists("UC1").getOrThrow().single().id); assertEquals("p", repo.playlist("PL").getOrThrow().videos.single().id)
    }

    @Test fun `a video can never be resolved as audio`() = runBlocking {
        val manager = ProviderManager(ProviderRegistry { emptyList() }, MutableStateFlow(mapOf("youtube" to true)))
        assertTrue(manager.resolve("youtube:dQw4w9WgXcQ") is StreamResult.Unavailable)
        // The compiler already keeps videos out; this makes sure that no audio table ever holds one.
        repo.section(HomeSectionType.HINDI); repo.setSaved("anull", true); listOf("track", "series", "queue_item", "download", "playlist_track", "history").forEach { assertEquals(it, 0, count(it)) }
    }
}
