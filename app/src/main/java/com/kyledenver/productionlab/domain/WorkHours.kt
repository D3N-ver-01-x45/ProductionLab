package com.kyledenver.productionlab.domain

import java.time.Duration
import java.time.Instant

data class WorkedTime(val workedMinutes: Int, val extraMinutes: Int)

object WorkHours {

    /** Times are real moments, so a shift that passes midnight needs no special case. */
    fun calculate(timeIn: Instant, timeOut: Instant, breakMinutes: Int, normalMinutes: Int): WorkedTime {
        val onSite = Duration.between(timeIn, timeOut).toMinutes().toInt().coerceAtLeast(0)
        val worked = (onSite - breakMinutes).coerceAtLeast(0)
        return WorkedTime(worked, (worked - normalMinutes).coerceAtLeast(0))
    }

    fun format(minutes: Int): String = "${minutes / 60}h ${(minutes % 60).toString().padStart(2, '0')}m"
}
