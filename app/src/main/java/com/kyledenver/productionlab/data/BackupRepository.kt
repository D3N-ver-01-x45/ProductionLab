package com.kyledenver.productionlab.data

import android.util.Base64
import com.kyledenver.productionlab.data.db.BackupDao
import com.kyledenver.productionlab.data.db.BackupTables
import com.kyledenver.productionlab.data.db.ForecastEntity
import com.kyledenver.productionlab.data.db.ProductEntity
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

@Serializable
data class BackupFile(
    val app: String = APP,
    val format: Int = FORMAT,
    val savedAt: Long,
    val tables: BackupTables,
    /** Photos Kyle added, by file name, as base64. */
    val photos: Map<String, String> = emptyMap(),
) {
    companion object {
        const val APP = "ProductionLab"
        const val FORMAT = 3
    }
}

class NotABackupException : Exception()

@OptIn(ExperimentalSerializationApi::class)
@Singleton
class BackupRepository @Inject constructor(
    private val dao: BackupDao,
    private val photos: PhotoStore,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun save(output: OutputStream) = withContext(Dispatchers.IO) {
        val tables = dao.export()
        val pictures = tables.products.mapNotNull { it.photo }.filter { it.startsWith("file:") }.distinct()
            .mapNotNull { photo -> photos.read(photo)?.let { photo.removePrefix("file:") to Base64.encodeToString(it, Base64.NO_WRAP) } }
            .toMap()
        output.use { json.encodeToStream(BackupFile(savedAt = clock.millis(), tables = tables, photos = pictures), it) }
        settings.setLastBackup(clock.millis())
    }

    /** Reads the whole file before touching the saved data. */
    suspend fun restore(input: InputStream) = withContext(Dispatchers.IO) {
        val backup = try {
            input.use { json.decodeFromStream<BackupFile>(it) }
        } catch (_: IllegalArgumentException) {
            throw NotABackupException()
        }
        if (backup.app != BackupFile.APP || backup.format > BackupFile.FORMAT) throw NotABackupException()
        val pictures = backup.photos.mapValues { Base64.decode(it.value, Base64.NO_WRAP) }
        settings.forgetClearedDays()
        var tables = backup.tables
        if (backup.format < 2) tables = tables.withTotals()
        if (backup.format < 3) tables = tables.withFryerSmidgets()
        dao.replaceAll(tables)
        pictures.forEach { (name, bytes) -> photos.write(name, bytes) }
    }

    /** Backups from before 0.4.0 miss the smidgets at both fryers. */
    private fun BackupTables.withFryerSmidgets(): BackupTables {
        val missing = StarterCatalog.fryerSmidgets.filterKeys { station ->
            products.none { it.station == station && it.name.contains("smidget", ignoreCase = true) }
        }
        val lastId = products.maxOfOrNull { it.id } ?: 0
        return copy(
            products = products + missing.entries.mapIndexed { i, (station, name) -> ProductEntity(lastId + 1 + i, station, name) },
        )
    }

    /** A 0.1.0 backup only has numbers per store, so the totals are added up here. */
    private fun BackupTables.withTotals(): BackupTables {
        val shown = stores.filterNot { it.hidden }.mapTo(HashSet()) { it.id }
        return copy(
            forecast = storeNotes.filter { it.storeId in shown }.groupBy { it.day to it.productId }
                .map { (key, rows) -> ForecastEntity(key.first, key.second, rows.sumOf { it.pieces }) },
        )
    }
}
