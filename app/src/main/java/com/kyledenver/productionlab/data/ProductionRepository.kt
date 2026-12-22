package com.kyledenver.productionlab.data

import com.kyledenver.productionlab.data.db.CountEntryEntity
import com.kyledenver.productionlab.data.db.ForecastEntity
import com.kyledenver.productionlab.data.db.PartialEntity
import com.kyledenver.productionlab.data.db.ProductionDao
import com.kyledenver.productionlab.data.db.RackCheck
import com.kyledenver.productionlab.data.db.StoreNoteEntity
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.CountEntry
import com.kyledenver.productionlab.domain.CountMoment
import com.kyledenver.productionlab.domain.CountingRules
import com.kyledenver.productionlab.domain.Partial
import com.kyledenver.productionlab.domain.ProductDay
import com.kyledenver.productionlab.domain.RackRules
import com.kyledenver.productionlab.domain.RackStatus
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ProductionRepository @Inject constructor(
    private val dao: ProductionDao,
    private val catalog: CatalogRepository,
    private val settings: SettingsRepository,
    private val workday: Workday,
    private val clock: Clock,
) {
    private val counting = Mutex()

    /** Every station today, for the station list. */
    val allStations: Flow<List<StationDay>> = workday.day.flatMapLatest { day ->
        combine(catalog.products, dao.forecast(day), dao.entries(day)) { products, forecast, entries ->
            val forecastBy = forecast.associate { it.productId to it.pieces }
            val entriesBy = entries.groupBy { it.productId }
            val undone = entries.mapNotNullTo(HashSet()) { it.reversesId }
            Station.entries.map { station ->
                val rows = products.filter { it.station == station }.mapNotNull { product ->
                    val total = forecastBy[product.id] ?: 0
                    val counted = entriesBy[product.id].orEmpty().map { it.toDomain() }
                    // A hidden product still shows on a day it was already used.
                    if (product.hidden && total == 0 && counted.isEmpty()) return@mapNotNull null
                    ProductDay(
                        product = product,
                        progress = CountingRules.progress(total, counted, product.crateSize),
                        lastEntry = CountingRules.lastUndoable(counted),
                    )
                }
                val ids = rows.mapTo(HashSet()) { it.product.id }
                StationDay(
                    station, day, rows,
                    moments = entries
                        .filter { it.productId in ids && it.reversesId == null && it.id !in undone }
                        .map { CountMoment(it.createdAt, it.pieces, it.productId) },
                )
            }
        }
    }

    /** The chosen station today. */
    val stationDay: Flow<StationDay> = combine(allStations, settings.settings) { all, settings ->
        all.first { it.station == settings.station }
    }

    val partials: Flow<List<Partial>> = stationDay
        .map { it.day to it.station }.distinctUntilChanged()
        .flatMapLatest { (day, station) -> dao.partials(day, station) }
        .map { rows -> rows.map { Partial(it.id, it.savedAt, it.done, it.total) } }

    suspend fun setForecast(day: Long, productId: Long, pieces: Int?) {
        if (pieces == null || pieces == 0) dao.clearForecast(day, productId)
        else dao.putForecast(ForecastEntity(day, productId, pieces))
    }

    fun storeNotes(day: Long): Flow<List<StoreNoteEntity>> = dao.storeNotes(day)

    /** Documentation only: this never touches the totals. */
    suspend fun setStoreNote(day: Long, productId: Long, storeId: Long, pieces: Int?) {
        if (pieces == null || pieces == 0) dao.clearStoreNote(day, productId, storeId)
        else dao.putStoreNote(StoreNoteEntity(day, productId, storeId, pieces))
    }

    suspend fun addCrate(day: Long, productId: Long, crateSize: Int) = add(day, productId, crateSize, isCrate = true)

    suspend fun addLoose(day: Long, productId: Long, pieces: Int) = add(day, productId, pieces, isCrate = false)

    private suspend fun add(day: Long, productId: Long, pieces: Int, isCrate: Boolean) {
        require(pieces > 0)
        counting.withLock {
            dao.insertEntry(CountEntryEntity(day = day, productId = productId, pieces = pieces, isCrate = isCrate, createdAt = clock.millis()))
        }
    }

    /** Takes back the newest tap among [products], whichever flavor it was. */
    suspend fun undo(day: Long, products: Set<Long>) = counting.withLock {
        val rows = dao.entriesOf(day, products)
        val last = CountingRules.lastUndoable(rows.map { it.toDomain() }) ?: return@withLock
        dao.insertEntry(
            CountEntryEntity(
                day = day, productId = rows.first { it.id == last.id }.productId, pieces = -last.pieces, isCrate = last.isCrate,
                reversesId = last.id, createdAt = clock.millis(),
            ),
        )
    }

    /** Starts [day] over for its station only. Store notes, the daily log, other stations and other days stay. */
    suspend fun clearDay(day: StationDay) = counting.withLock {
        val products = day.products.mapTo(HashSet()) { it.product.id }
        val racks = if (day.station == Station.COATING) settings.racks.first() else emptyMap()
        // Kept before anything is removed, so there is never a moment without a copy.
        settings.setClearedDay(day.station, dao.copyOf(day.day, day.station, products, clock.millis()).copy(racks = racks))
        dao.clearDay(day.day, day.station, products)
        if (day.station == Station.COATING) settings.updateRacks { emptyMap() }
    }

    /** When the chosen station was cleared today, or null when there is nothing to undo. */
    val clearedAt: Flow<Long?> = stationDay
        .map { it.day to it.station }.distinctUntilChanged()
        .flatMapLatest { (day, station) -> settings.clearedDay(station).map { it?.takeIf { it.day == day }?.clearedAt } }

    suspend fun undoClear(day: StationDay) = counting.withLock {
        val cleared = settings.clearedDay(day.station).first()?.takeIf { it.day == day.day } ?: return@withLock
        dao.bringBack(cleared, day.station, day.products.mapTo(HashSet()) { it.product.id })
        if (day.station == Station.COATING) settings.updateRacks { cleared.racks }
        settings.setClearedDay(day.station, null)
    }

    /** Coating's choco cake today, per size: what is left to coat against what is on the rack. */
    val racks: Flow<Map<Cake, RackStatus>> = combine(allStations, settings.racks) { all, saved ->
        val coating = all.first { it.station == Station.COATING }
        Cake.counted.associateWith { cake ->
            val flavors = coating.products.filter { it.product.cake == cake }
            val ids = flavors.mapTo(HashSet()) { it.product.id }
            val check = saved[cake]?.takeIf { it.day == coating.day }
            RackRules.status(
                leftToCoat = flavors.sumOf { it.progress.remaining },
                screens = check?.screens.orEmpty(),
                coatedSince = if (check == null) 0 else coating.moments.filter { it.productId in ids && it.at > check.startedAt }.sumOf { it.pieces },
                checkedAt = check?.updatedAt,
            )
        }
    }

    suspend fun addScreen(day: Long, cake: Cake, good: Int) {
        require(good >= 0)
        val now = clock.millis()
        settings.updateRacks { all ->
            val check = all[cake]?.takeIf { it.day == day } ?: RackCheck(day, now, now, emptyList())
            all + (cake to check.copy(updatedAt = now, screens = check.screens + good))
        }
    }

    suspend fun undoScreen(cake: Cake) = settings.updateRacks { all ->
        val check = all[cake]?.let { it.copy(screens = it.screens.dropLast(1)) }
        if (check == null || check.screens.isEmpty()) all - cake else all + (cake to check)
    }

    suspend fun newRackCheck(cake: Cake) = settings.updateRacks { it - cake }

    suspend fun savePartial(day: StationDay, summary: String) = dao.insertPartial(
        PartialEntity(
            day = day.day, station = day.station, savedAt = clock.millis(),
            done = day.done, total = day.total, summary = summary,
        ),
    )

    private fun CountEntryEntity.toDomain() = CountEntry(id, pieces, isCrate, reversesId)
}
