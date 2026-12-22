package com.kyledenver.productionlab.domain

/** The choco cake the Fryer cooks for Coating. Same mixture, two sizes, so each has its own screens on the rack. */
enum class Cake(val title: String, val fullScreen: Int, val quick: List<Int>) {
    REGULAR("Choco cake", 20, listOf(19, 18, 17, 16, 15, 14, 13, 12)),
    SMIDGETS("Choco smidgets", 150, listOf(145, 140, 135, 130, 125, 120, 110, 100)),
    /** Not made on choco cake. */
    NONE("Other", 0, emptyList());

    companion object { val counted = listOf(REGULAR, SMIDGETS) }
}

/** What the rack check tells the Fryer. All numbers are pieces unless they say screens. */
data class RackStatus(
    val leftToCoat: Int,
    /** Good pieces on each screen, in the order they were counted. Empty before the first check of the day. */
    val screens: List<Int> = emptyList(),
    val goodOnRack: Int = 0,
    /** Null before a check, because nobody knows yet what is on the rack. */
    val toCook: Int? = null,
    /** Null when there is no usable average yet, for example when every screen so far was all rejects. */
    val screensToFry: Int? = null,
    val perScreen: Int? = null,
    val checkedAt: Long? = null,
)

object RackRules {

    /**
     * [coatedSince] is what was coated after the check began. Those pieces came off the counted screens, so the
     * number to cook does not change while the rack is being used up. It only goes down when new screens are added.
     */
    fun status(leftToCoat: Int, screens: List<Int>, coatedSince: Int, checkedAt: Long?): RackStatus {
        if (screens.isEmpty()) return RackStatus(leftToCoat)
        val good = screens.sum()
        val onRack = (good - coatedSince).coerceAtLeast(0)
        val toCook = (leftToCoat - onRack).coerceAtLeast(0)
        return RackStatus(
            leftToCoat = leftToCoat,
            screens = screens,
            goodOnRack = onRack,
            toCook = toCook,
            // Divided by the exact average, not the rounded one, and rounded up so the Fryer never cooks too few.
            screensToFry = when {
                toCook == 0 -> 0
                good == 0 -> null
                else -> ((toCook.toLong() * screens.size + good - 1) / good).toInt()
            },
            perScreen = if (good == 0) null else (good + screens.size / 2) / screens.size,
            checkedAt = checkedAt,
        )
    }
}
