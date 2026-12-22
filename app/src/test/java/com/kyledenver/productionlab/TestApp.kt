package com.kyledenver.productionlab

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.kyledenver.productionlab.data.BackupRepository
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.data.PhotoStore
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.ShiftRepository
import com.kyledenver.productionlab.data.Workday
import com.kyledenver.productionlab.data.db.AppDatabase
import com.kyledenver.productionlab.di.withStarterCatalog
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/** A clock the tests can move. */
class TestClock(start: String) : Clock() {
    private var time: Instant = OffsetDateTime.parse(start).toInstant()
    fun set(text: String) { time = OffsetDateTime.parse(text).toInstant() }
    override fun instant(): Instant = time
    override fun getZone(): ZoneId = ZoneOffset.ofHours(8)
    override fun withZone(zone: ZoneId): Clock = this
}

/** The real repositories on a throwaway database. */
class TestApp(start: String = "2027-01-05T10:45:00+08:00") {
    private val context: Context = ApplicationProvider.getApplicationContext()
    val clock = TestClock(start)
    val db: AppDatabase = Room.inMemoryDatabaseBuilder<AppDatabase>(context).withStarterCatalog().build()
    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create { File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb") },
    )
    val photos = PhotoStore(context)
    val catalog = CatalogRepository(db.catalog())
    val workday = Workday(db.shifts(), clock)
    val production = ProductionRepository(db.production(), catalog, settings, workday, clock)
    val shifts = ShiftRepository(db.shifts(), settings, clock)
    val backup = BackupRepository(db.backup(), photos, settings, clock)
}
