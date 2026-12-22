package com.kyledenver.productionlab.data

import com.kyledenver.productionlab.data.db.CountEntryEntity
import com.kyledenver.productionlab.data.db.ForecastEntity
import com.kyledenver.productionlab.data.db.PartialEntity
import com.kyledenver.productionlab.data.db.ProductionDao
import com.kyledenver.productionlab.domain.CountEntry
import com.kyledenver.productionlab.domain.CountMoment
import com.kyledenver.productionlab.domain.CountingRules
import com.kyledenver.productionlab.domain.Partial
import com.kyledenver.productionlab.domain.ProductDay
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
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
        combine(catalog.products, catalog.stores, dao.forecast(day), dao.entries(day)) { products, stores, forecast, entries ->
            val storeIds = stores.mapTo(HashSet()) { it.id }
            val forecastBy = forecast.filter { it.storeId in storeIds }.groupBy { it.productId }
            val entriesBy = entries.groupBy { it.productId }
            Station.entries.map { station ->
                val rows = products.filter { it.station == station }.mapNotNull { product ->
                    val byStore = forecastBy[product.id].orEmpty().associate { it.storeId to it.pieces }
                    val counted = entriesBy[product.id].orEmpty().map { it.toDomain() }
                    // A hidden product still shows on a day it was already used.
                    if (product.hidden && byStore.isEmpty() && counted.isEmpty()) return@mapNotNull null
                    ProductDay(
                        product = product,
                        progress = CountingRules.progress(byStore.values.sum(), counted, product.crateSize),
                        byStore = byStore,
                        lastEntry = CountingRules.lastUndoable(counted),
                    )
                }
                val ids = rows.mapTo(HashSet()) { it.product.id }
                StationDay(
                    station, day, stores, rows,
                    moments = entries.filter { it.productId in ids }.map { CountMoment(it.createdAt, it.pieces) },
                )
            }
        }
    }

    /** The chosen station today. Emits nothing until a station has been chosen. */
    val stationDay: Flow<StationDay> = combine(allStations, settings.settings) { all, settings ->
        all.firstOrNull { it.station == settings.station }
    }.filterNotNull()

    val partials: Flow<List<Partial>> = stationDay
        .map { it.day to it.station }.distinctUntilChanged()
        .flatMapLatest { (day, station) -> dao.partials(day, station) }
        .map { rows -> rows.map { Partial(it.id, it.savedAt, it.done, it.total) } }

    suspend fun setForecast(day: Long, productId: Long, storeId: Long, pieces: Int?) {
        if (pieces == null || pieces == 0) dao.clearForecast(day, productId, storeId)
        else dao.putForecast(ForecastEntity(day, productId, storeId, pieces))
    }

    suspend fun addCrate(day: Long, productId: Long, crateSize: Int) = add(day, productId, crateSize, isCrate = true)

    suspend fun addLoose(day: Long, productId: Long, pieces: Int) = add(day, productId, pieces, isCrate = false)

    private suspend fun add(day: Long, productId: Long, pieces: Int, isCrate: Boolean) {
        require(pieces > 0)
        counting.withLock {
            dao.insertEntry(CountEntryEntity(day = day, productId = productId, pieces = pieces, isCrate = isCrate, createdAt = clock.millis()))
        }
    }

    suspend fun undo(day: Long, productId: Long) = counting.withLock {
        val last = CountingRules.lastUndoable(dao.entriesOf(day, productId).map { it.toDomain() }) ?: return@withLock
        dao.insertEntry(
            CountEntryEntity(
                day = day, productId = productId, pieces = -last.pieces, isCrate = last.isCrate,
                reversesId = last.id, createdAt = clock.millis(),
            ),
        )
    }

    suspend fun savePartial(day: StationDay, summary: String) = dao.insertPartial(
        PartialEntity(
            day = day.day, station = day.station, savedAt = clock.millis(),
            done = day.done, total = day.total, summary = summary,
        ),
    )

    private fun CountEntryEntity.toDomain() = CountEntry(id, pieces, isCrate, reversesId)
}
