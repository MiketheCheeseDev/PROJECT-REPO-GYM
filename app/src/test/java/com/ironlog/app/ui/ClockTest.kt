package com.ironlog.app.ui

import com.ironlog.app.health.HealthState
import com.ironlog.app.ui.components.dayAndClock
import com.ironlog.app.ui.components.formatClock
import com.ironlog.app.ui.health.lastSyncText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/** Times of day follow the phone's 12 or 24 hour setting everywhere. */
class ClockTest {
    private val utc = ZoneOffset.UTC
    private val evening = LocalDateTime.of(2026, 12, 18, 18, 5).toInstant(utc).toEpochMilli()

    @Test fun twentyFourHour() = assertEquals("18:05", formatClock(evening, is24Hour = true, zone = utc, locale = Locale.US))

    @Test fun twelveHour() = assertEquals("6:05 PM", formatClock(evening, is24Hour = false, zone = utc, locale = Locale.US))

    @Test fun historyDateFollowsTheSetting() {
        assertEquals("Fri, 18 Dec · 18:05", dayAndClock(evening, is24Hour = true, zone = utc, locale = Locale.US))
        assertEquals("Fri, 18 Dec · 6:05 PM", dayAndClock(evening, is24Hour = false, zone = utc, locale = Locale.US))
    }

    @Test fun lastSyncFollowsTheSetting() {
        val state = HealthState(enabled = true, lastSyncAt = evening)
        assertEquals("Last synced today at 18:05", lastSyncText(state, evening + 60_000, utc, is24Hour = true, locale = Locale.US))
        assertEquals("Last synced today at 6:05 PM", lastSyncText(state, evening + 60_000, utc, is24Hour = false, locale = Locale.US))
    }
}
