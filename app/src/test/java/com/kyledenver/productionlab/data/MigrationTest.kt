package com.kyledenver.productionlab.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kyledenver.productionlab.data.db.AppDatabase
import com.kyledenver.productionlab.data.db.CHOCO_CAKE_SIZES
import com.kyledenver.productionlab.data.db.ForecastEntity
import com.kyledenver.productionlab.data.db.PER_STORE_TO_TOTALS
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.di.withStarterCatalog
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Installs over a phone that already has 0.1.0. Room itself checks that the result matches the new tables. */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class MigrationTest {

    @Test fun `numbers from 0_3_0 survive the update to choco cake flavors`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("v2.db").apply { parentFile!!.mkdirs() }
        createOld(file, 2).use {
            it.execSQL("INSERT INTO product (id, station, name, seasonal, hidden) VALUES (1, 'COATING', 'Choco Glaze', 0, 0), (2, 'COATING', 'Butternut Funbites', 0, 0), (3, 'COATING', 'Smidgets Choco Crinkles', 0, 0), (4, 'FRYING_2', 'Choco cake', 0, 0)")
            it.execSQL("INSERT INTO forecast (day, productId, pieces) VALUES (10, 1, 914)")
            it.execSQL("INSERT INTO count_entry (day, productId, pieces, isCrate, createdAt) VALUES (10, 1, 300, 1, 0)")
        }
        val db = Room.databaseBuilder<AppDatabase>(context, "v2.db").withStarterCatalog().addMigrations(PER_STORE_TO_TOTALS, CHOCO_CAKE_SIZES).build()
        assertEquals(listOf(ForecastEntity(10, 1, 914)), db.production().forecast(10).first())
        assertEquals(300, db.production().entries(10).first().single().pieces)
        val products = CatalogRepository(db.catalog()).products.first()
        assertEquals(listOf(Cake.REGULAR, Cake.NONE, Cake.SMIDGETS), products.take(3).map { it.cake })
        assertEquals(listOf("Choco cake", "Choco cake smidgets"), products.filter { it.station == Station.FRYING_2 }.map { it.name })
        assertEquals(listOf("Smidgets"), products.filter { it.station == Station.FRYING_1 }.map { it.name })
        db.close()
    }

    @Test fun `smidgets added by hand at Frying 2 are not doubled`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("hand.db").apply { parentFile!!.mkdirs() }
        createOld(file, 2).use { it.execSQL("INSERT INTO product (id, station, name, seasonal, hidden) VALUES (1, 'FRYING_2', 'Smidgets choco', 0, 0)") }
        val db = Room.databaseBuilder<AppDatabase>(context, "hand.db").withStarterCatalog().addMigrations(CHOCO_CAKE_SIZES).build()
        assertEquals(listOf("Smidgets choco", "Smidgets"), CatalogRepository(db.catalog()).products.first().map { it.name })
        db.close()
    }

    @Test fun `counts survive the update and the stores are added up`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        createOld(file, 1).use {
            it.execSQL("INSERT INTO product (id, station, name, seasonal, hidden) VALUES (1, 'COATING', 'Choco Glaze', 0, 0)")
            it.execSQL("INSERT INTO store (id, name, hidden) VALUES (1, 'A', 0), (2, 'B', 0), (3, 'Gone', 1)")
            it.execSQL("INSERT INTO forecast (day, productId, storeId, pieces) VALUES (10, 1, 1, 236), (10, 1, 2, 678), (10, 1, 3, 50), (11, 1, 1, 5)")
            it.execSQL("INSERT INTO count_entry (day, productId, pieces, isCrate, createdAt) VALUES (10, 1, 300, 1, 0)")
        }
        val db = Room.databaseBuilder<AppDatabase>(context, "old.db").withStarterCatalog().addMigrations(PER_STORE_TO_TOTALS, CHOCO_CAKE_SIZES).build()
        assertEquals(listOf(ForecastEntity(10, 1, 914)), db.production().forecast(10).first())
        assertEquals(listOf(ForecastEntity(11, 1, 5)), db.production().forecast(11).first())
        assertEquals(4, db.backup().storeNotes().size)
        assertEquals(300, db.production().entries(10).first().single().pieces)
        db.close()
    }

    /** Builds an old database from the schema file Room saved for that version. */
    private fun createOld(file: File, version: Int): SQLiteDatabase {
        val schema = Json.parseToJsonElement(File("schemas/${AppDatabase::class.java.name}/$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { table ->
            val name = table.getValue("tableName").jsonPrimitive.content
            val indices = table["indices"] ?: JsonArray(emptyList())
            (listOf(table) + indices.jsonArray.map { it.jsonObject }).forEach {
                db.execSQL(it.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", name))
            }
        }
        schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
        db.version = version
        return db
    }
}
