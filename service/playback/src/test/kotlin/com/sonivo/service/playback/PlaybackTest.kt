package com.sonivo.service.playback

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sonivo.core.model.*
import com.sonivo.data.download.AudioSource
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PlaybackTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val track = AudioTrack("s/1 ?", "s", "गीता", 7, "विषाद", "Vishad", "osho", "Osho", 60_000, "art:ripple", TrackKind.DISCOURSE, ContentLanguage.HINDI, true, "archive", Rights("CC BY 4.0", "https://l", "By A"), StreamType.HLS, true)

    @Test fun `tracks survive the trip through the media session`() {
        val item = MediaItems.of(context, track, "Ctx"); assertEquals(track, MediaItems.track(item)); assertEquals("Ctx", MediaItems.context(item)); assertEquals("07. विषाद", item.mediaMetadata.title)
        assertEquals("android.resource://${context.packageName}/drawable/art_ripple", item.mediaMetadata.artworkUri.toString()); assertNull(MediaItems.track(null)); assertEquals("application/x-mpegURL", item.localConfiguration!!.mimeType)
    }
    @Test fun `track addresses are escaped`() { assertEquals("s/1 ?", AudioSource.trackId(AudioSource.uri("s/1 ?"))); assertNull(AudioSource.trackId(android.net.Uri.parse("https://track/x"))) }
    @Test fun `only passing trouble is repeated`() {
        val spec = androidx.media3.datasource.DataSpec(android.net.Uri.EMPTY)
        fun http(code: Int) = androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(code, null, null, emptyMap(), spec, ByteArray(0))
        val lost = androidx.media3.datasource.HttpDataSource.HttpDataSourceException(java.net.UnknownHostException(), spec, 2001, 1)
        assertEquals("while asking for the address", 1_000L, StreamRetry.delay(java.io.IOException("x", java.net.UnknownHostException()), 1))
        val never = androidx.media3.common.C.TIME_UNSET
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 5_000L), (1..4).map { StreamRetry.delay(lost, it) }); assertEquals(never, StreamRetry.delay(lost, StreamRetry.RETRIES + 1)); assertEquals(1_000L, StreamRetry.delay(http(403), 1)); assertEquals(never, StreamRetry.delay(http(403), 2)); assertTrue(StreamRetry.delay(http(503), 3) > 0)
        listOf(com.sonivo.data.download.TrackUnavailableException("x"), java.io.IOException(com.sonivo.core.network.UnexpectedContentException("text/html")), com.sonivo.core.network.UnsafeUrlException("x")).forEach { assertEquals(never, StreamRetry.delay(it, 1)) }
    }
    @Test fun `repeat modes convert both ways`() = RepeatSetting.entries.forEach { assertEquals(it, PlaybackService.repeatOf(PlaybackService.repeatMode(it))) }
    @Test fun `only the system and known browsers may read the library`() {
        val pm = context.packageManager; val shadow = org.robolectric.Shadows.shadowOf(pm)
        fun install(name: String, uid: Int, system: Boolean) = shadow.installPackage(android.content.pm.PackageInfo().apply { packageName = name; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = name; this.uid = uid; flags = if (system) android.content.pm.ApplicationInfo.FLAG_SYSTEM else 0 } })
        install("com.google.android.projection.gearhead", 10_100, false); install("com.android.bluetooth", 1_002, true); install("com.nosy.app", 10_200, false)
        assertTrue(Callers.allowed(pm, "com.google.android.projection.gearhead", 10_100)); assertTrue(Callers.allowed(pm, "com.android.bluetooth", 1_002))
        assertFalse(Callers.allowed(pm, "com.nosy.app", 10_200)); assertFalse("claimed name, wrong user", Callers.allowed(pm, "com.google.android.projection.gearhead", 10_200)); assertFalse(Callers.allowed(pm, "not.installed", 1))
    }
    @Test fun `equalizer levels`() {
        assertEquals(0, AudioEffects.level(.5f, -1500, 1500)); assertEquals(1000, AudioEffects.level(1f, -1500, 1500)); assertEquals(-600, AudioEffects.level(0f, -600, 600))
        val g = EqPreset.SPOKEN_WORD.gains; assertEquals(g[0], AudioEffects.gainAt(30, g)); assertEquals(g[2], AudioEffects.gainAt(910, g), .001f); assertEquals(g[4], AudioEffects.gainAt(20_000, g)); assertTrue(AudioEffects.gainAt(400, g) in g[1]..g[2])
    }
}
