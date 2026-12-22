package com.kyledenver.productionlab.ui.station

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.CardShape
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.HeroShape
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.ProductPhoto
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StationsState(val stations: List<StationDay>, val current: Station)

@HiltViewModel
class StationsViewModel @Inject constructor(production: ProductionRepository, private val settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<StationsState?> = combine(production.allStations, settings.settings) { all, settings ->
        StationsState(all, settings.station)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun choose(station: Station, then: () -> Unit) = viewModelScope.launch { settings.setStation(station); then() }
}

@Composable
fun StationsScreen(state: StationsState, onBack: () -> Unit, onChoose: (Station) -> Unit) = Page {
    BackTitle("Change", "station", onBack)
    state.stations.forEach { day ->
        val on = day.station == state.current
        val ink = if (on) Color.White else Colors.Ink
        val soft = if (on) Colors.OnChocoSoft else Colors.InkSoft
        val click = Modifier.clip(if (on) HeroShape else CardShape).clickable(role = Role.Button) { onChoose(day.station) }
        val row = @Composable {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                ProductPhoto(day.products.firstOrNull { "Smidgets Choco Butternut" == it.product.name }?.product?.photo ?: day.products.firstOrNull()?.product?.photo, 52.dp)
                Column(Modifier.weight(1f)) {
                    Text(day.station.title, style = Type.Heading, color = ink)
                    Text(day.station.detail, style = Type.Small, color = soft)
                }
                if (day.total > 0) Text("${day.percent}%", style = Type.NumberM, color = ink)
                else Text("Not started", style = Type.Small, color = soft)
            }
        }
        if (on) ChocoCard(click) { row() } else GlassCard(click) { row() }
    }
    Text("Dispatching counts by store instead of by donut, so it comes in a later version.", style = Type.Small, color = Colors.InkSoft)
}
