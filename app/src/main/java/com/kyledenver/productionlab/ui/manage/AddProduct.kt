package com.kyledenver.productionlab.ui.manage

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.data.NewProduct
import com.kyledenver.productionlab.data.PhotoStore
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.Chip
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.Segments
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AddProductViewModel @Inject constructor(
    private val catalog: CatalogRepository, private val photos: PhotoStore, settings: SettingsRepository,
) : ViewModel() {
    val station: StateFlow<Station?> = settings.settings.map { it.station ?: Station.COATING }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(form: ProductForm, then: () -> Unit) = viewModelScope.launch {
        catalog.addProduct(
            NewProduct(
                name = form.name, stations = form.stations, photo = form.photo?.let { photos.import(it) },
                seasonal = form.seasonal, crateSize = form.crateSize,
                areaId = form.area.trim().ifEmpty { null }?.let { catalog.findOrAddArea(it) },
            ),
        )
        then()
    }
}

data class ProductForm(
    val name: String, val stations: Set<Station>, val photo: Uri?, val seasonal: Boolean, val crateSize: Int?, val area: String,
)

@Composable
fun AddProductScreen(station: Station, onBack: () -> Unit, onSave: (ProductForm) -> Unit) = Page(bottom = 24.dp) {
    var name by rememberSaveable { mutableStateOf("") }
    var stations by rememberSaveable { mutableStateOf(listOf(station)) }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    var more by rememberSaveable { mutableStateOf(false) }
    var seasonal by rememberSaveable { mutableStateOf(false) }
    var size by rememberSaveable { mutableStateOf("") }
    var area by rememberSaveable { mutableStateOf("") }
    var saving by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { if (it != null) photo = it }

    BackTitle("Add a", "product", onBack)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.size(102.dp).clip(shape).background(Color.White).border(1.dp, Colors.MintDeep, shape)
                .clickable(role = Role.Button) { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            AppIcon(if (photo == null) R.drawable.ic_camera else R.drawable.ic_check, null)
            Text(if (photo == null) "Add photo" else "Photo added", style = Type.Small, color = Colors.InkSoft)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Name", style = Type.Small, color = Colors.InkSoft)
            InputField(name, { name = it }, Modifier.fillMaxWidth(), "Christmas special", description = "Product name")
        }
    }
    GlassCard {
        Text("Stations that handle it", style = Type.Heading)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Station.entries.forEach { option ->
                Chip(option.title, option in stations) { stations = if (option in stations) stations - option else stations + option }
            }
        }
    }
    GlassCard {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { more = !more }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("More options", style = Type.Heading)
                Text("Season, crate size, area", style = Type.Small, color = Colors.InkSoft)
            }
            AppIcon(R.drawable.ic_down, if (more) "Close" else "Open")
        }
        if (more) {
            Segments(listOf(false, true), seasonal, { if (it) "Seasonal" else "Regular" }) { seasonal = it }
            if (seasonal) Text("Hide it when the season ends, under Presets. Past days keep their numbers.", style = Type.Small, color = Colors.InkSoft)
            Text("Pieces per crate", style = Type.Small, color = Colors.InkSoft)
            InputField(size, { size = it }, Modifier.fillMaxWidth(), "Set later", description = "Pieces per crate", number = true)
            Text("Only for area", style = Type.Small, color = Colors.InkSoft)
            InputField(area, { area = it }, Modifier.fillMaxWidth(), "All areas", description = "Only for area")
        }
    }
    PrimaryButton("Save product", Modifier.fillMaxWidth(), enabled = name.isNotBlank() && stations.isNotEmpty() && !saving) {
        saving = true
        onSave(ProductForm(name, stations.toSet(), photo, seasonal, size.toIntOrNull()?.takeIf { it > 0 }, area))
    }
}
