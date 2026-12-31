package com.sonivo.feature.library

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DayLabelTest {
    private val today = LocalDate.of(2026, 12, 30)
    private fun label(d: LocalDate) = dayLabel(RuntimeEnvironment.getApplication().resources, d.atTime(23, 59).toInstant(ZoneOffset.UTC).toEpochMilli(), today, ZoneOffset.UTC)
    @Test fun `history is grouped by day`() { assertEquals("Today", label(today)); assertEquals("Yesterday", label(today.minusDays(1))); assertEquals("5 March", label(LocalDate.of(2026, 3, 5))); assertEquals("5 March 2025", label(LocalDate.of(2025, 3, 5))) }
}
