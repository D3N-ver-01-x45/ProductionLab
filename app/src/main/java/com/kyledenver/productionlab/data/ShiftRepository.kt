package com.kyledenver.productionlab.data

import com.kyledenver.productionlab.data.db.ShiftDao
import com.kyledenver.productionlab.data.db.ShiftEntity
import com.kyledenver.productionlab.domain.Shift
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class ShiftRepository @Inject constructor(
    private val dao: ShiftDao,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    private val lock = Mutex()

    val shifts: Flow<List<Shift>> = dao.shifts().map { rows -> rows.map { it.toDomain() } }

    fun shift(id: Long): Flow<Shift?> = dao.shift(id).map { it?.toDomain() }

    /** Does nothing if a shift is already open, so a double tap cannot start two. */
    suspend fun timeIn(at: Long = clock.millis()) = lock.withLock {
        if (dao.open() == null) {
            val now = settings.settings.first()
            dao.insert(ShiftEntity(timeIn = at, breakMinutes = now.breakMinutes, normalMinutes = now.normalMinutes))
        }
    }

    /** Closes the open shift and returns its id, or null if there was none. */
    suspend fun timeOut(): Long? = lock.withLock {
        dao.open()?.also { dao.update(it.copy(timeOut = clock.millis().coerceAtLeast(it.timeIn))) }?.id
    }

    suspend fun save(shift: Shift) = dao.update(
        ShiftEntity(shift.id, shift.timeIn, shift.timeOut, shift.breakMinutes, shift.normalMinutes, shift.overtime),
    )

    suspend fun delete(id: Long) = dao.delete(id)

    private fun ShiftEntity.toDomain() = Shift(id, timeIn, timeOut, breakMinutes, normalMinutes, overtime)
}
