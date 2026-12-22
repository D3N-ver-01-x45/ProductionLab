package com.kyledenver.productionlab.data.db

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.Station
import kotlinx.serialization.Serializable

// Every table is also serializable, because the backup file is these rows written as JSON.

@Serializable
@Entity(tableName = "area")
data class AreaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Serializable
@Entity(tableName = "store")
data class StoreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val areaId: Long? = null,
    /** Stores are hidden, never deleted, so past forecasts stay complete. */
    val hidden: Boolean = false,
)

@Serializable
@Entity(tableName = "product", indices = [Index("station")])
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val station: Station,
    val name: String,
    val photo: String? = null,
    val seasonal: Boolean = false,
    val hidden: Boolean = false,
    val areaId: Long? = null,
    val crateSize: Int? = null,
    val piecesPerScreen: Int? = null,
    /** Null until chosen in the app, then the starter list decides. */
    val cake: Cake? = null,
)

@Serializable
@Entity(
    tableName = "crate_size",
    primaryKeys = ["productId", "pieces"],
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)],
)
data class CrateSizeEntity(val productId: Long, val pieces: Int)

/** The forecast: one total per flavor per day. Every percent and crate number starts from this. */
@Serializable
@Entity(
    tableName = "forecast",
    primaryKeys = ["day", "productId"],
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId")],
)
data class ForecastEntity(val day: Long, val productId: Long, val pieces: Int)

/** What each store ordered, kept for documentation only. Nothing is calculated from it. */
@Serializable
@Entity(
    tableName = "store_note",
    primaryKeys = ["day", "productId", "storeId"],
    foreignKeys = [
        ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(StoreEntity::class, ["id"], ["storeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("productId"), Index("storeId")],
)
data class StoreNoteEntity(val day: Long, val productId: Long, val storeId: Long, val pieces: Int)

@Serializable
@Entity(
    tableName = "count_entry",
    foreignKeys = [ForeignKey(ProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE)],
    // An entry can be reversed once only, even if Undo is tapped twice at the same moment.
    indices = [Index("day"), Index("productId"), Index("reversesId", unique = true)],
)
data class CountEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val productId: Long,
    val pieces: Int,
    val isCrate: Boolean,
    val reversesId: Long? = null,
    val createdAt: Long,
)

@Serializable
@Entity(tableName = "partial", indices = [Index("day")])
data class PartialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val station: Station,
    val savedAt: Long,
    val done: Int,
    val total: Int,
    /** The full summary as it was at that minute. */
    val summary: String,
)

/** What "Clear this day" removed, kept so that it can be undone. */
@Serializable
data class ClearedDay(
    val day: Long,
    val clearedAt: Long,
    val forecast: List<ForecastEntity>,
    val entries: List<CountEntryEntity>,
    val partials: List<PartialEntity>,
    val racks: Map<Cake, RackCheck> = emptyMap(),
)

/** The good pieces on each frying screen, tapped one by one. Kept with the settings, because it only matters today. */
@Serializable
data class RackCheck(val day: Long, val startedAt: Long, val updatedAt: Long, val screens: List<Int>)

@Serializable
@Entity(tableName = "shift", indices = [Index("timeIn")])
data class ShiftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeIn: Long,
    val timeOut: Long? = null,
    val breakMinutes: Int,
    val normalMinutes: Int,
    val overtime: Boolean? = null,
)

@Serializable
@Entity(tableName = "preset", indices = [Index("station")])
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val station: Station,
    val name: String,
    /** JSON of [com.kyledenver.productionlab.data.PresetContent]. */
    val content: String,
)
