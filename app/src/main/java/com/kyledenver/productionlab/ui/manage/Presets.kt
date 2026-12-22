package com.kyledenver.productionlab.ui.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.db.PresetEntity
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.plural
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PresetsState(val station: Station, val products: List<Product>, val stores: Int, val saved: List<PresetEntity>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PresetsViewModel @Inject constructor(private val catalog: CatalogRepository, settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<PresetsState?> = settings.settings.flatMapLatest { settings ->
        val station = settings.station ?: Station.COATING
        combine(catalog.products, catalog.stores, catalog.presets(station)) { products, stores, saved ->
            PresetsState(station, products.filter { it.station == station }, stores.size, saved)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun hide(product: Product, hidden: Boolean) = viewModelScope.launch { catalog.setHidden(product.id, hidden) }
    fun save(station: Station, name: String) = viewModelScope.launch { catalog.savePreset(station, name) }
    fun apply(preset: PresetEntity) = viewModelScope.launch { catalog.applyPreset(preset) }
    fun delete(preset: PresetEntity) = viewModelScope.launch { catalog.deletePreset(preset.id) }
}

@Composable
fun PresetsScreen(
    state: PresetsState, onBack: () -> Unit, onStores: () -> Unit, onHide: (Product, Boolean) -> Unit,
    onSave: (String) -> Unit, onApply: (PresetEntity) -> Unit, onDelete: (PresetEntity) -> Unit,
) = Page(bottom = 24.dp) {
    var name by rememberSaveable { mutableStateOf("") }
    BackTitle("Presets and", "products", onBack)
    ChocoCard(gap = 6.dp) {
        Text("Loads every morning", style = Type.Small, color = Colors.OnChocoSoft)
        Text(state.station.title, style = Type.NumberL, color = Color.White)
        Text("${state.products.count { !it.hidden }.plural("product")}, ${state.stores.plural("store")}", style = Type.Small, color = Colors.OnChocoSoft)
    }
    GlassCard {
        Text("Saved presets", style = Type.Heading)
        if (state.saved.isEmpty()) Text("Save which products show and their crate sizes, for example one for regular days and one for December.", style = Type.Small, color = Colors.InkSoft)
        state.saved.forEach { preset ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(preset.name, Modifier.weight(1f), style = Type.Label)
                LightButton("Delete") { onDelete(preset) }
                PrimaryButton("Use") { onApply(preset) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            InputField(name, { name = it }, Modifier.weight(1f), "Preset name")
            PrimaryButton("Save", enabled = name.isNotBlank()) { onSave(name); name = "" }
        }
    }
    GlassCard {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onStores).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Stores", style = Type.Heading)
                Text(state.stores.plural("store") + " saved", style = Type.Small, color = Colors.InkSoft)
            }
            AppIcon(R.drawable.ic_next, null)
        }
    }
    GlassCard(gap = 0.dp) {
        Text("Products at ${state.station.title}", style = Type.Heading)
        Text("Hide one when its season ends. Past days keep their numbers.", style = Type.Small, color = Colors.InkSoft)
        state.products.sortedByDescending { it.seasonal }.forEachIndexed { index, product ->
            if (index > 0) Line()
            val size = product.crateSizes.joinToString(" / ") { it.grouped() }.ifEmpty { "no crate size yet" }
            ProductRow(product.photo, product.name, ((if (product.seasonal) "Seasonal, " else "") + size).replaceFirstChar(Char::uppercase)) {
                LightButton(if (product.hidden) "Show" else "Hide") { onHide(product, !product.hidden) }
            }
        }
    }
}
