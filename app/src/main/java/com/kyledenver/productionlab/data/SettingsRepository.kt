package com.kyledenver.productionlab.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kyledenver.productionlab.data.db.ClearedDay
import com.kyledenver.productionlab.data.db.RackCheck
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.Station
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class AppSettings(
    val station: Station = Station.COATING,
    val lockEnabled: Boolean = true,
    val relockMinutes: Int = 15,
    val normalMinutes: Int = 8 * 60,
    val breakMinutes: Int = 60,
    /** Off for production. The dispatcher works by store, so this is only for Kyle's own records. */
    val storeNotes: Boolean = false,
    val lastBackupAt: Long? = null,
)

@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = store.data.map { p ->
        val defaults = AppSettings()
        AppSettings(
            station = Station.entries.firstOrNull { it.name == p[STATION] } ?: defaults.station,
            lockEnabled = p[LOCK] ?: defaults.lockEnabled,
            relockMinutes = p[RELOCK] ?: defaults.relockMinutes,
            normalMinutes = p[NORMAL] ?: defaults.normalMinutes,
            breakMinutes = p[BREAK] ?: defaults.breakMinutes,
            storeNotes = p[STORE_NOTES] ?: defaults.storeNotes,
            lastBackupAt = p[BACKUP],
        )
    }.distinctUntilChanged()

    suspend fun setStation(value: Station) { store.edit { it[STATION] = value.name } }
    suspend fun setLockEnabled(value: Boolean) { store.edit { it[LOCK] = value } }
    suspend fun setRelockMinutes(value: Int) { store.edit { it[RELOCK] = value } }
    suspend fun setNormalMinutes(value: Int) { store.edit { it[NORMAL] = value } }
    suspend fun setBreakMinutes(value: Int) { store.edit { it[BREAK] = value } }
    suspend fun setStoreNotes(value: Boolean) { store.edit { it[STORE_NOTES] = value } }
    suspend fun setLastBackup(value: Long) { store.edit { it[BACKUP] = value } }

    /** The last cleared day of [station], or null when there is nothing to undo. */
    fun clearedDay(station: Station): Flow<ClearedDay?> = store.data.map { p ->
        p[cleared(station)]?.let { runCatching { json.decodeFromString<ClearedDay>(it) }.getOrNull() }
    }.distinctUntilChanged()

    suspend fun setClearedDay(station: Station, value: ClearedDay?) {
        store.edit { if (value == null) it.remove(cleared(station)) else it[cleared(station)] = json.encodeToString(value) }
    }

    val racks: Flow<Map<Cake, RackCheck>> = store.data.map { it.racks() }.distinctUntilChanged()

    /** One step, so two quick taps are both kept. */
    suspend fun updateRacks(change: (Map<Cake, RackCheck>) -> Map<Cake, RackCheck>) {
        store.edit { it[RACKS] = json.encodeToString(change(it.racks())) }
    }

    private fun Preferences.racks(): Map<Cake, RackCheck> =
        this[RACKS]?.let { runCatching { json.decodeFromString<Map<Cake, RackCheck>>(it) }.getOrNull() }.orEmpty()

    /** After a restore the product ids can be different, so an older cleared day no longer fits. */
    suspend fun forgetClearedDays() { store.edit { p -> Station.entries.forEach { p.remove(cleared(it)) } } }

    private fun cleared(station: Station) = stringPreferencesKey("cleared_${station.name}")

    private companion object {
        val RACKS = stringPreferencesKey("rack_checks")
        val json = Json { ignoreUnknownKeys = true }
        val STATION = stringPreferencesKey("station")
        val LOCK = booleanPreferencesKey("lock_enabled")
        val RELOCK = intPreferencesKey("relock_minutes")
        val NORMAL = intPreferencesKey("normal_minutes")
        val BREAK = intPreferencesKey("break_minutes")
        val STORE_NOTES = booleanPreferencesKey("store_notes")
        val BACKUP = longPreferencesKey("last_backup_at")
    }
}
