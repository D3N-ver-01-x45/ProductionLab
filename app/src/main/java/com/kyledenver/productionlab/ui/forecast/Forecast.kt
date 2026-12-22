package com.kyledenver.productionlab.ui.forecast

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import com.kyledenver.productionlab.domain.ProductDay
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.domain.Store
import com.kyledenver.productionlab.ui.components.Chip
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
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
    fun set(day: Long, product: Long, store: Long, pieces: Int?) = viewModelScope.launch {
        typing.withLock { production.setForecast(day, product, store, pieces) }
    }
}

@Composable
fun ForecastScreen(day: StationDay, onSet: (Long, Long, Int?) -> Unit, onMenu: () -> Unit, onStores: () -> Unit) = Page {
    var storeId by rememberSaveable { mutableStateOf(day.stores.firstOrNull()?.id.takeIf { day.total == 0 }) }
    val store = day.stores.firstOrNull { it.id == storeId }

    TitleBar("Today's", "forecast", onMenu)
    PineCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("${day.station.title} total", style = Type.Small, color = Colors.OnPineSoft)
                RollingNumber(day.total.grouped(), Type.NumberL, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(store?.name ?: "Stores", style = Type.Small, color = Colors.OnPineSoft)
                val value = if (store == null) day.stores.size else day.products.sumOf { it.byStore[store.id] ?: 0 }
                RollingNumber(value.grouped(), Type.NumberL, color = Color.White)
            }
        }
    }
    if (day.stores.isEmpty()) {
        EmptyNote("Add your stores first", "Type each store name once. After that, only the pieces change every day.", "Add stores", onStores)
        return@Page
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Total", store == null) { storeId = null }
        day.stores.forEach { Chip(it.name, it.id == storeId) { storeId = it.id } }
        Chip("+ Store", false, onClick = onStores)
    }
    if (store == null) Totals(day) else key(store.id, day.day) { StoreForecast(day, store, onSet) }
}

@Composable
private fun Totals(day: StationDay) = GlassCard(gap = 0.dp) {
    day.products.forEachIndexed { index, row ->
        if (index > 0) Line()
        val parts = day.stores.mapNotNull { row.byStore[it.id] }
        ProductRow(row.product.photo, row.product.name, if (parts.isEmpty()) "No orders" else parts.joinToString(" + ") { it.grouped() }) {
            RollingNumber(row.progress.forecast.grouped(), Type.NumberM)
        }
    }
}

@Composable
private fun StoreForecast(day: StationDay, store: Store, onSet: (Long, Long, Int?) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val belongs = { row: ProductDay -> row.product.areaId == null || row.product.areaId == store.areaId || store.id in row.byStore }
    val rows = day.products.filter { showAll || belongs(it) }
    GlassCard(gap = 0.dp) {
        rows.forEachIndexed { index, row ->
            if (index > 0) Line()
            ProductRow(row.product.photo, row.product.name, "${row.progress.forecast.grouped()} all stores") {
                key(row.product.id) {
                    // The field keeps its own text so the cursor never jumps while the total updates.
                    var text by rememberSaveable { mutableStateOf(row.byStore[store.id]?.toString().orEmpty()) }
                    InputField(
                        text, { text = it; onSet(row.product.id, store.id, it.toIntOrNull()) }, Modifier.width(96.dp),
                        hint = "0", description = "${row.product.name}, pieces for ${store.name}",
                        number = true, align = TextAlign.End, last = index == rows.lastIndex,
                    )
                }
            }
        }
    }
    if (rows.size < day.products.size) {
        LightButton("Show products for other areas", Modifier.fillMaxWidth()) { showAll = true }
    }
}
