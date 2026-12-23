package com.kyledenver.productionlab.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.TestApp
import com.kyledenver.productionlab.domain.Cake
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

    private suspend fun rack(cake: Cake = Cake.REGULAR) = app.production.racks.first().getValue(cake)

    private suspend fun atCoating() = app.settings.setStation(Station.COATING)

    @Test fun `new app has the nine coating products and no photo is missing`() = runBlocking {
        val products = app.catalog.products.first()
        assertEquals(9, products.count { it.station == Station.COATING })
        val photos = products.mapNotNull { it.photo }
        val missing = photos.filter { runCatching { R.drawable::class.java.getField(it.removePrefix("res:")) }.isFailure }
        // The photos are not in git, so a fresh clone has none of them.
        assertTrue("Missing: $missing", missing.isEmpty() || missing.size == photos.size)
        assertEquals(listOf(300, 400), products.first { it.name == "Smidgets Choco Butternut" }.crateSizes)
    }

    @Test fun `one total per flavor makes the station total, and a second value replaces the first`() = runBlocking {
        atCoating()
        val day = today().day
        app.production.setForecast(day, id("Butternut Funbites"), 914)
        app.production.setForecast(day, id("Choco Glaze"), 86)
        assertEquals(1_000, today().total)
        app.production.setForecast(day, id("Butternut Funbites"), 700)
        assertEquals(786, today().total)
        app.production.setForecast(day, id("Butternut Funbites"), null)
        assertEquals(86, today().total)
    }

    @Test fun `store notes never change the numbers`() = runBlocking {
        atCoating()
        val product = id("Choco Glaze")
        app.production.setForecast(today().day, product, 500)
        app.catalog.saveStore(null, "Store 1", "")
        app.production.setStoreNote(today().day, product, app.catalog.stores.first().single().id, 9_999)
        assertEquals(9_999, app.production.storeNotes(today().day).first().single().pieces)
        assertEquals(500, today().total)
    }

    @Test fun `undo finds the newest tap of any flavor`() = runBlocking {
        atCoating()
        val day = today().day
        app.production.addCrate(day, id("Smidgets Choco Butternut"), 300)
        app.production.addCrate(day, id("Choco Glaze"), 25)
        assertEquals("Choco Glaze", today().lastTapped!!.product.name)
        app.production.undo(day, today().products.mapTo(HashSet()) { it.product.id })
        assertEquals("Smidgets Choco Butternut", today().lastTapped!!.product.name)
        app.production.undo(day, today().products.mapTo(HashSet()) { it.product.id })
        assertNull(today().lastTapped)
        assertEquals(0, today().done)
    }

    @Test fun `clearing the day empties this station today and nothing else`() = runBlocking {
        atCoating()
        val day = today().day
        val glaze = id("Choco Glaze")
        val brownies = id("Brownies")
        app.production.setForecast(day, glaze, 500)
        app.production.setForecast(day - 1, glaze, 400)
        app.production.setForecast(day, brownies, 20)
        repeat(3) { app.production.addCrate(day, glaze, 25) }
        app.production.addCrate(day, brownies, 10)
        app.production.undo(day, setOf(glaze))
        app.production.savePartial(today(), "text")
        val before = app.db.backup().export()

        app.production.clearDay(today())

        assertEquals(0, today().total)
        assertEquals(0, today().done)
        assertNull(today().lastTapped)
        assertEquals(0, app.production.partials.first().size)
        assertEquals(9, today().products.size)
        val baking = app.production.allStations.first().first { it.station == Station.BAKING }
        assertEquals(20, baking.total)
        assertEquals(10, baking.done)
        assertEquals(400, app.db.backup().forecast().single { it.day == day - 1 }.pieces)
        app.production.setForecast(day, glaze, 100)
        app.production.addCrate(day, glaze, 25)
        assertEquals(25, today().percent)

        assertNotNull(app.production.clearedAt.first())
        app.production.undoClear(today())
        val after = app.db.backup().export()
        assertEquals(before.entries.toSet(), after.entries.toSet())
        assertEquals(before.forecast.toSet(), after.forecast.toSet())
        assertEquals(before.partials, after.partials)
        assertNull(app.production.clearedAt.first())
        app.production.undoClear(today())
        assertEquals(50, today().done)
    }

    @Test fun `a cleared day cannot come back on another day or after a restore`() = runBlocking {
        atCoating()
        app.production.setForecast(today().day, id("Choco Glaze"), 500)
        val file = ByteArrayOutputStream().also { app.backup.save(it) }.toByteArray()
        app.production.clearDay(today())
        app.clock.set("2027-01-06T08:00:00+08:00")
        assertNull(app.production.clearedAt.first())
        app.clock.set("2027-01-05T12:00:00+08:00")
        assertNotNull(app.production.clearedAt.first())
        app.backup.restore(ByteArrayInputStream(file))
        assertNull(app.production.clearedAt.first())
        assertEquals(500, today().total)
    }

    @Test fun `rack check stays right while the rack is used up and new screens arrive`() = runBlocking {
        atCoating()
        val day = today().day
        val glaze = id("Choco Glaze")
        app.production.setForecast(day, glaze, 1_000)
        app.production.setForecast(day, id("Butternut Funbites"), 5_000)
        app.production.addCrate(day, glaze, 100)
        assertNull(rack().toCook)
        assertEquals(900, rack().leftToCoat)

        app.clock.set("2027-01-05T11:00:00+08:00")
        listOf(20, 17, 16, 12, 5).forEach { app.production.addScreen(day, Cake.REGULAR, it) }
        app.production.undoScreen(Cake.REGULAR)
        assertEquals(835, rack().toCook)
        assertEquals(52, rack().screensToFry)

        app.clock.set("2027-01-05T11:30:00+08:00")
        app.production.addCrate(day, glaze, 25)
        assertEquals(835, rack().toCook)
        assertEquals(40, rack().goodOnRack)
        app.production.addScreen(day, Cake.REGULAR, 20)
        assertEquals(815, rack().toCook)

        app.catalog.setCake(id("Butternut Funbites"), Cake.REGULAR)
        assertEquals(5_815, rack().toCook)
        app.catalog.setCake(id("Butternut Funbites"), Cake.NONE)

        app.production.clearDay(today())
        assertNull(rack().toCook)
        app.production.undoClear(today())
        assertEquals(815, rack().toCook)

        app.clock.set("2027-01-06T08:00:00+08:00")
        assertNull(rack().toCook)
    }

    @Test fun `choco cake and smidgets are never mixed`() = runBlocking {
        atCoating()
        val day = today().day
        app.production.setForecast(day, id("Choco Glaze"), 100)
        app.production.setForecast(day, id("Smidgets Choco Butternut"), 1_000)
        app.production.addScreen(day, Cake.SMIDGETS, 150)
        assertNull(rack().toCook)
        assertEquals(850, rack(Cake.SMIDGETS).toCook)
        assertEquals(6, rack(Cake.SMIDGETS).screensToFry)
        app.production.addScreen(day, Cake.REGULAR, 20)
        app.production.newRackCheck(Cake.SMIDGETS)
        assertEquals(80, rack().toCook)
        assertNull(rack(Cake.SMIDGETS).toCook)
    }

    @Test fun `a backup from 0_3_0 gets the smidgets for both fryers`() = runBlocking {
        val file = ByteArrayOutputStream().also { app.backup.save(it) }.toString()
        val old = file.replace("\"format\":3", "\"format\":2").replace("\"Choco cake smidgets\"", "\"Old 1\"").replace("\"Smidgets\"", "\"Old 2\"")
        app.backup.restore(ByteArrayInputStream(old.toByteArray()))
        val products = app.catalog.products.first()
        assertEquals(1, products.count { it.name == "Choco cake smidgets" && it.station == Station.FRYING_2 })
        assertEquals(1, products.count { it.name == "Smidgets" && it.station == Station.FRYING_1 })
    }

    @Test fun `the graph leaves out undone taps`() = runBlocking {
        atCoating()
        val day = today().day
        val glaze = id("Choco Glaze")
        repeat(3) { app.production.addCrate(day, glaze, 25) }
        app.production.undo(day, setOf(glaze))
        assertEquals(listOf(25, 25), today().moments.map { it.pieces })
        assertEquals(today().done, today().moments.sumOf { it.pieces })
    }

    @Test fun `count, mixed sizes and undo`() = runBlocking {
        atCoating()
        val day = today().day
        val product = id("Smidgets Choco Butternut")
        app.production.setForecast(day, product, 5_200)
        repeat(6) { app.production.addCrate(day, product, 300) }
        assertEquals(1_800, butternut().progress.done)
        assertEquals(34, butternut().progress.percent)
        assertEquals(12, butternut().progress.cratesLeft)
        app.production.addCrate(day, product, 400)
        app.production.undo(day, setOf(product))
        app.production.undo(day, setOf(product))
        assertEquals(1_500, butternut().progress.done)
        repeat(9) { app.production.undo(day, setOf(product)) }
        assertEquals(0, butternut().progress.done)
        assertNull(butternut().lastEntry)
    }

    @Test fun `many taps at once are all counted, and fast undo removes each once`() = runBlocking {
        atCoating()
        val day = today().day
        val product = id("Choco Glaze")
        List(40) { async(kotlinx.coroutines.Dispatchers.IO) { app.production.addCrate(day, product, 25) } }.awaitAll()
        assertEquals(1_000, today().done)
        List(10) { async(kotlinx.coroutines.Dispatchers.IO) { app.production.undo(day, setOf(product)) } }.awaitAll()
        assertEquals(750, today().done)
    }

    @Test fun `changing the crate size later does not change what was counted`() = runBlocking {
        atCoating()
        val product = id("Smidgets Choco Butternut")
        app.production.addCrate(today().day, product, 300)
        app.catalog.useCrateSize(product, 400)
        assertEquals(300, butternut().progress.done)
        assertEquals(400, butternut().product.crateSize)
        app.catalog.removeCrateSize(product, 400)
        assertEquals(300, butternut().product.crateSize)
    }

    @Test fun `saved partial does not change with later taps`() = runBlocking {
        atCoating()
        val product = id("Choco Glaze")
        app.production.addLoose(today().day, product, 100)
        app.production.savePartial(today(), "summary")
        app.production.addLoose(today().day, product, 50)
        assertEquals(100, app.production.partials.first().single().done)
        assertEquals(150, today().done)
    }

    @Test fun `night shift keeps its day after midnight, a normal day starts fresh`() = runBlocking {
        app.clock.set("2027-01-05T22:00:00+08:00")
        atCoating()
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
        atCoating()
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
        app.catalog.addProduct(NewProduct("Christmas special", setOf(Station.COATING, Station.TOPPINGS), null, true, 48))
        val added = app.catalog.products.first().filter { it.name == "Christmas special" }
        assertEquals(2, added.size)
        assertEquals(listOf(48), added.first().crateSizes)
        app.production.addLoose(app.workday.day.first(), added.first().id, 7)
        val all = app.production.allStations.first().associateBy { it.station }
        assertEquals(7, all.getValue(Station.COATING).done)
        assertEquals(0, all.getValue(Station.TOPPINGS).done)
    }

    @Test fun `backup brings everything back`() = runBlocking {
        atCoating()
        val product = id("Choco Glaze")
        app.photos.write("mine.jpg", byteArrayOf(1, 2, 3))
        app.catalog.addProduct(NewProduct("Mine", setOf(Station.COATING), "file:mine.jpg", false, null))
        app.production.setForecast(today().day, product, 500)
        app.production.addLoose(today().day, product, 120)
        app.production.undo(today().day, setOf(product))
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

    @Test fun `a backup from 0_1_0 gets its totals from the stores`() = runBlocking {
        atCoating()
        val product = id("Choco Glaze")
        val old = """{"app":"ProductionLab","format":1,"savedAt":0,"tables":{"areas":[],
            "stores":[{"id":1,"name":"A"},{"id":2,"name":"B"},{"id":3,"name":"Gone","hidden":true}],
            "products":[{"id":$product,"station":"COATING","name":"Choco Glaze"}],"crateSizes":[],
            "forecast":[{"day":${today().day},"productId":$product,"storeId":1,"pieces":236},
                {"day":${today().day},"productId":$product,"storeId":2,"pieces":678},
                {"day":${today().day},"productId":$product,"storeId":3,"pieces":50}],
            "entries":[],"partials":[],"shifts":[],"presets":[]}}"""
        app.backup.restore(ByteArrayInputStream(old.toByteArray()))
        assertEquals(914, today().total)
        assertEquals(3, app.db.backup().storeNotes().size)
    }
}
