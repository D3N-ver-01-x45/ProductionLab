package com.kyledenver.productionlab.domain

object Forecasting {

    /**
     * Percent expected at [targetMinute] if work goes on at the average speed so far.
     * Null until there is enough of the day to judge from.
     */
    fun percentAt(targetMinute: Int, startMinute: Int, nowMinute: Int, done: Int, total: Int): Int? {
        val elapsed = nowMinute - startMinute
        if (elapsed < MIN_ELAPSED || done <= 0 || total <= 0 || targetMinute <= nowMinute) return null
        val expected = done.toLong() * (targetMinute - startMinute) / elapsed
        return CountingRules.percent(expected.coerceAtMost(total.toLong()).toInt(), total)
    }

    private const val MIN_ELAPSED = 10
}
