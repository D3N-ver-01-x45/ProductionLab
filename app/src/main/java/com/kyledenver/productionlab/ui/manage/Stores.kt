package com.kyledenver.productionlab.ui.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.domain.Area
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.Store
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.Chip
import com.kyledenver.productionlab.ui.components.ConfirmDialog
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.Sheet
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StoresState(val stores: List<Store>, val areas: List<Area>, val areaProducts: List<Product>)

@HiltViewModel
class StoresViewModel @Inject constructor(private val catalog: CatalogRepository) : ViewModel() {
    val state: StateFlow<StoresState?> = combine(catalog.stores, catalog.areas, catalog.products) { stores, areas, products ->
        StoresState(stores, areas, products.filter { it.areaId != null && !it.hidden })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(id: Long?, name: String, area: String) = viewModelScope.launch { catalog.saveStore(id, name, area) }
    fun remove(store: Store) = viewModelScope.launch { catalog.removeStore(store) }
}

@Composable
fun StoresScreen(state: StoresState, onBack: () -> Unit, onSave: (Long?, String, String) -> Unit, onRemove: (Store) -> Unit) = Page(bottom = 24.dp) {
    // -1 means a new store is being added.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    BackTitle("Stores and", "areas", onBack)
    if (state.stores.isEmpty()) EmptyNote("No stores yet", "Add the stores on your forecast sheet. You only do this once.")
    else GlassCard(gap = 0.dp) {
        state.stores.forEachIndexed { index, store ->
            if (index > 0) Line()
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { editing = store.id }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(store.name, style = Type.Label)
                    Text(store.areaName ?: "No area set", style = Type.Small, color = Colors.InkSoft)
                }
                AppIcon(R.drawable.ic_next, "Edit")
            }
        }
    }
    state.areaProducts.groupBy { it.areaId }.forEach { (areaId, products) ->
        GlassCard(gap = 4.dp) {
            Text("Only for ${state.areas.firstOrNull { it.id == areaId }?.name}", style = Type.Heading)
            products.forEach { ProductRow(it.photo, it.name, it.station.title) {} }
        }
    }
    PrimaryButton("Add store", Modifier.fillMaxWidth()) { editing = -1 }

    editing?.let { id ->
        val store = state.stores.firstOrNull { it.id == id }
        key(id) { StoreSheet(store, state.areas, { editing = null }, onSave, onRemove) }
    }
}

@Composable
private fun StoreSheet(store: Store?, areas: List<Area>, onClose: () -> Unit, onSave: (Long?, String, String) -> Unit, onRemove: (Store) -> Unit) = Sheet(onClose) {
    var name by rememberSaveable { mutableStateOf(store?.name.orEmpty()) }
    var area by rememberSaveable { mutableStateOf(store?.areaName.orEmpty()) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    Text(if (store == null) "Add a store" else "Edit store", style = Type.Heading)
    InputField(name, { name = it }, Modifier.fillMaxWidth(), "Store name", last = false)
    InputField(area, { area = it }, Modifier.fillMaxWidth(), "Area (optional)")
    if (areas.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            areas.forEach { Chip(it.name, it.name == area) { area = if (it.name == area) "" else it.name } }
        }
    }
    val save = { if (name.isNotBlank()) onSave(store?.id, name, area) }
    PrimaryButton("Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { save(); onClose() }
    if (store == null) {
        LightButton("Save and add another", Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { save(); name = "" }
    } else {
        TextButton({ confirm = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Remove store", color = Colors.InkSoft) }
    }
    if (confirm && store != null) {
        ConfirmDialog("Remove ${store.name}?", "Its orders for today are taken out of the total.", "Remove", { confirm = false }) { onRemove(store); onClose() }
    }
}
