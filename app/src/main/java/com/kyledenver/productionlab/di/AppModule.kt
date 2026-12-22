package com.kyledenver.productionlab.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import com.kyledenver.productionlab.data.StarterCatalog
import com.kyledenver.productionlab.data.db.AppDatabase
import com.kyledenver.productionlab.data.db.CHOCO_CAKE_SIZES
import com.kyledenver.productionlab.data.db.PER_STORE_TO_TOTALS
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder<AppDatabase>(context, "production-lab.db")
            .withStarterCatalog().addMigrations(PER_STORE_TO_TOTALS, CHOCO_CAKE_SIZES).build()

    @Provides fun catalog(db: AppDatabase) = db.catalog()
    @Provides fun production(db: AppDatabase) = db.production()
    @Provides fun shifts(db: AppDatabase) = db.shifts()
    @Provides fun backup(db: AppDatabase) = db.backup()

    @Provides @Singleton
    fun settings(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides fun clock(): Clock = Clock.systemDefaultZone()
}

/** Fills a brand-new database with the known products, in the same step that creates it. */
fun RoomDatabase.Builder<AppDatabase>.withStarterCatalog(): RoomDatabase.Builder<AppDatabase> =
    setDriver(AndroidSQLiteDriver()).addCallback(object : RoomDatabase.Callback() {
        override suspend fun onCreate(connection: SQLiteConnection) {
            StarterCatalog.products.forEachIndexed { index, (product, sizes) ->
                val id = index + 1L
                connection.prepare(
                    "INSERT INTO product (id, station, name, photo, seasonal, hidden, crateSize) VALUES (?, ?, ?, ?, 0, 0, ?)",
                ).use {
                    it.bindLong(1, id)
                    it.bindText(2, product.station.name)
                    it.bindText(3, product.name)
                    product.photo?.let { photo -> it.bindText(4, photo) } ?: it.bindNull(4)
                    product.crateSize?.let { size -> it.bindLong(5, size.toLong()) } ?: it.bindNull(5)
                    it.step()
                }
                sizes.forEach { size -> connection.execSQL("INSERT INTO crate_size (productId, pieces) VALUES ($id, $size)") }
            }
        }
    })
