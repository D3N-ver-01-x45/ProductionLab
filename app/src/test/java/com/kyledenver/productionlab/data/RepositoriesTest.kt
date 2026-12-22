package com.kyledenver.productionlab.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.TestApp
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class RepositoriesTest {

    private val app = TestApp()

    @After fun close() = app.db.close()

    private suspend fun today(): StationDay = app.production.stationDay.first()
    private suspend fun id(name: String) = app.catalog.products.first().first { it.name == name }.id
    private suspend fun butternut() = today().products.first { it.product.name == "Smidgets Choco Butternut" }

    private suspend fun twoStores(): List<Long> {
        app.settings.setStation(Station.COATING)
        app.catalog.saveStore(null, "Store 1", "")
        app.catalog.saveStore(null, "Store 2", "Catanduanes")
        return app.catalog.stores.first().map { it.id }
    }

    @Test fun `new app has the nine coating products and every photo exists`() = runBlocking {
        val products = app.catalog.products.first()
        assertEquals(9, products.count { it.station == Station.COATING })
        products.mapNotNull { it.photo }.forEach { photo ->
            assertNotNull(photo, runCatching { R.drawable::class.java.getField(photo.removePrefix("res:")) }.getOrNull())
        }
        assertEquals(listOf(300, 400), products.first { it.name == "Smidgets Choco Butternut" }.crateSizes)
    }

    @Test fun `forecast adds the stores`() = runBlocking {
        val (one, two) = twoStores()
        val day = today().day
        val product = id("Butternut Funbites")
        app.production.setForecast(day, product, one, 236)
        app.production.setForecast(day, product, two, 678)
        assertEquals(914, today().total)
        app.production.setForecast(day, product, two, null)
        assertEquals(236, today().total)
    }

    @Test fun `count, mixed sizes and undo`() = runBlocking {
        val (one) = twoStores()
        val day = today().day
        val product = id("Smidgets Choco Butternut")
        app.production.setForecast(day, product, one, 5_200)
        repeat(6) { app.production.addCrate(day, product, 300) }
        assertEquals(1_800, butternut().progress.done)
        assertEquals(34, butternut().progress.percent)
        assertEquals(12, butternut().progress.cratesLeft)
        app.production.addCrate(day, product, 400)
        app.production.undo(day, product)
        app.production.undo(day, product)
        assertEquals(1_500, butternut().progress.done)
        repeat(9) { app.production.undo(day, product) }
        assertEquals(0, butternut().progress.done)
        assertNull(butternut().lastEntry)
    }

    @Test fun `many taps at once are all counted, and fast undo removes each once`() = runBlocking {
        twoStores()
        val day = today().day
        val product = id("Choco Glaze")
        List(40) { async(kotlinx.coroutines.Dispatchers.IO) { app.production.addCrate(day, product, 25) } }.awaitAll()
        assertEquals(1_000, today().done)
        List(10) { async(kotlinx.coroutines.Dispatchers.IO) { app.production.undo(day, product) } }.awaitAll()
        assertEquals(750, today().done)
    }

    @Test fun `changing the crate size later does not change what was counted`() = runBlocking {
        twoStores()
        val product = id("Smidgets Choco Butternut")
        app.production.addCrate(today().day, product, 300)
        app.catalog.useCrateSize(product, 400)
        assertEquals(300, butternut().progress.done)
        assertEquals(400, butternut().product.crateSize)
        app.catalog.removeCrateSize(product, 400)
        assertEquals(300, butternut().product.crateSize)
    }

    @Test fun `saved partial does not change with later taps`() = runBlocking {
        twoStores()
        val product = id("Choco Glaze")
        app.production.addLoose(today().day, product, 100)
        app.production.savePartial(today(), "summary")
        app.production.addLoose(today().day, product, 50)
        assertEquals(100, app.production.partials.first().single().done)
        assertEquals(150, today().done)
    }

    @Test fun `night shift keeps its day after midnight, a normal day starts fresh`() = runBlocking {
        app.clock.set("2027-01-05T22:00:00+08:00")
        twoStores()
        app.shifts.timeIn()
        val start = today().day
        app.production.addLoose(start, id("Choco Glaze"), 10)
        app.clock.set("2027-01-06T02:00:00+08:00")
        assertEquals(start, today().day)
        assertEquals(10, today().done)
        app.shifts.timeOut()
        assertEquals(start + 1, today().day)
        assertEquals(0, today().done)
    }

    @Test fun `forgotten time out does not hold the next day`() = runBlocking {
        app.settings.setStation(Station.COATING)
        app.shifts.timeIn()
        val start = today().day
        app.clock.set("2027-01-06T10:00:00+08:00")
        assertEquals(start + 1, today().day)
    }

    @Test fun `time in twice makes one shift, overtime waits for the answer`() = runBlocking {
        app.clock.set("2027-01-05T06:00:00+08:00")
        app.shifts.timeIn(); app.shifts.timeIn()
        app.clock.set("2027-01-05T17:30:00+08:00")
        val id = app.shifts.timeOut()!!
        assertNull(app.shifts.timeOut())
        val shift = app.shifts.shifts.first().single()
        assertEquals(630, shift.worked!!.workedMinutes)
        assertEquals(0, shift.overtimeMinutes)
        app.shifts.save(shift.copy(overtime = true))
        assertEquals(150, app.shifts.shift(id).first()!!.overtimeMinutes)
    }

    @Test fun `hidden product keeps today's numbers, preset brings it back`() = runBlocking {
        twoStores()
        val product = id("Choco Glaze")
        app.catalog.savePreset(Station.COATING, "Regular")
        app.catalog.setHidden(product, true)
        assertEquals(8, today().products.size)
        app.production.addLoose(today().day, product, 5)
        assertEquals(9, today().products.size)
        app.catalog.applyPreset(app.catalog.presets(Station.COATING).first().single())
        assertTrue(app.catalog.products.first().none { it.hidden })
    }

    @Test fun `product added to two stations is counted separately`() = runBlocking {
        app.catalog.addProduct(NewProduct("Christmas special", setOf(Station.COATING, Station.TOPPINGS), null, true, 48, null))
        val added = app.catalog.products.first().filter { it.name == "Christmas special" }
        assertEquals(2, added.size)
        assertEquals(listOf(48), added.first().crateSizes)
        app.production.addLoose(app.workday.day.first(), added.first().id, 7)
        val all = app.production.allStations.first().associateBy { it.station }
        assertEquals(7, all.getValue(Station.COATING).done)
        assertEquals(0, all.getValue(Station.TOPPINGS).done)
    }

    @Test fun `backup brings everything back`() = runBlocking {
        val (one) = twoStores()
        val product = id("Choco Glaze")
        app.photos.write("mine.jpg", byteArrayOf(1, 2, 3))
        app.catalog.addProduct(NewProduct("Mine", setOf(Station.COATING), "file:mine.jpg", false, null, null))
        app.production.setForecast(today().day, product, one, 500)
        app.production.addLoose(today().day, product, 120)
        app.production.undo(today().day, product)
        app.production.addLoose(today().day, product, 90)
        app.shifts.timeIn()
        val before = app.db.backup().export()
        val file = ByteArrayOutputStream().also { app.backup.save(it) }.toByteArray()

        app.production.addLoose(today().day, product, 999)
        app.photos.file("file:mine.jpg").delete()
        app.backup.restore(ByteArrayInputStream(file))

        assertEquals(before, app.db.backup().export())
        assertEquals(3, app.photos.read("file:mine.jpg")!!.size)
    }

    @Test fun `a wrong file is refused and nothing is lost`() = runBlocking {
        val before = app.db.backup().export()
        for (text in listOf("not json", "{}", "")) {
            assertThrows(NotABackupException::class.java) {
                runBlocking { app.backup.restore(ByteArrayInputStream(text.toByteArray())) }
            }
        }
        assertEquals(before, app.db.backup().export())
    }
}
