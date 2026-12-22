package com.kyledenver.productionlab.ui.partial

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.Workday
import com.kyledenver.productionlab.domain.Partial
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.asClock
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.TapField
import com.kyledenver.productionlab.ui.components.TimeDialog
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.partialSummary
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import com.kyledenver.productionlab.ui.today.TruckLine
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PartialState(val day: StationDay, val now: Long, val truckMinute: Int, val saved: List<Partial>)

@HiltViewModel
class PartialViewModel @Inject constructor(
    private val production: ProductionRepository, private val settings: SettingsRepository, workday: Workday, private val clock: Clock,
) : ViewModel() {
    val state: StateFlow<PartialState?> =
        combine(production.stationDay, workday.now, settings.settings, production.partials) { day, now, settings, saved ->
            PartialState(day, now, settings.truckMinute, saved)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(day: StationDay) = viewModelScope.launch { production.savePartial(day, partialSummary(day, clock.millis())) }
    fun truck(minute: Int) = viewModelScope.launch { settings.setTruckMinute(minute) }
}

@Composable
fun PartialScreen(state: PartialState, onSave: () -> Unit, onTruck: (Int) -> Unit, onBack: () -> Unit) = Page {
    val day = state.day
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2_500); copied = false } }
    LaunchedEffect(justSaved) { if (justSaved) { delay(2_500); justSaved = false } }

    BackTitle("Partial", "report", onBack)
    ChocoCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Text("At ${state.now.asTime()}", style = Type.Small, color = Colors.OnChocoSoft)
                RollingNumber("${day.percent}%", Type.NumberXL, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Pieces done", style = Type.Small, color = Colors.OnChocoSoft)
                RollingNumber(day.done.grouped(), Type.NumberL, color = Color.White)
                Text("of ${day.total.grouped()}", style = Type.Small, color = Colors.OnChocoSoft)
            }
        }
        TruckLine(state.truckMinute, state.now)
    }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Truck time", Modifier.weight(1f), style = Type.Heading)
            TapField(null, state.truckMinute.asClock()) { pickTime = true }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PrimaryButton(if (justSaved) "Saved" else "Save partial", Modifier.weight(1f), enabled = !justSaved) { justSaved = true; onSave() }
        LightButton(if (copied) "Copied" else "Copy summary", Modifier.weight(1f)) {
            val text = partialSummary(day, state.now)
            scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Partial", text).toClipEntry()); copied = true }
        }
    }
    if (state.saved.isNotEmpty()) {
        GlassCard(gap = 0.dp) {
            Text("Saved partials", style = Type.Heading)
            state.saved.forEachIndexed { index, partial ->
                if (index > 0) Line()
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(partial.savedAt.asTime(), style = Type.Label)
                        Text("${partial.done.grouped()} of ${partial.total.grouped()} pcs", style = Type.Small, color = Colors.InkSoft)
                    }
                    Text("${partial.percent}%", style = Type.NumberM)
                }
            }
        }
    }
    GlassCard(gap = 0.dp) {
        Text("By donut", style = Type.Heading)
        val active = day.products.filter { it.progress.forecast > 0 || it.progress.done > 0 }
        if (active.isEmpty()) Text("Nothing ordered or counted yet.", style = Type.Small, color = Colors.InkSoft)
        active.forEachIndexed { index, row ->
            if (index > 0) Line()
            ProductRow(row.product.photo, row.product.name, "${row.progress.done.grouped()} of ${row.progress.forecast.grouped()}") {
                Text("${row.progress.percent}%", style = Type.NumberM)
            }
        }
    }
    if (pickTime) TimeDialog("Truck time", state.truckMinute, { pickTime = false }, onTruck)
}
