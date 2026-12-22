package com.kyledenver.productionlab.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import com.kyledenver.productionlab.domain.Station
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    @Query("SELECT * FROM product ORDER BY id") fun products(): Flow<List<ProductEntity>>
    @Query("SELECT * FROM crate_size ORDER BY pieces") fun crateSizes(): Flow<List<CrateSizeEntity>>
    @Query("SELECT * FROM store WHERE hidden = 0 ORDER BY id") fun stores(): Flow<List<StoreEntity>>
    @Query("SELECT * FROM area ORDER BY name") fun areas(): Flow<List<AreaEntity>>
    @Query("SELECT * FROM preset WHERE station = :station ORDER BY id") fun presets(station: Station): Flow<List<PresetEntity>>

    @Query("SELECT * FROM product WHERE id = :id") suspend fun product(id: Long): ProductEntity?
    @Query("SELECT * FROM area WHERE name = :name COLLATE NOCASE LIMIT 1") suspend fun areaNamed(name: String): AreaEntity?

    @Insert suspend fun insertProduct(product: ProductEntity): Long
    @Insert suspend fun insertProducts(products: List<ProductEntity>): List<Long>
    @Update suspend fun updateProduct(product: ProductEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSizes(sizes: List<CrateSizeEntity>)
    @Query("DELETE FROM crate_size WHERE productId = :productId AND pieces = :pieces")
    suspend fun deleteSize(productId: Long, pieces: Int)
    @Insert suspend fun insertStore(store: StoreEntity): Long
    @Update suspend fun updateStore(store: StoreEntity)
    @Insert suspend fun insertArea(area: AreaEntity): Long
    @Insert suspend fun insertPreset(preset: PresetEntity)
    @Query("DELETE FROM preset WHERE id = :id") suspend fun deletePreset(id: Long)
}

@Dao
interface ProductionDao {
    @Query("SELECT * FROM forecast WHERE day = :day") fun forecast(day: Long): Flow<List<ForecastEntity>>
    @Upsert suspend fun putForecast(row: ForecastEntity)
    @Query("DELETE FROM forecast WHERE day = :day AND productId = :productId")
    suspend fun clearForecast(day: Long, productId: Long)

    @Query("SELECT * FROM store_note WHERE day = :day") fun storeNotes(day: Long): Flow<List<StoreNoteEntity>>
    @Upsert suspend fun putStoreNote(row: StoreNoteEntity)
    @Query("DELETE FROM store_note WHERE day = :day AND productId = :productId AND storeId = :storeId")
    suspend fun clearStoreNote(day: Long, productId: Long, storeId: Long)

    @Query("SELECT * FROM count_entry WHERE day = :day ORDER BY id") fun entries(day: Long): Flow<List<CountEntryEntity>>
    @Query("SELECT * FROM count_entry WHERE day = :day AND productId IN (:products) ORDER BY id")
    suspend fun entriesOf(day: Long, products: Set<Long>): List<CountEntryEntity>
    @Insert suspend fun insertEntry(entry: CountEntryEntity)

    @Query("SELECT * FROM partial WHERE day = :day AND station = :station ORDER BY savedAt DESC")
    fun partials(day: Long, station: Station): Flow<List<PartialEntity>>
    @Insert suspend fun insertPartial(partial: PartialEntity)

    @Query("DELETE FROM forecast WHERE day = :day AND productId IN (:products)")
    suspend fun deleteForecast(day: Long, products: Set<Long>)
    @Query("DELETE FROM count_entry WHERE day = :day AND productId IN (:products)")
    suspend fun deleteEntries(day: Long, products: Set<Long>)
    @Query("DELETE FROM partial WHERE day = :day AND station = :station")
    suspend fun deletePartials(day: Long, station: Station)

    @Query("SELECT * FROM forecast WHERE day = :day AND productId IN (:products)")
    suspend fun forecastOf(day: Long, products: Set<Long>): List<ForecastEntity>
    @Query("SELECT * FROM partial WHERE day = :day AND station = :station")
    suspend fun partialsOf(day: Long, station: Station): List<PartialEntity>
    @Insert suspend fun insertForecast(rows: List<ForecastEntity>)
    @Insert suspend fun insertEntries(rows: List<CountEntryEntity>)
    @Insert suspend fun insertPartials(rows: List<PartialEntity>)

    @Transaction
    suspend fun copyOf(day: Long, station: Station, products: Set<Long>, now: Long) =
        ClearedDay(day, now, forecastOf(day, products), entriesOf(day, products), partialsOf(day, station))

