package com.kyledenver.productionlab.data.db

import androidx.room3.Database
import androidx.room3.RoomDatabase
import kotlinx.serialization.Serializable

@Database(
    entities = [
        AreaEntity::class, StoreEntity::class, ProductEntity::class, CrateSizeEntity::class,
        ForecastEntity::class, CountEntryEntity::class, PartialEntity::class, ShiftEntity::class, PresetEntity::class,
    ],
    version = 1,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao
    abstract fun production(): ProductionDao
    abstract fun shifts(): ShiftDao
    abstract fun backup(): BackupDao
}

@Serializable
data class BackupTables(
    val areas: List<AreaEntity>,
    val stores: List<StoreEntity>,
    val products: List<ProductEntity>,
    val crateSizes: List<CrateSizeEntity>,
    val forecast: List<ForecastEntity>,
    val entries: List<CountEntryEntity>,
    val partials: List<PartialEntity>,
    val shifts: List<ShiftEntity>,
    val presets: List<PresetEntity>,
)
