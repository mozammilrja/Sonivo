package com.sonivo.audio

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.sonivo.core.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Streams with every kind of trouble, from a server inside the test, through the app's real player. */
class StreamTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val player get() = app.player()
    private val state get() = player.state.value
    private val server = MockWebServer()
    private val asked = java.util.concurrent.ConcurrentHashMap<String, Int>()
    @Volatile private var answer: (String, Int) -> MockResponse = { _, _ -> MockResponse(404) }
    private fun asset(path: String): ByteArray = InstrumentationRegistry.getInstrumentation().context.assets.open(path).use { it.readBytes() }
    private fun file(path: String, type: String, bytes: ByteArray = asset(path)) = MockResponse.Builder().addHeader("Content-Type", type).body(Buffer().write(bytes)).build()
    private fun clip() = InstrumentationRegistry.getInstrumentation().targetContext.resources.openRawResource(com.sonivo.provider.mock.R.raw.sample_c).use { it.readBytes() }
    private fun position(): Long = runBlocking { player.position.first() }

    @Before fun setUp() {
        device.wakeUp(); device.executeShellCommand("wm dismiss-keyguard"); grantNotifications(); reset(); rule.waitFor(hasTestTag("cover"))
        server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest): MockResponse { val p = request.url.encodedPath.removePrefix("/"); return answer(p, asked.merge(p, 1, Int::plus)!!) } }
        server.start(java.net.InetAddress.getByName("127.0.0.1"), 0)
    }
    @After fun tearDown() { onMain { if (state.isPlaying) player.togglePlay() }; server.close(); reset() }

    private fun track(id: String, kind: TrackKind = TrackKind.MUSIC, type: StreamType = StreamType.PROGRESSIVE) = AudioTrack(id, "bamboo-silence", "Test", 1, id, "", "a", "A", 30_000, kind = kind, streamType = type, providerId = "mock")
    private fun serve(id: String, path: String) { app.provider().streams[id] = { StreamResult.Available("http://127.0.0.1:${server.port}/$path") } }
    /** Waits until the player has taken the new queue; before that it still shows the previous track and its error. */
    private fun play(vararg t: AudioTrack) { onMain { player.play(t.toList(), 0, "Test") }; until("queue taken") { state.queue.map { it.id } == t.map { it.id } } }

    @Test fun hlsWithRelativeSegments() { answer = { p, _ -> if (p.endsWith("m3u8")) file(p, "application/vnd.apple.mpegurl") else file(p, "video/mp2t") }; serve("h", "hls/index.m3u8"); play(track("h", type = StreamType.HLS)); until("HLS plays") { state.isPlaying && position() > 1_500 }; onMain { player.seekTo(15_000) }; until("HLS seeks") { state.isPlaying && position() > 15_500 } }

    @Test fun dashWithRelativeSegments() { answer = { p, _ -> file(p, if (p.endsWith("mpd")) "application/dash+xml" else "video/iso.segment") }; serve("d", "dash/index.mpd"); play(track("d", type = StreamType.DASH)); until("DASH plays") { state.isPlaying && position() > 1_500 }; assertTrue(asked.keys.any { "part" in it }) }

    @Test fun expiredAddressIsRenewedOnce() {
        var turn = 0; app.provider().streams["e"] = { turn++; StreamResult.Available("http://127.0.0.1:${server.port}/${if (turn == 1) "old" else "new"}") }; answer = { p, _ -> if (p == "old") MockResponse(403) else file(p, "audio/mp4", clip()) }; play(track("e")); until("plays with the new address") { state.isPlaying }; assertEquals(2, turn)
        serve("f", "gone"); answer = { _, _ -> MockResponse(403) }; play(track("f")); until("gives up", 10_000) { state.error != null }; assertEquals(2, asked["gone"])
    }

    @Test fun webPageInsteadOfAudioIsRefusedAtOnce() { answer = { p, _ -> file(p, "text/html", "<html>login</html>".toByteArray()) }; serve("w", "page"); play(track("w")); until("error", 6_000) { state.error != null }; assertEquals(1, asked["page"]); assertTrue(state.error, "doesn't offer" in state.error!!) }

    /** Nobody with access to the log may learn from an error where the audio came from. */
    @Test fun failedConnectionsNameNoServer() {
        val port = java.net.ServerSocket(0).use { it.localPort }; device.executeShellCommand("logcat -c"); app.provider().streams["c"] = { StreamResult.Available("http://127.0.0.1:$port/secret-episode") }
        play(track("c").copy(artworkUrl = "https://secret-cover.invalid/a.png")); until("gives up", 40_000) { state.error != null }; Thread.sleep(500)
        val own = device.executeShellCommand("logcat -d --pid=${android.os.Process.myPid()}").lines(); assertTrue("the error itself is logged", own.any { "Playback error" in it }); val leaks = own.filter { "secret-" in it || ":$port" in it }; assertTrue("$leaks", leaks.isEmpty())
    }

    /** Next has to work although the current stream has failed or is still being repeated. */
    @Test fun skippingAwayFromAFailedStream() {
        answer = { p, _ -> if (p == "good") file(p, "audio/mp4", clip()) else MockResponse(if (p == "bad") 403 else 503) }; serve("b", "bad"); serve("s", "slow"); serve("g", "good")
        play(track("b"), track("g")); until("failed", 10_000) { state.error != null }; onMain { player.next() }; until("next one plays") { state.isPlaying && state.current?.id == "g" }; assertNull(state.error)
        play(track("s"), track("g")); until("repeating", 6_000) { state.isBuffering }; onMain { player.next() }; until("next one plays") { state.isPlaying && state.current?.id == "g" }
    }

    /** Play and next in one breath, while the player still stands on an error. */
    @Test fun nextRightAfterPlayFollowingAnError() {
        answer = { p, _ -> if (p == "good") file(p, "audio/mp4", clip()) else MockResponse(403) }; serve("x0", "bad0"); serve("x1", "bad1"); serve("x2", "good")
        play(track("x0")); until("failed", 10_000) { state.error != null }
        onMain { player.play(listOf(track("x1"), track("x2")), 0, "Test"); player.next() }; until("next one plays") { state.isPlaying && state.current?.id == "x2" }; assertNull(state.error)
    }

    /** A listener who taps pause during a gap must not be surprised by sound later. */
    @Test fun pauseWhileReconnecting() {
        var broken = true; answer = { p, _ -> if (broken) MockResponse(503) else file(p, "audio/mp4", clip()) }; serve("p", "x"); play(track("p")); until("buffering", 6_000) { state.isBuffering }; onMain { player.togglePlay() }; until("paused", 3_000) { !state.isBuffering }; broken = false; Thread.sleep(8_000); assertFalse(state.isPlaying)
        onMain { player.togglePlay() }; until("plays when wanted") { state.isPlaying }
    }

    /** The server of a station hangs up: reconnect, don't switch to the next station. */
    @Test fun closedStationIsReconnected() {
        answer = { p, _ -> file(p, "audio/mp4", clip()) }; serve("r1", "one"); serve("r2", "two"); play(track("r1", TrackKind.RADIO), track("r2", TrackKind.RADIO)); until("station plays") { state.isPlaying }
        val seen = mutableSetOf<String?>(); until("connected again", 45_000) { seen += state.current?.id; (asked["one"] ?: 0) >= 2 && state.isPlaying }; assertEquals(setOf<String?>("r1"), seen)
    }

    @Test fun skippingKeepsAndResumesPositions() {
        val t = runBlocking { app.catalog().ensureTracks("ashtavakra"); app.catalog().tracks("ashtavakra").first() }; runBlocking { app.library().recordProgress(t[1].id, 90_000, t[1].durationMs) }
        onMain { player.play(t, 0, "x") }; until("first") { state.isPlaying }; onMain { player.next() }; until("second continues where it stopped") { state.current?.id == t[1].id && state.isPlaying && position() > 89_000 }
        onMain { player.next() }; until("third") { state.current?.id == t[2].id && state.isPlaying }; assertTrue(runBlocking { app.library().resumePosition(t[1].id) } >= 89_000)
    }

    /** Tracks that were only passed never made a sound and don't belong into the history. */
    @Test fun passedTracksLeaveNoHistory() {
        val t = runBlocking { app.catalog().ensureTracks("ashtavakra"); app.catalog().tracks("ashtavakra").first() }; onMain { player.play(t, 0, "x") }; until("first") { state.isPlaying }
        onMain { player.next(); player.next(); player.next() }; until("fourth") { state.current?.id == t[3].id && state.isPlaying }; Thread.sleep(500)
        val heard = runBlocking { app.library().history().first() }.map { it.track.id }; assertTrue(t[0].id in heard && t[3].id in heard); assertFalse(t[1].id in heard || t[2].id in heard)
    }

    @Test fun shuffledQueueShowsWhatReallyComesNext() {
        val t = runBlocking { app.catalog().ensureTracks("bamboo-silence"); app.catalog().tracks("bamboo-silence").first() }; onMain { player.play(t, 0, "x", shuffle = true) }; until("plays") { state.isPlaying && state.shuffle }; until("every other track follows") { state.upNext.size == t.size - 1 }
        repeat(3) { val expected = state.upNext.first().id; onMain { player.next() }; until("the announced track") { state.current?.id == expected } }
        val extra = track("extra"); serve("extra", "good"); answer = { p, _ -> file(p, "audio/mp4", clip()) }; onMain { player.addToQueue(listOf(extra)) }; until("play next is next") { state.upNext.firstOrNull()?.id == "extra" }
    }
}
