package io.github.ito2takumi.lexiconquest.pronunciation

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class UsageTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun resetDayOneIsTheCalendarMonth() {
        assertEquals(d("2026-12-01"), Usage.periodStart(d("2026-12-01"), 1))
        assertEquals(d("2026-12-01"), Usage.periodStart(d("2026-12-31"), 1))
        assertEquals(d("2027-01-01"), Usage.nextPeriodStart(d("2026-12-31"), 1))
    }

    @Test
    fun resetDayIncludesThatDay() {
        assertEquals(d("2026-12-15"), Usage.periodStart(d("2026-12-15"), 15))
        assertEquals(d("2026-11-15"), Usage.periodStart(d("2026-12-14"), 15))
        assertEquals(d("2027-01-15"), Usage.nextPeriodStart(d("2026-12-15"), 15))
    }

    @Test
    fun crossesTheYear() {
        assertEquals(d("2025-12-20"), Usage.periodStart(d("2026-01-05"), 20))
    }

    @Test
    fun resetDayIsClampedTo1Through28() {
        assertEquals(d("2027-02-28"), Usage.periodStart(d("2027-02-28"), 31))
        assertEquals(d("2027-01-28"), Usage.periodStart(d("2027-02-27"), 31))
        assertEquals(d("2027-02-01"), Usage.periodStart(d("2027-02-10"), 0))
    }

    @Test
    fun levels() {
        assertEquals(Usage.Level.OK, Usage.level(14_399.0))
        assertEquals(Usage.Level.WARN, Usage.level(14_400.0))
        assertEquals(Usage.Level.WARN, Usage.level(17_999.0))
        assertEquals(Usage.Level.STOP, Usage.level(18_000.0))
    }
}
