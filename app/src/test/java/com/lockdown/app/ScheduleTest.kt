package com.lockdown.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class ScheduleTest {
    companion object {
        @BeforeClass @JvmStatic fun tz() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
    }

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val weekdays4to7 = Schedule(1, 0b0011111, 16 * 60, 19 * 60)
    private val overnightFri = Schedule(2, 0b0010000, 23 * 60, 7 * 60) // Fri 11pm -> Sat 7am

    // 2026-12-04 is a Friday.
    @Test fun insideWindow() = assertEquals(at(2026, 12, 4, 16) to at(2026, 12, 4, 19), LockStore.activeWindow(weekdays4to7, at(2026, 12, 4, 17)))
    @Test fun endIsExclusive() = assertNull(LockStore.activeWindow(weekdays4to7, at(2026, 12, 4, 19)))
    @Test fun wrongDay() = assertNull(LockStore.activeWindow(weekdays4to7, at(2026, 12, 5, 17))) // Saturday
    @Test fun overnightCarriesIntoNextDay() =
        assertEquals(at(2026, 12, 4, 23) to at(2026, 12, 5, 7), LockStore.activeWindow(overnightFri, at(2026, 12, 5, 3)))
    @Test fun overnightNotOnPrevDay() = assertNull(LockStore.activeWindow(overnightFri, at(2026, 12, 4, 3)))
    @Test fun sameStartEndIs24h() {
        val s = Schedule(3, 0b1111111, 9 * 60, 9 * 60)
        assertEquals(at(2026, 12, 4, 9) to at(2026, 12, 5, 9), LockStore.activeWindow(s, at(2026, 12, 4, 20)))
    }
    @Test fun nextStartSkipsWeekend() =
        assertEquals(at(2026, 12, 7, 16), LockStore.nextStart(listOf(weekdays4to7), at(2026, 12, 4, 20)))
    @Test fun nextStartEmpty() = assertNull(LockStore.nextStart(emptyList(), at(2026, 12, 4, 20)))
    @Test fun dstSpringForward() {
        // 2027-03-14 02:00 doesn't exist in New York; a 1:00-4:00 Sunday lock is 2 real hours.
        val s = Schedule(4, 0b1000000, 60, 4 * 60)
        val (st, en) = LockStore.activeWindow(s, at(2027, 3, 14, 3, 30))!!
        assertEquals(2 * 3600_000L, en - st)
    }
}
