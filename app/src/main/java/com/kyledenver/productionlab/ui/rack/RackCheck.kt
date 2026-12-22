package com.kyledenver.productionlab.ui.rack

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.RackStatus
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.ConfirmDialog
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.PageWithBar
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Segments
import com.kyledenver.productionlab.ui.components.Sheet
import com.kyledenver.productionlab.ui.components.pressable
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.plural
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RackState(val coating: StationDay, val racks: Map<Cake, RackStatus>)

@HiltViewModel
class RackViewModel @Inject constructor(
    private val production: ProductionRepository, private val catalog: CatalogRepository,
) : ViewModel() {
    val state: StateFlow<RackState?> = combine(production.allStations, production.racks) { all, racks ->
        RackState(all.first { it.station == Station.COATING }, racks)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(day: Long, cake: Cake, good: Int) = viewModelScope.launch { production.addScreen(day, cake, good) }
    fun undo(cake: Cake) = viewModelScope.launch { production.undoScreen(cake) }
    fun startOver(cake: Cake) = viewModelScope.launch { production.newRackCheck(cake) }
    fun setCake(product: Long, cake: Cake) = viewModelScope.launch { catalog.setCake(product, cake) }
}

class RackActions(
    val add: (Cake, Int) -> Unit = { _, _ -> },
    val undo: (Cake) -> Unit = {},
    val startOver: (Cake) -> Unit = {},
    val setCake: (Product, Cake) -> Unit = { _, _ -> },
)

/** One tap per frying screen, because the good pieces on a screen are never the same twice. */
@Composable
fun RackCheckScreen(state: RackState, actions: RackActions, onBack: () -> Unit) {
    // Opens on the size that still has work.
    var cake by rememberSaveable { mutableStateOf(Cake.counted.firstOrNull { state.racks.getValue(it).leftToCoat > 0 } ?: Cake.REGULAR) }
    val rack = state.racks.getValue(cake)
    val add = { good: Int -> actions.add(cake, good) }
    var other by rememberSaveable { mutableStateOf(false) }
    var restarting by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }

    PageWithBar(
        bar = {
            Column(Modifier.weight(1f)) {
                Text(
                    if (rack.screens.isEmpty()) "No screens yet" else "${rack.screens.size.plural("screen")}, last ${rack.screens.last()}",
                    style = Type.Label, color = Color.White,
                )
                Text(
                    rack.perScreen?.let { "About $it good pcs each" } ?: "Start at the top of the rack",
                    style = Type.Small, color = Colors.OnChocoSoft,
                )
            }
            LightButton("Undo", enabled = rack.screens.isNotEmpty(), onClick = { actions.undo(cake) })
        },
    ) {
        BackTitle("Rack", "check", onBack)
        Segments(Cake.counted, cake, { it.title }) { cake = it }
        ResultCard(cake, rack)
        GlassCard {
            Text("Good pieces on screen ${rack.screens.size + 1}", style = Type.Heading)
            Text("Leave out the rejects. One tap for each screen.", style = Type.Small, color = Colors.InkSoft)
            Key(cake.fullScreen, Modifier.fillMaxWidth(), big = true, add)
            cake.quick.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { Key(it, Modifier.weight(1f), big = false, add) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LightButton("Other number", Modifier.weight(1f)) { other = true }
                LightButton("New check", Modifier.weight(1f), enabled = rack.screens.isNotEmpty()) { restarting = true }
            }
        }
        val chosen = state.coating.products.count { it.product.cake == cake }
        TextButton({ choosing = true }, Modifier.align(Alignment.CenterHorizontally)) {
            Text("${cake.title} flavors: $chosen chosen", color = Colors.InkSoft)
        }
    }

    if (other) OtherSheet({ other = false }, add)
    if (restarting) {
        ConfirmDialog(
            "Start a new check?", "The ${rack.screens.size.plural("screen")} of ${cake.title.lowercase()} you counted will be removed. This cannot be undone.",
            "Start new", { restarting = false }, { actions.startOver(cake) },
        )
    }
    if (choosing) FlavorSheet(state.coating, cake, actions.setCake) { choosing = false }
}

@Composable
private fun ResultCard(cake: Cake, rack: RackStatus) = ChocoCard {
    Text("Tell the Fryer", style = Type.Small, color = Colors.OnChocoSoft)
    val fry = rack.screensToFry
    when {
        rack.toCook == null -> Text("Count your finished crates first. Then tap each screen on the rack.", style = Type.Heading, color = Color.White)
        fry == null -> Text("No good pieces counted yet", style = Type.Heading, color = Color.White)
        else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RollingNumber(fry.grouped(), Type.NumberXL, color = Color.White)
            Text((if (fry == 1) "more screen\nof " else "more screens\nof ") + cake.title.lowercase(), style = Type.Heading, color = Color.White)
        }
    }
    Line(Color.White.copy(alpha = .17f))
    Row(verticalAlignment = Alignment.Bottom) {
        Part("Left to coat", rack.leftToCoat.grouped(), Modifier.weight(1f))
        Part("Good on rack", if (rack.toCook == null) "?" else rack.goodOnRack.grouped(), Modifier.weight(1f))
        Part("Still to cook", rack.toCook?.grouped() ?: "?", Modifier.weight(1f))
    }
}

@Composable
private fun Part(label: String, value: String, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, style = Type.Small, color = Colors.OnChocoSoft)
    Text(value, style = Type.NumberM, color = Color.White)
}

@Composable
private fun Key(pieces: Int, modifier: Modifier, big: Boolean, onTap: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.pressable(true) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onTap(pieces) }
            .semantics { contentDescription = "$pieces good pieces" }
            .clip(shape).background(if (big) Colors.Khaki else Colors.KhakiPale).heightIn(min = if (big) 72.dp else 54.dp),
        contentAlignment = Alignment.Center,
    ) { Text("$pieces", style = if (big) Type.NumberL else Type.NumberM) }
}

@Composable
private fun OtherSheet(onClose: () -> Unit, onAdd: (Int) -> Unit) = Sheet(onClose) {
    var text by rememberSaveable { mutableStateOf("") }
    // 0 is allowed: a screen can be all rejects, and it still belongs in the average.
    val good = text.toIntOrNull()?.takeIf { it in 0..999 }
    fun add() { if (good != null) { onAdd(good); onClose() } }
    Text("Good pieces on this screen", style = Type.Heading)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        InputField(text, { text = it }, Modifier.weight(1f), "How many good pieces", number = true, onDone = ::add)
        PrimaryButton("Add", enabled = good != null, onClick = ::add)
    }
}

@Composable
private fun FlavorSheet(day: StationDay, cake: Cake, onChange: (Product, Cake) -> Unit, onClose: () -> Unit) = Sheet(onClose) {
    Text("Which flavors use ${cake.title.lowercase()}?", style = Type.Heading)
    Text("Rack check adds up what is left to coat for these flavors.", style = Type.Small, color = Colors.InkSoft)
    Column {
        day.products.forEachIndexed { index, row ->
            val product = row.product
            val on = product.cake == cake
            fun turn(value: Boolean) = onChange(product, if (value) cake else Cake.NONE)
            if (index > 0) Line()
            ProductRow(product.photo, product.name, detail = null, Modifier.clickable(role = Role.Switch) { turn(!on) }) {
                Switch(
                    on, ::turn, Modifier.semantics { contentDescription = "${product.name} uses ${cake.title.lowercase()}" },
                    colors = SwitchDefaults.colors(checkedTrackColor = Colors.Wood),
                )
            }
        }
    }
    PrimaryButton("Done", Modifier.fillMaxWidth(), onClick = onClose)
}