    /** Puts a cleared day back in place of whatever was entered since. */
    @Transaction
    suspend fun bringBack(cleared: ClearedDay, station: Station, products: Set<Long>) {
        clearDay(cleared.day, station, products)
        insertForecast(cleared.forecast); insertEntries(cleared.entries); insertPartials(cleared.partials)
    }

    /** All or nothing, so a day is never left half cleared. */
    @Transaction
    suspend fun clearDay(day: Long, station: Station, products: Set<Long>) {
        deleteEntries(day, products); deleteForecast(day, products); deletePartials(day, station)
    }
}

@Dao
interface ShiftDao {
    @Query("SELECT * FROM shift ORDER BY timeIn DESC") fun shifts(): Flow<List<ShiftEntity>>
    @Query("SELECT * FROM shift WHERE id = :id") fun shift(id: Long): Flow<ShiftEntity?>
    @Query("SELECT * FROM shift WHERE timeOut IS NULL ORDER BY timeIn DESC LIMIT 1") suspend fun open(): ShiftEntity?
    @Insert suspend fun insert(shift: ShiftEntity): Long
    @Update suspend fun update(shift: ShiftEntity)
    @Query("DELETE FROM shift WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM area") suspend fun areas(): List<AreaEntity>
    @Query("SELECT * FROM store") suspend fun stores(): List<StoreEntity>
    @Query("SELECT * FROM product") suspend fun products(): List<ProductEntity>
    @Query("SELECT * FROM crate_size") suspend fun crateSizes(): List<CrateSizeEntity>
    @Query("SELECT * FROM forecast") suspend fun forecast(): List<ForecastEntity>
    @Query("SELECT * FROM store_note") suspend fun storeNotes(): List<StoreNoteEntity>
    @Query("SELECT * FROM count_entry") suspend fun entries(): List<CountEntryEntity>
    @Query("SELECT * FROM partial") suspend fun partials(): List<PartialEntity>
    @Query("SELECT * FROM shift") suspend fun shifts(): List<ShiftEntity>
    @Query("SELECT * FROM preset") suspend fun presets(): List<PresetEntity>

    @Insert suspend fun putAreas(rows: List<AreaEntity>)
    @Insert suspend fun putStores(rows: List<StoreEntity>)
    @Insert suspend fun putProducts(rows: List<ProductEntity>)
    @Insert suspend fun putCrateSizes(rows: List<CrateSizeEntity>)
    @Insert suspend fun putForecast(rows: List<ForecastEntity>)
    @Insert suspend fun putStoreNotes(rows: List<StoreNoteEntity>)
    @Insert suspend fun putEntries(rows: List<CountEntryEntity>)
    @Insert suspend fun putPartials(rows: List<PartialEntity>)
    @Insert suspend fun putShifts(rows: List<ShiftEntity>)
    @Insert suspend fun putPresets(rows: List<PresetEntity>)

    @Query("DELETE FROM count_entry") suspend fun clearEntries()
    @Query("DELETE FROM forecast") suspend fun clearForecast()
    @Query("DELETE FROM store_note") suspend fun clearStoreNotes()
    @Query("DELETE FROM crate_size") suspend fun clearCrateSizes()
    @Query("DELETE FROM product") suspend fun clearProducts()
    @Query("DELETE FROM store") suspend fun clearStores()
    @Query("DELETE FROM area") suspend fun clearAreas()
    @Query("DELETE FROM partial") suspend fun clearPartials()
    @Query("DELETE FROM shift") suspend fun clearShifts()
    @Query("DELETE FROM preset") suspend fun clearPresets()

    /** One consistent snapshot, even if a tap lands while it is read. */
    @Transaction
    suspend fun export() = BackupTables(
        areas(), stores(), products(), crateSizes(), forecast(), storeNotes(), entries(), partials(), shifts(), presets(),
    )

    /** All or nothing: if any row is refused, the old data stays. */
    @Transaction
    suspend fun replaceAll(tables: BackupTables) {
        clearEntries(); clearForecast(); clearStoreNotes(); clearCrateSizes(); clearProducts(); clearStores(); clearAreas()
        clearPartials(); clearShifts(); clearPresets()
        putAreas(tables.areas); putStores(tables.stores); putProducts(tables.products)
        putCrateSizes(tables.crateSizes); putForecast(tables.forecast); putStoreNotes(tables.storeNotes)
        putEntries(tables.entries)
        putPartials(tables.partials); putShifts(tables.shifts); putPresets(tables.presets)
    }
}
