package com.sonivo.core.model

import org.junit.Assert.*
import org.junit.Test

class ModelTest {
    @Test fun `durations are formatted and parsed`() {
        assertEquals("0:05", Durations.clock(5_000)); assertEquals("58:20", Durations.clock(3_500_000)); assertEquals("1:04:12", Durations.clock(3_852_000)); assertEquals("0:00", Durations.clock(-5))
        assertEquals(6_977_000, Durations.parse("01:56:17")); assertEquals(0, Durations.parse("abc")); assertEquals(0, Durations.parse(null)); assertEquals(0, Durations.parse("1:2:3:4"))
        assertEquals("94 h 12 min", Durations.long((94 * 60 + 12) * 60_000L)); assertEquals("58 min", Durations.long(58 * 60_000L))
    }

    @Test fun `hindi titles are found by latin spelling`() {
        val key = SearchText.key("अष्टावक्र महागीता", "Ashtavakra Mahageeta")
        listOf("ashtavakra", "Ashtavakra Mahageeta", "ashtawakra", "mahagita", "अष्टावक्र").forEach { q -> assertTrue(q, SearchText.fold(q) in key || q.lowercase() in key) }
        // Without any Latin title, transliteration alone has to do it.
        assertTrue(SearchText.fold("geeta darshan") in SearchText.key("गीता दर्शन"))
        assertTrue(SearchText.fold("dhyan sutra") in SearchText.key("ध्यान सूत्र"))
        assertFalse(SearchText.fold("xyz123") in key)
    }

    @Test fun `sizes`() { assertEquals("1.2 GB", Sizes.format(1_200_000_000)); assertEquals("68 MB", Sizes.format(68_400_000)); assertEquals("12 KB", Sizes.format(12_300)); assertEquals("0 B", Sizes.format(0)) }

    @Test fun `a track counts as finished near its end`() {
        assertFalse(PlaybackRules.isCompleted(1_000, 3_600_000)); assertTrue(PlaybackRules.isCompleted(3_590_000, 3_600_000)); assertTrue(PlaybackRules.isCompleted(30_000, 30_000))
        assertFalse(PlaybackRules.isCompleted(20_000, 30_000)); assertFalse(PlaybackRules.isCompleted(5_000, 0))
    }

    @Test fun `speed applies to discourses only`() {
        val t = AudioTrack("a", "s", "S", 1, "T", "", "x", "X")
        assertEquals(1.5f, PlaybackRules.speedFor(t, 1.5f)); assertEquals(1f, PlaybackRules.speedFor(t.copy(kind = TrackKind.MUSIC), 1.5f)); assertEquals(1f, PlaybackRules.speedFor(null, 1.5f))
    }

    @Test fun `fades only where wanted`() {
        fun v(pos: Long, dur: Long = 100_000, fade: Long = 4_000, i: Boolean = true, o: Boolean = true) = PlaybackRules.fadeVolume(pos, dur, fade, i, o)
        assertEquals(1f, v(0, fade = 0)); assertEquals(.5f, v(2_000)); assertEquals(1f, v(2_000, i = false)); assertEquals(1f, v(50_000)); assertEquals(.25f, v(99_000)); assertEquals(1f, v(99_000, o = false)); assertEquals(1f, v(1, dur = 6_000))
    }

    @Test fun `up next follows the current track`() {
        val q = (1..4).map { AudioTrack("$it", "s", "S", it, "T$it", "", "x", "X") }
        assertEquals(listOf("3", "4"), PlayerState(q[1], queue = q, index = 1).upNext.map { it.id }); assertTrue(PlayerState().upNext.isEmpty()); assertEquals("shuffled", listOf("4", "1"), PlayerState(q[1], queue = q, index = 1, following = listOf(3, 0)).upNext.map { it.id })
    }
}
