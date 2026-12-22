package com.kyledenver.productionlab.ui.forecast

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PineCard
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.TitleBar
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
class ForecastViewModel @Inject constructor(private val production: ProductionRepository) : ViewModel() {
    private val typing = Mutex()
    val day: StateFlow<StationDay?> = production.stationDay.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saved on every keystroke, in order, so nothing is lost if the phone is put away mid-sheet. */
    fun set(day: Long, product: Long, pieces: Int?) = viewModelScope.launch {
        typing.withLock { production.setForecast(day, product, pieces) }
    }
}

@Composable
fun ForecastScreen(day: StationDay, onSet: (Long, Int?) -> Unit, onMenu: () -> Unit) = Page {
    TitleBar("Today's", "forecast", onMenu)
    PineCard {
        Text("${day.station.title} total", style = Type.Small, color = Colors.OnPineSoft)
        RollingNumber(day.total.grouped(), Type.NumberL, color = Color.White)
    }
    GlassCard(gap = 0.dp) {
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
