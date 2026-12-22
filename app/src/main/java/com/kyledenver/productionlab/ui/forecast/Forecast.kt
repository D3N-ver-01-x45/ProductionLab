package com.kyledenver.productionlab.ui.forecast

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.GoldButton
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.PageWithBar
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Title
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@HiltViewModel
class SetDayViewModel @Inject constructor(private val production: ProductionRepository) : ViewModel() {
    private val typing = Mutex()
    val day: StateFlow<StationDay?> = production.stationDay.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val clearedAt: StateFlow<Long?> = production.clearedAt.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun undoClear(day: StationDay, then: () -> Unit) = viewModelScope.launch { production.undoClear(day); then() }

    /** Saved on every keystroke, in order, so nothing is lost if the phone is put away mid-sheet. */
    fun set(day: Long, product: Long, pieces: Int?) = viewModelScope.launch {
        typing.withLock { production.setForecast(day, product, pieces) }
    }
}

/** The first step of the day: one total per flavor, typed from the forecast sheet. */
@Composable
fun SetDayScreen(
    day: StationDay, clearedAt: Long?, onSet: (Long, Int?) -> Unit, onUndoClear: () -> Unit, onStation: () -> Unit, onDone: () -> Unit,
) = PageWithBar(
    bar = {
        Column(Modifier.weight(1f)) {
            Text("${day.station.title} total", style = Type.Small, color = Colors.OnChocoSoft)
            RollingNumber(day.total.grouped(), Type.NumberL, color = Color.White)
        }
        GoldButton("Set the day", enabled = day.total > 0, onClick = onDone)
    },
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Title("Set the", "day", Modifier.weight(1f))
        LightButton(day.station.title, onClick = onStation)
    }
    // Only right after clearing. Once new totals are typed, Undo clear is under More, where it asks first.
    if (clearedAt != null && day.active.isEmpty()) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Day cleared", style = Type.Heading)
                    Text("At ${clearedAt.asTime()}", style = Type.Small, color = Colors.InkSoft)
                }
                PrimaryButton("Undo", onClick = onUndoClear)
            }
        }
    }
    GlassCard(gap = 0.dp) {
        Text("One total per flavor", style = Type.Heading)
        Text("Leave a flavor empty if it is not on the sheet.", style = Type.Small, color = Colors.InkSoft)
        day.products.forEachIndexed { index, row ->
            if (index > 0) Line()
            ProductRow(row.product.photo, row.product.name, detail = null) {
                key(row.product.id, day.day) {
                    // The field keeps its own text so the cursor never jumps while the total updates.
                    var text by rememberSaveable { mutableStateOf(row.progress.forecast.takeIf { it > 0 }?.toString().orEmpty()) }
                    InputField(
                        text, { text = it; onSet(row.product.id, it.toIntOrNull()) }, Modifier.width(96.dp),
                        hint = "0", description = "${row.product.name}, pieces",
                        number = true, align = TextAlign.End, last = index == day.products.lastIndex,
                    )
                }
            }
        }
    }
}
