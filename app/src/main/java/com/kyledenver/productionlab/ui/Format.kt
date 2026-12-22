package com.kyledenver.productionlab.ui

import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.domain.WorkHours
import java.time.Instant
import java.time.LocalDate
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
fun LocalDate.asDate(): String = date.format(this)
fun Long.asMonth(): String = month.format(at())
fun Long.minuteOfDay(): Int = at().let { it.hour * 60 + it.minute }
fun Int.asClock(): String = time.format(LocalTime.of(this / 60 % 24, this % 60))
fun Int.asHours(): String = WorkHours.format(this)
fun Int.plural(one: String, many: String = one + "s"): String = "${grouped()} ${if (this == 1) one else many}"

/** The text Kyle pastes into a chat with the manager. */
fun reportText(day: StationDay, now: Long): String = buildString {
    appendLine("${day.station.title}, ${now.asDate()}, ${now.asTime()}")
    appendLine("${day.percent}% done, ${day.done.grouped()} of ${day.total.grouped()} pcs")
    // Without every crate size the number would be too low, so it is left out.
    if (day.withoutCrateSize == 0) appendLine("${day.cratesLeft.plural("crate")} left")
    appendLine()
    day.active.forEach {
        val p = it.progress
        appendLine("${it.product.name}: ${p.percent}%, ${p.done.grouped()} of ${p.forecast.grouped()}")
    }
}.trimEnd()
