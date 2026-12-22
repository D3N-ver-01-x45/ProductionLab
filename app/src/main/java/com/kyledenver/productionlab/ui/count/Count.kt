package com.kyledenver.productionlab.ui.count

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieAnimatable
import com.airbnb.lottie.compose.rememberLottieComposition
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.domain.ProductDay
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.components.BigButton
import com.kyledenver.productionlab.ui.components.Chip
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductPhoto
import com.kyledenver.productionlab.ui.components.ProgressBar
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Segments
import com.kyledenver.productionlab.ui.components.TitleBar
import com.kyledenver.productionlab.ui.crates.CrateSizeSheet
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class CountViewModel @Inject constructor(
    private val production: ProductionRepository, private val catalog: CatalogRepository,
) : ViewModel() {
    val day: StateFlow<StationDay?> = production.stationDay.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun crate(day: Long, product: Long, size: Int) = viewModelScope.launch { production.addCrate(day, product, size) }
    fun loose(day: Long, product: Long, pieces: Int) = viewModelScope.launch { production.addLoose(day, product, pieces) }
    fun undo(day: Long, product: Long) = viewModelScope.launch { production.undo(day, product) }
    fun useSize(product: Long, size: Int) = viewModelScope.launch { catalog.useCrateSize(product, size) }
    fun removeSize(product: Long, size: Int) = viewModelScope.launch { catalog.removeCrateSize(product, size) }
    fun screenSize(product: Long, size: Int?) = viewModelScope.launch { catalog.setPiecesPerScreen(product, size) }
}

class CountActions(
    val crate: (ProductDay, Int) -> Unit = { _, _ -> },
    val loose: (ProductDay, Int) -> Unit = { _, _ -> },
    val undo: (ProductDay) -> Unit = {},
    val useSize: (ProductDay, Int) -> Unit = { _, _ -> },
    val removeSize: (ProductDay, Int) -> Unit = { _, _ -> },
    val screenSize: (ProductDay, Int?) -> Unit = { _, _ -> },
)

@Composable
fun CountScreen(day: StationDay, startWith: Long?, actions: CountActions, onMenu: () -> Unit, onAddProduct: () -> Unit) = Page {
    TitleBar("Count", "crates", onMenu)
    if (day.products.isEmpty()) {
        EmptyNote("No products here yet", "Add the first product for ${day.station.title}.", "Add a product", onAddProduct)
        return@Page
    }
    var selectedId by rememberSaveable { mutableStateOf(startWith) }
    val selected = day.products.firstOrNull { it.product.id == selectedId } ?: day.products.first()
    Picker(day.products, selected) { selectedId = it.product.id }
    androidx.compose.runtime.key(selected.product.id) { ProductCounter(selected, actions) }
}

@Composable
private fun Picker(products: List<ProductDay>, selected: ProductDay, onSelect: (ProductDay) -> Unit) {
    val list = rememberLazyListState(products.indexOf(selected).coerceAtLeast(1) - 1)
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(products, key = { _, it -> it.product.id }) { _, row ->
            val on = row == selected
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier.width(98.dp).height(140.dp).clip(shape).background(if (on) Colors.Choco else Color.White.copy(alpha = .9f))
                    .border(1.dp, if (on) Colors.Choco else Color.White, shape)
                    .selectable(on, role = Role.Tab) { onSelect(row) }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ProductPhoto(row.product.photo, 62.dp, round = true)
                Text(
                    row.product.name, style = Type.Small.copy(lineHeight = Type.Small.fontSize * 1.2f),
                    color = if (on) Color.White else Colors.Ink,
                    textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProductCounter(row: ProductDay, actions: CountActions) {
    val haptics = LocalHapticFeedback.current
    val product = row.product
    val progress = row.progress
    var loose by rememberSaveable { mutableStateOf("") }
    var editingSizes by rememberSaveable { mutableStateOf(false) }

    GlassCard(gap = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ProductPhoto(product.photo, 108.dp, round = true)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(product.name, style = Type.NumberM)
                RollingNumber("${progress.percent}%", Type.NumberL)
            }
        }
        ProgressBar(progress.done / progress.forecast.coerceAtLeast(1).toFloat())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RollingNumber(progress.done.grouped(), Type.NumberM)
                Text("of ${progress.forecast.grouped()} pcs", style = Type.Small, color = Colors.InkSoft)
            }
            progress.cratesLeft?.let {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RollingNumber(it.grouped(), Type.NumberM)
                    Text(if (it == 1) "crate left" else "crates left", style = Type.Small, color = Colors.InkSoft)
                }
            }
        }
    }

    val size = product.crateSize
    if (product.crateSizes.size > 1) {
        Segments(product.crateSizes, size, { "${it.grouped()} pcs" }) { actions.useSize(row, it) }
    }
    if (size != null) {
        var taps by remember { mutableIntStateOf(0) }
        BigButton("+${size.grouped()}", "Tap for each finished crate", gold = false, onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            taps++
            actions.crate(row, size)
        }) { CrateAnimation(taps) }
    } else {
        BigButton("Set crate size", "How many pieces fit in one crate?", gold = false, onClick = { editingSizes = true }) { CrateAnimation(0) }
    }

    val quick = buildList {
        if (product.station == Station.BAKING) { add("+1" to 1); add("+5" to 5) }
        product.piecesPerScreen?.let { add("+1 screen (${it.grouped()})" to it) }
    }
    if (quick.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { (label, pieces) -> Chip(label, false) { actions.loose(row, pieces) } }
        }
    }

    fun addLoose() {
        loose.toIntOrNull()?.takeIf { it > 0 }?.let { actions.loose(row, it) }
        loose = ""
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        InputField(loose, { loose = it }, Modifier.weight(1f), "Loose pieces", number = true, onDone = ::addLoose)
        PrimaryButton("Add", enabled = (loose.toIntOrNull() ?: 0) > 0, onClick = ::addLoose)
        LightButton("Undo", enabled = row.lastEntry != null) { actions.undo(row) }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            row.lastEntry?.let { "Last: +${it.pieces.grouped()}${if (it.isCrate) " (1 crate)" else " loose"}" } ?: "Nothing added yet",
            Modifier.weight(1f), style = Type.Small, color = Colors.InkSoft,
        )
        if (size != null) LightButton("Crate sizes") { editingSizes = true }
    }

    if (editingSizes) {
        CrateSizeSheet(
            product, onClose = { editingSizes = false },
            onUse = { actions.useSize(row, it) }, onRemove = { actions.removeSize(row, it) }, onScreen = { actions.screenSize(row, it) },
        )
    }
}

/** Plays once for every tap, so Kyle can see that the tap was counted. */
@Composable
private fun CrateAnimation(taps: Int) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.crate_blue))
    val player = rememberLottieAnimatable()
    LaunchedEffect(taps, composition) { if (taps > 0) player.animate(composition, initialProgress = 0f) }
    Box(Modifier.size(72.dp, 64.dp), contentAlignment = Alignment.Center) {
        LottieAnimation(composition, { player.progress }, Modifier.size(76.dp))
    }
}
