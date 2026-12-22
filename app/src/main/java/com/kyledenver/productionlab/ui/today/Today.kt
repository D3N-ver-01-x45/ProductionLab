package com.kyledenver.productionlab.ui.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.ShiftRepository
import com.kyledenver.productionlab.data.Workday
import com.kyledenver.productionlab.domain.CountingRules
import com.kyledenver.productionlab.domain.Forecasting
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.asClock
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.MenuButton
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.Pill
import com.kyledenver.productionlab.ui.components.PineCard
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.ProgressBar
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Title
import com.kyledenver.productionlab.ui.greeting
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.minuteOfDay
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

data class TodayState(val day: StationDay, val now: Long, val truckMinute: Int, val startedAt: Long?)

@HiltViewModel
class TodayViewModel @Inject constructor(
    production: ProductionRepository, settings: SettingsRepository, shifts: ShiftRepository, workday: Workday,
) : ViewModel() {
    val state: StateFlow<TodayState?> =
        combine(production.stationDay, workday.now, settings.settings, shifts.shifts) { day, now, settings, all ->
            TodayState(day, now, settings.truckMinute, all.firstOrNull { it.timeOut == null }?.timeIn ?: day.moments.firstOrNull()?.at)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun TodayScreen(state: TodayState, onMenu: () -> Unit, onForecast: () -> Unit, onProduct: (Long) -> Unit) = Page {
    val day = state.day
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("${day.station.title} station", dot = true)
        Box(Modifier.weight(1f))
        Pill(state.now.asTime())
        MenuButton(onMenu)
    }
    Title(greeting(state.now.minuteOfDay()), "Kyle")

    PineCard {
        Text("Shift progress", style = Type.Heading, color = Color.White)
        Gauge(day.percent, Modifier.align(Alignment.CenterHorizontally))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Done", style = Type.Small, color = Colors.OnPineSoft)
                RollingNumber(day.done.grouped(), Type.NumberL, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Forecast", style = Type.Small, color = Colors.OnPineSoft)
                RollingNumber(day.total.grouped(), Type.NumberL, color = Color.White)
            }
        }
        TruckLine(state.truckMinute, state.now)
    }

    if (day.total == 0) {
        EmptyNote("No forecast for today yet", "Type in what each store ordered and the app adds it up.", "Enter forecast", onForecast)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard("Crates used", day.cratesUsed, Modifier.weight(1f))
        StatCard("Crates still needed", day.cratesLeft, Modifier.weight(1f))
    }
    if (day.withoutCrateSize > 0) {
        Text(
            "Crates still needed leaves out ${day.withoutCrateSize.plural("product")} with no crate size yet.",
            style = Type.Small, color = Colors.InkSoft,
        )
    }

    if (day.total > 0 && day.moments.isNotEmpty()) PaceCard(state)

    GlassCard(gap = 0.dp) {
        Text("Tap a donut to count it", style = Type.Heading)
        day.products.forEachIndexed { index, row ->
            if (index > 0) Line()
            ProductRow(
                row.product.photo, row.product.name, null,
                Modifier.clickable(role = Role.Button) { onProduct(row.product.id) },
                below = { ProgressBar(row.progress.done / row.progress.forecast.coerceAtLeast(1).toFloat(), height = 7.dp) },
            ) { Text("${row.progress.percent}%", style = Type.Label) }
        }
    }
}

@Composable
fun TruckLine(truckMinute: Int, now: Long) {
    val left = truckMinute - now.minuteOfDay()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .1f)).padding(16.dp, 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Partial, truck at ${truckMinute.asClock()}", style = Type.Body, color = Color.White)
        Text(
            if (left > 0) (if (left >= 60) "${left / 60}h ${left % 60}m left" else "${left}m left") else "Time passed",
            style = Type.Label, color = Colors.Sun,
        )
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier) = GlassCard(modifier, gap = 2.dp) {
    Text(label, style = Type.Small, color = Colors.InkSoft)
    RollingNumber(value.grouped(), Type.NumberL)
}

