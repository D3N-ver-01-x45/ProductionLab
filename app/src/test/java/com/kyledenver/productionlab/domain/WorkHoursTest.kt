package com.kyledenver.productionlab.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkHoursTest {
    private fun at(text: String): Instant = java.time.OffsetDateTime.parse("$text:00+08:00").toInstant()
    private fun hours(from: String, to: String, rest: Int = 60) = WorkHours.calculate(at(from), at(to), rest, 480)

    @Test fun `normal day has no extra time`() =
        assertEquals(WorkedTime(480, 0), hours("2027-01-04T06:00", "2027-01-04T15:00"))

    @Test fun `long day has extra time`() {
        assertEquals(WorkedTime(630, 150), hours("2027-01-05T06:00", "2027-01-05T17:30"))
        assertEquals("10h 30m", WorkHours.format(630))
    }

    @Test fun `shift past midnight`() =
        assertEquals(WorkedTime(540, 60), hours("2027-01-04T22:00", "2027-01-05T08:00"))

    @Test fun `break longer than the shift never goes negative`() =
        assertEquals(WorkedTime(0, 0), hours("2027-01-04T06:00", "2027-01-04T06:20"))

    @Test fun `pace looks ahead to the truck`() {
        assertEquals(57, Forecasting.percentAt(14 * 60, 6 * 60, 10 * 60 + 45, 8_160, 24_000))
        assertNull(Forecasting.percentAt(14 * 60, 6 * 60, 15 * 60, 8_160, 24_000))
        assertNull(Forecasting.percentAt(14 * 60, 6 * 60, 6 * 60 + 5, 100, 24_000))
        assertEquals(100, Forecasting.percentAt(14 * 60, 6 * 60, 7 * 60, 20_000, 24_000))
    }
}
