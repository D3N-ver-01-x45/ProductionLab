package com.kyledenver.productionlab.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.db.PresetEntity
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.FieldShape
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductPhoto
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.Sheet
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProductsState(val station: Station, val products: List<Product>, val saved: List<PresetEntity>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProductsViewModel @Inject constructor(private val catalog: CatalogRepository, settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<ProductsState?> = settings.settings.map { it.station }.distinctUntilChanged().flatMapLatest { station ->
        combine(catalog.products, catalog.presets(station)) { products, saved ->
            ProductsState(station, products.filter { it.station == station }, saved)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun hide(product: Product, hidden: Boolean) = viewModelScope.launch { catalog.setHidden(product.id, hidden) }
    fun useSize(product: Product, size: Int) = viewModelScope.launch { catalog.useCrateSize(product.id, size) }
    fun removeSize(product: Product, size: Int) = viewModelScope.launch { catalog.removeCrateSize(product.id, size) }
    fun screenSize(product: Product, size: Int?) = viewModelScope.launch { catalog.setPiecesPerScreen(product.id, size) }
    fun save(station: Station, name: String) = viewModelScope.launch { catalog.savePreset(station, name) }
    fun apply(preset: PresetEntity) = viewModelScope.launch { catalog.applyPreset(preset) }
    fun delete(preset: PresetEntity) = viewModelScope.launch { catalog.deletePreset(preset.id) }
}

class ProductActions(
    val hide: (Product, Boolean) -> Unit,
    val useSize: (Product, Int) -> Unit,
    val removeSize: (Product, Int) -> Unit,
    val screenSize: (Product, Int?) -> Unit,
    val savePreset: (String) -> Unit,
    val usePreset: (PresetEntity) -> Unit,
    val deletePreset: (PresetEntity) -> Unit,
)

@Composable
fun ProductsScreen(state: ProductsState, actions: ProductActions, onBack: () -> Unit, onAdd: () -> Unit) = Page {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val (hidden, shown) = state.products.sortedByDescending { it.seasonal }.partition { it.hidden }
    BackTitle("Products and", "crates", onBack)
    ChocoCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val stack by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.crates_stack))
            LottieAnimation(stack, Modifier.size(84.dp))
            Column(Modifier.weight(1f)) {
                Text("${state.station.title}, ${shown.size.plural("product")}", style = Type.Heading, color = Color.White)
                Text("Tap one to change its crate size or hide it.", style = Type.Small, color = Colors.OnChocoSoft)
            }
        }
    }
    GlassCard(gap = 0.dp) {
        shown.forEachIndexed { index, product ->
            if (index > 0) Line()
            ProductRow(
                product.photo, product.name, if (product.seasonal) "Seasonal" else null,
                Modifier.clickable(role = Role.Button) { editing = product.id },
            ) { Text(product.crateSize?.let { "${it.grouped()} pcs" } ?: "No size yet", style = Type.Small, color = Colors.InkSoft) }
        }
    }
    PrimaryButton("Add a product", Modifier.fillMaxWidth(), onClick = onAdd)
    if (hidden.isNotEmpty()) {
        GlassCard(gap = 0.dp) {
            Text("Hidden products", style = Type.Heading)
            hidden.forEachIndexed { index, product ->
                if (index > 0) Line()
                ProductRow(product.photo, product.name, null) { LightButton("Show") { actions.hide(product, false) } }
            }
        }
    }
    PresetsCard(state.saved, actions)

    state.products.firstOrNull { it.id == editing }?.let { product ->
        CrateSizeSheet(
            product, onClose = { editing = null },
            onUse = { actions.useSize(product, it) }, onRemove = { actions.removeSize(product, it) },
            onScreen = { actions.screenSize(product, it) }, onHide = { actions.hide(product, true) },
        )
    }
}

@Composable
private fun PresetsCard(saved: List<PresetEntity>, actions: ProductActions) = GlassCard {
    var name by rememberSaveable { mutableStateOf("") }
    Text("Saved setups", style = Type.Heading)
    if (saved.isEmpty()) {
        Text("Keeps which products show and their crate sizes, for example one for regular days and one for December.", style = Type.Small, color = Colors.InkSoft)
    }
    saved.forEach { preset ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(preset.name, Modifier.weight(1f), style = Type.Label)
            LightButton("Delete") { actions.deletePreset(preset) }
            PrimaryButton("Use") { actions.usePreset(preset) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        InputField(name, { name = it }, Modifier.weight(1f), "Setup name")
        PrimaryButton("Save", enabled = name.isNotBlank()) { actions.savePreset(name); name = "" }
    }
}

@Composable
fun CrateSizeSheet(
    product: Product, onClose: () -> Unit, onUse: (Int) -> Unit, onRemove: (Int) -> Unit, onScreen: (Int?) -> Unit,
    onHide: (() -> Unit)? = null,
) = Sheet(onClose) {
    var extra by rememberSaveable { mutableStateOf("") }
    var screen by rememberSaveable { mutableStateOf(product.piecesPerScreen?.toString().orEmpty()) }
    fun add() {
        extra.toIntOrNull()?.takeIf { it > 0 }?.let(onUse)
        extra = ""
    }
    Text("Pieces per crate", style = Type.Heading)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ProductPhoto(product.photo, 52.dp)
        Column {
            Text(product.name, style = Type.Label)
            Text("Save more than one size and switch any time", style = Type.Small, color = Colors.InkSoft)
        }
    }
    product.crateSizes.forEach { size ->
        val on = size == product.crateSize
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).clip(FieldShape).background(Color.White)
                    .border(1.dp, if (on) Colors.Wood else Colors.KhakiPale, FieldShape)
                    .selectable(on, role = Role.RadioButton) { onUse(size) }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${size.grouped()} pcs", Modifier.weight(1f), style = Type.Label)
                if (on) AppIcon(R.drawable.ic_check, "In use")
            }
            LightButton("Remove") { onRemove(size) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        InputField(extra, { extra = it }, Modifier.weight(1f), "Add a size", number = true, onDone = ::add)
        PrimaryButton("Add", enabled = (extra.toIntOrNull() ?: 0) > 0, onClick = ::add)
    }
    Text("Pieces per rack screen from Frying (optional)", style = Type.Small, color = Colors.InkSoft)
    InputField(
        screen, { screen = it; onScreen(it.toIntOrNull()?.takeIf { pieces -> pieces > 0 }) },
        Modifier.fillMaxWidth(), "For example 100", description = "Pieces per rack screen", number = true,
    )
    PrimaryButton("Done", Modifier.fillMaxWidth()) { add(); onClose() }
    if (onHide != null) {
        TextButton({ onHide(); onClose() }, Modifier.align(Alignment.CenterHorizontally)) { Text("Hide this product", color = Colors.InkSoft) }
    }
}
