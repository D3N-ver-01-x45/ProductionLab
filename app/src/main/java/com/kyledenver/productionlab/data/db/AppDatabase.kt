package com.kyledenver.productionlab.data.db

import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Database(
    entities = [
        AreaEntity::class, StoreEntity::class, ProductEntity::class, CrateSizeEntity::class,
        ForecastEntity::class, StoreNoteEntity::class, CountEntryEntity::class, PartialEntity::class,
        ShiftEntity::class, PresetEntity::class,
    ],
    version = 2,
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
    // Version 0.1.0 wrote its rows per store under "forecast", so that name stays with the store notes.
    @SerialName("totals") val forecast: List<ForecastEntity> = emptyList(),
    @SerialName("forecast") val storeNotes: List<StoreNoteEntity>,
    val entries: List<CountEntryEntity>,
    val partials: List<PartialEntity>,
    val shifts: List<ShiftEntity>,
    val presets: List<PresetEntity>,
)

/** 0.1.0 kept the forecast per store. The rows become store notes, and their sums become the totals. */
val PER_STORE_TO_TOTALS = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE forecast RENAME TO store_note")
        connection.execSQL("DROP INDEX index_forecast_productId")
        connection.execSQL("DROP INDEX index_forecast_storeId")
        connection.execSQL("CREATE INDEX index_store_note_productId ON store_note (productId)")
        connection.execSQL("CREATE INDEX index_store_note_storeId ON store_note (storeId)")
        connection.execSQL(
            "CREATE TABLE forecast (day INTEGER NOT NULL, productId INTEGER NOT NULL, pieces INTEGER NOT NULL, " +
                "PRIMARY KEY(day, productId), " +
                "FOREIGN KEY(productId) REFERENCES product(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        connection.execSQL("CREATE INDEX index_forecast_productId ON forecast (productId)")
        connection.execSQL(
            "INSERT INTO forecast (day, productId, pieces) SELECT day, productId, SUM(pieces) FROM store_note " +
                "WHERE storeId IN (SELECT id FROM store WHERE hidden = 0) GROUP BY day, productId",
        )
    }
}
