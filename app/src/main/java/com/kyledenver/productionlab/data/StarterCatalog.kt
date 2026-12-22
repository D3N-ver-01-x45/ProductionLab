package com.kyledenver.productionlab.data

import com.kyledenver.productionlab.data.db.ProductEntity
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.Station

/** The products from the menu screenshots. Everything here can be changed in the app. */
object StarterCatalog {

    data class Starter(val product: ProductEntity, val sizes: List<Int>)

    /** Each fryer has its own base, so its own smidgets. */
    val fryerSmidgets = mapOf(Station.FRYING_1 to "Smidgets", Station.FRYING_2 to "Choco cake smidgets")

    /** Kyle confirmed the smidgets. The regular ones are a guess. Rack check has a list to change both. */
    fun cakeFor(station: Station, name: String): Cake = when {
        station != Station.COATING -> Cake.NONE
        name.startsWith("Smidgets") -> Cake.SMIDGETS
        name == "Choco Glaze" || name == "Choco Peanut" -> Cake.REGULAR
        else -> Cake.NONE
    }

    private val smidgetSizes = listOf(300, 400)

    val products: List<Starter> = buildList {
        station(Station.COATING, "Choco Glaze", "Choco Peanut")
        smidgets(Station.COATING, "Smidgets Choco Butternut", "Smidgets Choco Crinkles")
        station(Station.COATING, "Butternut Funbites")
        smidgets(Station.COATING, "Smidgets Dutch Choco Crunch", "Smidgets Choco Peanut")
        station(Station.COATING, "Duos Donuts N' Dip Jr.", "Strawberry Donuts N' Dip Jr.")

        station(
            Station.BAKING,
            "Double Cheese Ensaymada", "Ube Cheese Ensaymada", "Cheesy Ensaymada Bites", "Brownies", "Coffee Bun",
        )
        station(Station.FRYING_1, "Tart", "Shell", fryerSmidgets.getValue(Station.FRYING_1), photos = false)
        station(Station.FRYING_2, "Choco cake", fryerSmidgets.getValue(Station.FRYING_2), "Butter cake", photos = false)
        station(
            Station.FILLING,
            "Classic Bavarian", "Choco Bavarian", "Strawberry Bavarian", "Classic + Choco Bavarian",
            "Classic + Swiss Mocha", "Choco Bavarian Triple Choco Donut",
        )
        smidgets(Station.FILLING, "Smidgets Classic Bavarian", "Smidgets Berry Strawberry")
        station(
            Station.TOPPINGS,
            "Cookies and Cream", "Rocky Road", "Salted Toffee Caramel", "Belgian Choco Chip", "Choco Nuts",
            "Strawberry Rainbow", "Premium Twist Double Dutch", "Premium Twist Choco Mallows",
            "Premium Twist Choco Almond", "Premium Twist Choco Nibs", "Premium Twist Ultimate Choco",
            "Premium Twist Peanut Butter & Strawberry",
        )
    }

    private fun MutableList<Starter>.station(station: Station, vararg names: String, photos: Boolean = true) {
        names.forEach { add(Starter(ProductEntity(station = station, name = it, photo = if (photos) photoFor(it) else null), emptyList())) }
    }

    private fun MutableList<Starter>.smidgets(station: Station, vararg names: String) {
        names.forEach {
            add(Starter(ProductEntity(station = station, name = it, photo = photoFor(it), crateSize = smidgetSizes.first()), smidgetSizes))
        }
    }

    /** "Duos Donuts N' Dip Jr." becomes "res:product_duos_donuts_n_dip_jr". */
    fun photoFor(name: String): String =
        "res:product_" + name.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim().replace(Regex(" +"), "_")
}
