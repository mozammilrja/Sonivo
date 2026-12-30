package com.sonivo.intruder

import android.content.ComponentName
import android.content.Context
import android.media.browse.MediaBrowser as PlatformBrowser
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * This test runs as its own app with its own user id and tries to read what the listener plays from the installed debug build.
 * Run it with scripts/intruder-test.sh.
 */
class IntruderTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context: Context = inst.targetContext
    private val service = ComponentName("com.sonivo.audio.debug", "com.sonivo.service.playback.PlaybackService")
    private fun <T> main(f: () -> T): T { var r: Result<T>? = null; inst.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }

    @Before fun separateApp() { assumeTrue(runCatching { context.packageManager.getServiceInfo(service, 0) }.isSuccess); assertNotEquals("com.sonivo.audio.debug", context.packageName) }

    @Test fun cannotSeeQueueOrCurrentTrack() {
        val c = try { main { MediaController.Builder(context, SessionToken(context, service)).buildAsync() }.get(10, TimeUnit.SECONDS) } catch (_: ExecutionException) { return } // refused: good
        try { Thread.sleep(800); main { assertEquals("current track", "null", "${c.mediaMetadata.title}"); assertEquals("queue length", 0, c.mediaItemCount) } } finally { main { c.release() } }
    }

    @Test fun cannotBrowseHistoryOrLikes() {
        val b = try { main { MediaBrowser.Builder(context, SessionToken(context, service)).buildAsync() }.get(10, TimeUnit.SECONDS) } catch (_: ExecutionException) { return }
        try { for (id in listOf("recent", "liked", "library", "root")) { val r = main { b.getChildren(id, 0, 50, null) }.get(10, TimeUnit.SECONDS); assertNull("folder $id", r.value) } } finally { main { b.release() } }
    }

    /** The older platform interface is a second way in. */
    @Test fun cannotUseThePlatformBrowser() {
        val done = CountDownLatch(1); var token: Any? = null; var root: String? = null; lateinit var b: PlatformBrowser
        main { b = PlatformBrowser(context, service, object : PlatformBrowser.ConnectionCallback() {
            override fun onConnected() { token = b.sessionToken; root = b.root; done.countDown() }
            override fun onConnectionFailed() = done.countDown()
        }, null).also { it.connect() } }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        val title = (token as? android.media.session.MediaSession.Token)?.let { android.media.session.MediaController(context, it).metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) }
        main { b.disconnect() }
        assertNull("current track through the platform session, root=$root", title); assertNull("session token", token)
    }
}
