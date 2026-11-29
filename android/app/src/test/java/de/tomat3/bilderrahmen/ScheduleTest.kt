package de.tomat3.bilderrahmen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ScheduleTest {
    private val berlin = TimeZone.getTimeZone("Europe/Berlin")
    private fun t(h: Int, m: Int = 0) = ClockTime(h, m)

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long = Calendar.getInstance(berlin).apply {
        clear()
        set(y, mo - 1, d, h, mi, 0)
    }.timeInMillis

    @Test fun parsesClockTimes() {
        assertEquals(t(7, 30), ClockTime.parse("07:30"))
        assertEquals(t(6, 5), ClockTime.parse("6:05"))
        assertEquals("06:05", t(6, 5).toString())
        for (bad in listOf(null, "", "24:00", "7", "07:60", "abends", "07:30:00")) {
            assertNull(bad, ClockTime.parse(bad))
        }
    }

    @Test fun displayOnDuringDay() {
        assertFalse(Schedule.isDisplayOn(t(6, 59), t(7), t(22)))
        assertTrue(Schedule.isDisplayOn(t(7), t(7), t(22)))
        assertTrue(Schedule.isDisplayOn(t(21, 59), t(7), t(22)))
        assertFalse(Schedule.isDisplayOn(t(22), t(7), t(22)))
    }

    @Test fun displayOnOverMidnight() {
        assertTrue(Schedule.isDisplayOn(t(23), t(18), t(1)))
        assertTrue(Schedule.isDisplayOn(t(0, 30), t(18), t(1)))
        assertFalse(Schedule.isDisplayOn(t(12), t(18), t(1)))
    }

    @Test fun sameTimesMeanAlwaysOn() {
        assertTrue(Schedule.isDisplayOn(t(3), t(7), t(7)))
        assertNull(Schedule.nextDisplayChange(millis(2026, 11, 29, 12, 0), t(7), t(7), berlin))
    }

    @Test fun nextChangeIsTheEarlierOfOnAndOff() {
        val now = millis(2026, 11, 29, 12, 0)
        assertEquals(millis(2026, 11, 29, 22, 0), Schedule.nextDisplayChange(now, t(7), t(22), berlin))
        val night = millis(2026, 11, 29, 23, 0)
        assertEquals(millis(2026, 11, 30, 7, 0), Schedule.nextDisplayChange(night, t(7), t(22), berlin))
    }

    @Test fun nextOccurrenceAtExactTimeIsTomorrow() {
        val now = millis(2026, 11, 29, 7, 0)
        assertEquals(millis(2026, 11, 30, 7, 0), Schedule.nextOccurrence(now, t(7), berlin))
    }

    @Test fun nextOccurrenceRespectsDaylightSavingSwitch() {
        // 29.03.2026: Uhr springt um 02:00 auf 03:00 -> 07:00 ist nur 23 Stunden nach 07:00 am Vortag
        val before = millis(2026, 3, 28, 7, 0)
        val next = Schedule.nextOccurrence(before, t(7), berlin)
        assertEquals(23L * 3600 * 1000, next - before)
        assertEquals(t(7), Schedule.clockTimeAt(next, berlin))
    }

    @Test fun fetchAfterSuccessFollowsServerButAtMostHourly() {
        assertEquals(3600L, FetchPolicy.afterSuccess(86400))
        assertEquals(600L, FetchPolicy.afterSuccess(600))
        assertEquals(60L, FetchPolicy.afterSuccess(5))
        assertEquals(3600L, FetchPolicy.afterSuccess(null))
    }

    @Test fun fetchAfterFailureBacksOffToHourly() {
        assertEquals(listOf(60L, 300L, 900L, 1800L, 3600L, 3600L), (1..6).map { FetchPolicy.afterFailure(it) })
    }
}
