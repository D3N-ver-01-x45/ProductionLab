package com.kyledenver.productionlab.domain

/** One entry in the count history. Undo never deletes: it adds an entry that reverses an earlier one. */
data class CountEntry(
    val id: Long,
    val pieces: Int,
    val isCrate: Boolean,
    val reversesId: Long? = null,
)

/** Everything a screen needs to know about one product on one day. */
data class Progress(
    val forecast: Int,
    val done: Int,
    val cratesUsed: Int,
    /** Null while the pieces per crate are not known yet. */
    val cratesLeft: Int?,
) {
    val percent: Int get() = CountingRules.percent(done, forecast)
    val remaining: Int get() = (forecast - done).coerceAtLeast(0)
}

object CountingRules {

    /** Rounded down, so 100% only shows when everything is done. */
    fun percent(done: Int, total: Int): Int =
        if (total <= 0) 0 else (done.toLong() * 100 / total).coerceIn(0, 100).toInt()

    fun progress(forecast: Int, entries: List<CountEntry>, crateSize: Int?): Progress {
        val done = entries.sumOf { it.pieces }
        val fullCrates = entries.filter { it.isCrate }.sumOf { if (it.reversesId == null) 1 else -1 }
        val loose = entries.filterNot { it.isCrate }.sumOf { it.pieces }
        val remaining = (forecast - done).coerceAtLeast(0)

        if (crateSize == null || crateSize <= 0) {
            // A started crate is still one crate, even before its size is known.
            return Progress(forecast, done, fullCrates + if (loose > 0) 1 else 0, cratesLeft = null)
        }
        val openCrates = ceilDiv(loose, crateSize)
        val roomInOpenCrate = openCrates * crateSize - loose
        return Progress(
            forecast = forecast,
            done = done,
            cratesUsed = fullCrates + openCrates,
            cratesLeft = ceilDiv((remaining - roomInOpenCrate).coerceAtLeast(0), crateSize),
        )
    }

    /** The latest entry that still counts, or null when there is nothing to undo. */
    fun lastUndoable(entries: List<CountEntry>): CountEntry? {
        val reversed = entries.mapNotNullTo(HashSet()) { it.reversesId }
        return entries.filter { it.reversesId == null && it.id !in reversed }.maxByOrNull { it.id }
    }

    fun ceilDiv(value: Int, by: Int): Int = if (value <= 0) 0 else (value - 1) / by + 1
}
