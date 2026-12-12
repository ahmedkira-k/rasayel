package io.github.ahmedkirak.rasayel

import io.github.ahmedkirak.rasayel.core.PopupRetry
import io.github.ahmedkirak.rasayel.core.Schedule
import io.github.ahmedkirak.rasayel.core.ScheduleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class PopupRetryTest {
    private fun t(h: Int, m: Int, s: Int = 0) = LocalDateTime.of(2026, 12, 12, h, m, s)
    private val hourly = ScheduleSettings(mode = "interval", intervalMinutes = 60)

    @Test fun capsAtTwentyMinutes() {
        assertEquals(t(13, 35), PopupRetry.until(t(13, 15), hourly, t(14, 15)))
    }

    @Test fun halfWayWhenMessagesAreClose() {
        val every10 = hourly.copy(intervalMinutes = 10)
        assertEquals(t(13, 20), PopupRetry.until(t(13, 15), every10, t(13, 25)))
    }

    @Test fun shortIntervalGetsOneRetry() {
        val every5 = hourly.copy(intervalMinutes = 5)
        val u = PopupRetry.until(t(13, 15), every5, t(13, 20)) // half of 5 min -> 2 min
        assertEquals(t(13, 17), u)
        assertTrue(PopupRetry.worthIt(t(13, 15), u))
    }

    @Test fun stopsBeforeQuietHours() {
        // 22:50, quiet from 23:00: last check 22:59, not 23:10.
        val u = PopupRetry.until(t(22, 50), hourly, t(7, 0).plusDays(1))
        assertEquals(t(22, 59), u)
        // 22:58: no room for a retry, fall back right away.
        assertFalse(PopupRetry.worthIt(t(22, 58), PopupRetry.until(t(22, 58), hourly, t(7, 0).plusDays(1))))
    }

    @Test fun quietHoursIgnoredOutsideIntervalMode() {
        val fixed = ScheduleSettings(mode = "fixed", fixedTimes = listOf("22:50", "23:30"))
        assertEquals(t(23, 10), PopupRetry.until(t(22, 50), fixed, t(23, 30)))
    }

    @Test fun checksEveryTwoMinutesThenAtTheEnd() {
        val until = t(13, 35)
        assertEquals(t(13, 17), PopupRetry.nextCheck(t(13, 15), until))
        assertEquals(t(13, 35), PopupRetry.nextCheck(t(13, 34), until))
        assertEquals(t(13, 40, 5), PopupRetry.nextCheck(t(13, 40), until)) // past the end: settle it now
        assertTrue(PopupRetry.open(t(13, 34), until))
        assertFalse(PopupRetry.open(t(13, 34, 58), until))
    }

    @Test fun regularSlotIsDue() {
        assertFalse(Schedule.isDue(t(13, 21), hourly, t(13, 15, 2)))
        assertTrue(Schedule.isDue(t(14, 15), hourly, t(13, 15, 2)))
        val fixed = ScheduleSettings(mode = "fixed", fixedTimes = listOf("13:15", "13:30"))
        assertFalse(Schedule.isDue(t(13, 29), fixed, t(13, 15, 2)))
        assertTrue(Schedule.isDue(t(13, 30), fixed, t(13, 15, 2)))
        assertFalse(Schedule.isDue(t(13, 30), fixed, null))
    }
}
