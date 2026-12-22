package com.kyledenver.productionlab.ui

import com.kyledenver.productionlab.domain.CountingRules
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.domain.WorkHours
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val time = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val date = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val month = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

fun Int.grouped(): String = String.format(Locale.US, "%,d", this)
fun Long.at(zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(this).atZone(zone)
fun Long.asTime(): String = time.format(at())
fun Long.asDate(): String = date.format(at())
fun Long.asMonth(): String = month.format(at())
fun Long.minuteOfDay(): Int = at().let { it.hour * 60 + it.minute }
fun Int.asClock(): String = time.format(LocalTime.of(this / 60 % 24, this % 60))
fun Int.asHours(): String = WorkHours.format(this)
fun Int.plural(one: String, many: String = one + "s"): String = "${grouped()} ${if (this == 1) one else many}"

fun greeting(minuteOfDay: Int): String = when {
    minuteOfDay < 12 * 60 -> "Good morning,"
    minuteOfDay < 18 * 60 -> "Good afternoon,"
    else -> "Good evening,"
}

/** The text Kyle can paste into a chat with the manager. */
fun partialSummary(day: StationDay, now: Long): String = buildString {
    appendLine("${day.station.title} partial, ${now.asDate()} ${now.asTime()}")
    appendLine("${day.done.grouped()} of ${day.total.grouped()} pcs (${day.percent}%)")
    day.products.filter { it.progress.forecast > 0 || it.progress.done > 0 }.forEach {
        val p = it.progress
        appendLine("${it.product.name}: ${p.done.grouped()} of ${p.forecast.grouped()} (${CountingRules.percent(p.done, p.forecast)}%)")
    }
}.trimEnd()
