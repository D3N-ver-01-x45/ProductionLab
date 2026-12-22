package com.kyledenver.productionlab.data

import com.kyledenver.productionlab.data.db.ShiftDao
import com.kyledenver.productionlab.data.db.ShiftEntity
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/**
 * Decides which day the counts belong to. While Kyle is timed in, it stays the day the shift started,
 * so a night shift does not start again from zero at midnight.
 */
@Singleton
class Workday @Inject constructor(shifts: ShiftDao, private val clock: Clock) {

    /** The current time, refreshed at the start of every minute. */
    val now: Flow<Long> = flow {
        while (true) {
            val time = clock.millis()
            emit(time)
            delay(MINUTE - time % MINUTE)
        }
    }

    val day: Flow<Long> = combine(shifts.shifts(), now) { all, _ ->
        dayFor(clock.instant(), all.firstOrNull { it.timeOut == null })
    }.distinctUntilChanged()

    private fun dayFor(now: Instant, open: ShiftEntity?): Long {
        val started = open?.let { Instant.ofEpochMilli(it.timeIn) }
        // A shift nobody closed must not hold the app on an old day.
        val stillWorking = started != null && started.plusMillis(LONGEST_SHIFT) > now
        return (if (stillWorking) started else now).atZone(clock.zone).toLocalDate().toEpochDay()
    }

    private companion object {
        const val MINUTE = 60_000L
        const val LONGEST_SHIFT = 18 * 60 * MINUTE
    }
}
