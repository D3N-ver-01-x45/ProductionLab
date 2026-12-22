package com.kyledenver.productionlab.domain

enum class Station(val title: String, val detail: String) {
    COATING("Coating", "Glazes, smidgets and dip cups"),
    BAKING("Baking", "Ensaymada, brownies, buns"),
    FRYING_1("Frying 1", "Tarts and shells"),
    FRYING_2("Frying 2", "Choco cake and butter cake"),
    FILLING("Filling", "Drum glaze, tarts, shells"),
    TOPPINGS("Toppings", "Classics and Premium Twists"),
}

data class Product(
    val id: Long,
    val station: Station,
    val name: String,
    /** "res:name" for a built-in photo, "file:name" for one Kyle added, null for a drawn donut. */
    val photo: String?,
    val seasonal: Boolean,
    val hidden: Boolean,
    val crateSize: Int?,
    val crateSizes: List<Int>,
    val piecesPerScreen: Int?,
    /** The size of choco cake it is made on, for the rack check. */
    val cake: Cake = Cake.NONE,
)

data class Store(val id: Long, val name: String, val areaId: Long?, val areaName: String?)

data class ProductDay(
    val product: Product,
    val progress: Progress,
    val lastEntry: CountEntry?,
)

/** Pieces added at one time, without the taps that were undone. */
data class CountMoment(val at: Long, val pieces: Int, val productId: Long)

/** One station on one working day. Every screen reads its numbers from here. */
data class StationDay(
    val station: Station,
    val day: Long,
    val products: List<ProductDay>,
    /** Oldest first. */
    val moments: List<CountMoment> = emptyList(),
) {
    val total: Int = products.sumOf { it.progress.forecast }
    val done: Int = products.sumOf { it.progress.done }
    val percent: Int = CountingRules.percent(done, total)
    val cratesUsed: Int = products.sumOf { it.progress.cratesUsed }
    val cratesLeft: Int = products.sumOf { it.progress.cratesLeft ?: 0 }

    /** Flavors on today's sheet, plus any that were counted anyway. */
    val active: List<ProductDay> = products.filter { it.progress.forecast > 0 || it.lastEntry != null }

    /** The flavor of the newest tap that can still be undone. */
    val lastTapped: ProductDay? = products.filter { it.lastEntry != null }.maxByOrNull { it.lastEntry!!.id }

    /** Products with pieces still to pack but no crate size, so [cratesLeft] leaves them out. */
    val withoutCrateSize: Int = products.count { it.progress.cratesLeft == null && it.progress.remaining > 0 }
}

data class Partial(
    val id: Long,
    val savedAt: Long,
    val done: Int,
    val total: Int,
) {
    val percent: Int get() = CountingRules.percent(done, total)
}

data class Shift(
    val id: Long,
    val timeIn: Long,
    val timeOut: Long?,
    val breakMinutes: Int,
    val normalMinutes: Int,
    /** Null until Kyle answers whether the extra time was overtime. */
    val overtime: Boolean?,
) {
    val worked: WorkedTime?
        get() = timeOut?.let {
            WorkHours.calculate(
                java.time.Instant.ofEpochMilli(timeIn),
                java.time.Instant.ofEpochMilli(it),
                breakMinutes,
                normalMinutes,
            )
        }
    val overtimeMinutes: Int get() = if (overtime == true) worked?.extraMinutes ?: 0 else 0
}
