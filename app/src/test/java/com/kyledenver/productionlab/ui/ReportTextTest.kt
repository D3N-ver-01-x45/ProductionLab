package com.kyledenver.productionlab.ui

import com.kyledenver.productionlab.domain.CountEntry
import com.kyledenver.productionlab.domain.CountingRules
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.ProductDay
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ReportTextTest {
    private val now = LocalDateTime.parse("2027-01-04T10:45").atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun row(id: Long, name: String, forecast: Int, crates: Int, crateSize: Int?): ProductDay {
        val entries = List(crates) { CountEntry(id * 100 + it, crateSize!!, isCrate = true) }
        val product = Product(id, Station.COATING, name, null, false, false, null, crateSize, listOfNotNull(crateSize), null)
        return ProductDay(product, CountingRules.progress(forecast, entries, crateSize), CountingRules.lastUndoable(entries))
    }

    @Test fun `the manager gets the total first, then each flavor on the sheet`() {
        val day = StationDay(
            Station.COATING, 0,
            listOf(row(1, "Butternut", 5_200, 6, 300), row(2, "Choco Glaze", 2_600, 4, 25), row(3, "Not on the sheet", 0, 0, 25)),
        )
        assertEquals(
            """
            Coating, Mon, Jan 4, 10:45 AM
            24% done, 1,900 of 7,800 pcs
            112 crates left

            Butternut: 34%, 1,800 of 5,200
            Choco Glaze: 3%, 100 of 2,600
            """.trimIndent(),
            reportText(day, now),
        )
    }

    @Test fun `crates left is not sent while a crate size is missing`() {
        val day = StationDay(Station.COATING, 0, listOf(row(1, "Butternut", 5_200, 6, 300), row(2, "Choco Glaze", 2_600, 0, null)))
        assertFalse("left" in reportText(day, now))
    }
}
