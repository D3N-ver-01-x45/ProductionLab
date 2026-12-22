package com.kyledenver.productionlab.ui.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.data.Workday
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.CountingRules
import com.kyledenver.productionlab.domain.RackStatus
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.components.ChocoButton
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.Pill
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Title
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.plural
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class TodayState(val day: StationDay, val now: Long, val racks: Map<Cake, RackStatus> = emptyMap())

@HiltViewModel
class TodayViewModel @Inject constructor(production: ProductionRepository, workday: Workday) : ViewModel() {
    val state: StateFlow<TodayState?> = combine(production.stationDay, workday.now, production.racks) { day, now, racks ->
        // Only the sizes on today's sheet, and only where the choco cake is coated.
        TodayState(day, now, racks.filterKeys { cake -> day.station == Station.COATING && day.products.any { it.product.cake == cake && it.progress.forecast > 0 } })
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** How far the day is. Only for looking: counting happens on Count. */
@Composable
fun TodayScreen(state: TodayState, onSetDay: () -> Unit, onRackCheck: () -> Unit) = Page {
    val day = state.day
    Row(verticalAlignment = Alignment.CenterVertically) {
        Title(day.station.title, "today", Modifier.weight(1f))
        Pill(state.now.asTime())
    }
    if (day.active.isEmpty()) {
        EmptyNote("The day is not set yet", "Type one total for each flavor.", "Set the day", onSetDay)
        return@Page
    }
    ChocoCard {
        Gauge(day.percent, Modifier.align(Alignment.CenterHorizontally))
        Row {
            Column(Modifier.weight(1f)) {
                Text("Done", style = Type.Small, color = Colors.OnChocoSoft)
                RollingNumber(day.done.grouped(), Type.NumberL, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total today", style = Type.Small, color = Colors.OnChocoSoft)
                RollingNumber(day.total.grouped(), Type.NumberL, color = Color.White)
            }
        }
        if (state.racks.isNotEmpty()) FryerLines(state.racks, onRackCheck)
    }
    GlassCard {
        Text("What you finished today", style = Type.Heading)
        if (day.moments.isEmpty()) {
            Text("The graph starts with your first crate.", style = Type.Small, color = Colors.InkSoft)
        } else {
            DayGraph(day, state.now)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat("Crates used", day.cratesUsed, Modifier.weight(1f))
        Stat("Crates left", day.cratesLeft, Modifier.weight(1f))
    }
    if (day.withoutCrateSize > 0) {
        Text(
            "${day.withoutCrateSize.plural("flavor")} not in crates left, no crate size yet",
            Modifier.padding(horizontal = 8.dp), style = Type.Small, color = Colors.InkSoft,
        )
    }
}

/** What the Fryer still has to cook. Before a rack check there is no such number, so it says so. */
@Composable
private fun FryerLines(racks: Map<Cake, RackStatus>, onRackCheck: () -> Unit) {
    Line(Color.White.copy(alpha = .17f))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Left to cook", Modifier.weight(1f), style = Type.Heading, color = Color.White)
        ChocoButton("Rack check", onClick = onRackCheck)
    }
    racks.forEach { (cake, rack) ->
        val toCook = rack.toCook
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(cake.title, style = Type.Label, color = Color.White)
                Text(rack.checkedAt?.let { "Checked ${it.asTime()}" } ?: "Rack not checked yet", style = Type.Small, color = Colors.OnChocoSoft)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (toCook == null) "?" else "${toCook.grouped()} pcs", style = Type.NumberM, color = Color.White)
                Text(
                    when (toCook) {
                        null -> "${rack.leftToCoat.grouped()} left to coat"
                        0 -> "Enough on the rack"
                        else -> rack.screensToFry?.plural("screen") ?: "No good pieces yet"
                    },
                    style = Type.Small, color = Colors.OnChocoSoft,
                )
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, modifier: Modifier) = GlassCard(modifier, gap = 2.dp) {
    Text(label, style = Type.Small, color = Colors.InkSoft)
    RollingNumber(value.grouped(), Type.NumberL)
}

@Composable
private fun Gauge(percent: Int, modifier: Modifier = Modifier) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(percent) { sweep.animateTo(percent / 100f, tween(1_100, easing = FastOutSlowInEasing)) }
    Box(modifier.size(260.dp, 192.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.size(260.dp, 192.dp)) {
            val middle = Offset(size.width / 2, 128.dp.toPx())
            val ticks = 49
            repeat(ticks) { i ->
                val part = i / (ticks - 1f)
                val angle = Math.toRadians(150.0 + part * 240.0)
                val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val on = sweep.value > 0f && part <= sweep.value
                drawLine(
                    if (on) Colors.Khaki else Color.White.copy(alpha = .17f),
                    middle + direction * 92.dp.toPx(), middle + direction * 118.dp.toPx(), 5.dp.toPx(), StrokeCap.Round,
                )
            }
        }
        Column(Modifier.padding(top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            RollingNumber("$percent%", Type.NumberXL, color = Color.White)
            Text("of today's total", style = Type.Small, color = Colors.OnChocoSoft)
        }
    }
}

/** Percent done from the first crate until now. */
@Composable
private fun DayGraph(day: StationDay, now: Long) {
    val start = day.moments.first().at
    // The clock moves once a minute, so a crate counted since then can be newer than it.
    val latest = maxOf(now, day.moments.last().at)
    // At least half an hour wide, so the first few crates do not fill the whole graph.
    val end = maxOf(latest, start + 30 * 60_000L)
    val top = when { day.percent <= 20 -> 20; day.percent <= 50 -> 50; else -> 100 }
    val summary = "${day.percent}% done since ${start.asTime()}"

    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = summary }, Arrangement.spacedBy(10.dp)) {
        Column(Modifier.height(140.dp), Arrangement.SpaceBetween, Alignment.End) {
            listOf(top, top / 2, 0).forEach { Text("$it%", style = Type.Small, color = Colors.InkSoft) }
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(140.dp).padding(vertical = 9.dp)) {
                fun x(at: Long) = (at - start).toFloat() / (end - start) * (size.width - 8.dp.toPx())
                fun y(percent: Float) = size.height * (1 - percent / top)
                listOf(0f, top / 2f, top.toFloat()).forEach {
                    drawLine(Colors.Wood.copy(alpha = .16f), Offset(0f, y(it)), Offset(size.width, y(it)), 1.dp.toPx())
                }
                val line = Path().apply { moveTo(0f, y(0f)) }
                var sum = 0
                day.moments.forEach {
                    sum += it.pieces
                    line.lineTo(x(it.at), y(CountingRules.percent(sum, day.total).toFloat()))
                }
                val dot = Offset(x(latest), y(day.percent.toFloat()))
                line.lineTo(dot.x, dot.y)
                val area = Path().apply { addPath(line); lineTo(dot.x, y(0f)); close() }
                drawPath(area, Brush.verticalGradient(listOf(Colors.Khaki.copy(alpha = .65f), Colors.Khaki.copy(alpha = .06f))))
                drawPath(line, Colors.Wood, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(Color.White, 6.dp.toPx(), dot)
                drawCircle(Colors.Wood, 6.dp.toPx(), dot, style = Stroke(2.5.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                listOf(start, end).forEach { Text(it.asTime(), style = Type.Small, color = Colors.InkSoft) }
            }
        }
    }
}