@Composable
private fun Gauge(percent: Int, modifier: Modifier = Modifier) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(percent) { sweep.animateTo(percent / 100f, tween(1_100, easing = FastOutSlowInEasing)) }
    Box(modifier.size(260.dp, 192.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(260.dp, 192.dp)) {
            val middle = Offset(size.width / 2, 128.dp.toPx())
            val ticks = 49
            repeat(ticks) { i ->
                val part = i / (ticks - 1f)
                val angle = Math.toRadians(150.0 + part * 240.0)
                val on = part <= sweep.value && sweep.value > 0f
                val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                drawLine(
                    if (on) lerp(Color(0xFF19B389), Colors.Mint, part) else Color.White.copy(alpha = .17f),
                    middle + direction * 92.dp.toPx(), middle + direction * 118.dp.toPx(), 5.dp.toPx(), StrokeCap.Round,
                )
            }
        }
        Column(Modifier.padding(top = 58.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            RollingNumber("$percent%", Type.NumberXL, color = Color.White)
            Text("of today's forecast", style = Type.Small, color = Colors.OnPineSoft)
        }
    }
}

@Composable
private fun PaceCard(state: TodayState) = GlassCard {
    val day = state.day
    val start = state.startedAt ?: day.moments.first().at
    // The clock moves once a minute, so a crate counted since then can be newer than it.
    val latest = maxOf(state.now, day.moments.maxOfOrNull { it.at } ?: 0L)
    val truck = state.now + (state.truckMinute - state.now.minuteOfDay()) * 60_000L
    val end = maxOf(truck, latest).coerceAtLeast(start + 60_000L)
    val expected = Forecasting.percentAt(
        ((truck - start) / 60_000L).toInt(), 0, ((state.now - start) / 60_000L).toInt(), day.done, day.total,
    )
    Text("Percent through the shift", style = Type.Heading)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.height(120.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf("100", "50", "0").forEach { Text(it, style = Type.Small, color = Colors.InkSoft) }
        }
        Canvas(Modifier.weight(1f).height(120.dp).padding(vertical = 9.dp)) {
            fun x(at: Long) = ((at - start).toFloat() / (end - start)).coerceIn(0f, 1f) * (size.width - 10.dp.toPx())
            fun y(percent: Float) = size.height * (1 - percent / 100f)
            listOf(0f, 50f, 100f).forEach { drawLine(Colors.MintDeep.copy(alpha = .14f), Offset(0f, y(it)), Offset(size.width, y(it)), 1.dp.toPx()) }
            val line = Path().apply { moveTo(0f, y(0f)) }
            var sum = 0
            day.moments.forEach {
                sum += it.pieces
                line.lineTo(x(it.at), y(CountingRules.percent(sum, day.total).toFloat()))
            }
            val now = Offset(x(latest), y(day.percent.toFloat()))
            line.lineTo(now.x, now.y)
            val area = Path().apply { addPath(line); lineTo(now.x, y(0f)); close() }
            drawPath(area, Brush.verticalGradient(listOf(Colors.Mint.copy(alpha = .45f), Colors.Mint.copy(alpha = .05f))))
            drawPath(line, Colors.MintDeep, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            if (expected != null) {
                drawLine(
                    Colors.MintDeep, now, Offset(x(truck), y(expected.toFloat())), 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())),
                )
            }
            drawCircle(Color.White, 6.dp.toPx(), now)
            drawCircle(Colors.MintDeep, 6.dp.toPx(), now, style = Stroke(2.5.dp.toPx()))
        }
    }
    Text(
        when {
            expected != null -> "Since ${start.asTime()}. At this pace, about $expected% by ${state.truckMinute.asClock()}."
            else -> "Since ${start.asTime()}."
        },
        style = Type.Small, color = Colors.InkSoft,
    )
}
