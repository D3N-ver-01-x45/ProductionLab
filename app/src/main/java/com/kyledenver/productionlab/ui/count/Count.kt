package com.kyledenver.productionlab.ui.count

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.kyledenver.productionlab.ui.components.Chip
import com.kyledenver.productionlab.ui.components.ChocoButton
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.ConfirmDialog
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.GoldButton
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.PageWithBar
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductPhoto
import com.kyledenver.productionlab.ui.components.ProgressBar
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Sheet
import com.kyledenver.productionlab.ui.components.TitleBar
import com.kyledenver.productionlab.ui.components.pressable
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.manage.CrateSizeSheet
import com.kyledenver.productionlab.ui.plural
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
    fun undo(day: StationDay) = viewModelScope.launch { production.undo(day.day, day.products.mapTo(HashSet()) { it.product.id }) }
    fun useSize(product: Long, size: Int) = viewModelScope.launch { catalog.useCrateSize(product, size) }
    fun removeSize(product: Long, size: Int) = viewModelScope.launch { catalog.removeCrateSize(product, size) }
    fun screenSize(product: Long, size: Int?) = viewModelScope.launch { catalog.setPiecesPerScreen(product, size) }
}

@HiltViewModel
class ClearDayViewModel @Inject constructor(private val production: ProductionRepository) : ViewModel() {
    val day: StateFlow<StationDay?> = production.stationDay.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun clear(day: StationDay, then: () -> Unit) = viewModelScope.launch { production.clearDay(day); then() }
}

/** Asked from the menu, because it cannot be undone. */
@Composable
fun ClearDayDialog(day: StationDay, onClose: () -> Unit, onClear: () -> Unit) = ConfirmDialog(
    "Clear this day?",
    "Today's ${day.station.title} totals, counts and copied reports are removed. This cannot be undone.\n\n" +
        "Your products, crate sizes, daily log and other days stay.",
    "Clear", onClose, onClear,
)

class CountActions(
    val crate: (ProductDay, Int) -> Unit = { _, _ -> },
    val loose: (ProductDay, Int) -> Unit = { _, _ -> },
    val undo: () -> Unit = {},
    val useSize: (ProductDay, Int) -> Unit = { _, _ -> },
    val removeSize: (ProductDay, Int) -> Unit = { _, _ -> },
    val screenSize: (ProductDay, Int?) -> Unit = { _, _ -> },
)

/** The main screen: one tap on the right adds one finished crate. */
@Composable
fun CountScreen(
    day: StationDay, actions: CountActions, onMenu: () -> Unit, onReport: () -> Unit, onSetDay: () -> Unit, onAddProduct: () -> Unit,
) {
    // Ids, not rows, so an open sheet always shows the newest numbers.
    var sizing by rememberSaveable { mutableStateOf<Long?>(null) }
    var addingLoose by rememberSaveable { mutableStateOf(false) }

    PageWithBar(bar = { LastTap(day.lastTapped, day.active.isNotEmpty(), { addingLoose = true }, actions.undo) }) {
        TitleBar(day.station.title, "today", onMenu)
        when {
            day.products.isEmpty() ->
                EmptyNote("No products here yet", "Add the first product for ${day.station.title}.", "Add a product", onAddProduct)
            day.active.isEmpty() ->
                EmptyNote("The day is not set yet", "Type one total for each flavor.", "Set the day", onSetDay)
            else -> {
                ProgressCard(day, onReport)
                GlassCard(gap = 0.dp) {
                    day.active.forEachIndexed { index, row ->
                        if (index > 0) Line()
                        CountRow(row, { size -> actions.crate(row, size) }) { sizing = row.product.id }
                    }
                }
            }
        }
    }

    day.active.firstOrNull { it.product.id == sizing }?.let { row ->
        CrateSizeSheet(
            row.product, onClose = { sizing = null },
            onUse = { actions.useSize(row, it) }, onRemove = { actions.removeSize(row, it) }, onScreen = { actions.screenSize(row, it) },
        )
    }
    if (addingLoose && day.active.isNotEmpty()) {
        LooseSheet(day.active, day.lastTapped ?: day.active.first(), { addingLoose = false }, actions.loose)
    }
}

@Composable
private fun ProgressCard(day: StationDay, onReport: () -> Unit) = ChocoCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { RollingNumber("${day.percent}%", Type.NumberXL, color = Color.White) }
        Column(horizontalAlignment = Alignment.End) {
            RollingNumber(day.done.grouped(), Type.NumberL, color = Color.White)
            Text("of ${day.total.grouped()} pcs", style = Type.Small, color = Colors.OnChocoSoft)
        }
    }
    ProgressBar(day.done / day.total.coerceAtLeast(1).toFloat(), track = Color.White.copy(alpha = .17f))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CrateAnimation(day.cratesUsed)
        Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            RollingNumber(day.cratesLeft.grouped(), Type.NumberL, color = Color.White)
            Text(if (day.cratesLeft == 1) "crate left" else "crates left", style = Type.Small, color = Colors.OnChocoSoft)
        }
        GoldButton("Report", onClick = onReport)
    }
    if (day.withoutCrateSize > 0) {
        Text("${day.withoutCrateSize.plural("flavor")} not in crates left, no crate size yet", style = Type.Small, color = Colors.Sun)
    }
}

@Composable
private fun CountRow(row: ProductDay, onCrate: (Int) -> Unit, onSizes: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val progress = row.progress
    val size = row.product.crateSize
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clickable(onClickLabel = "Change crate size", role = Role.Button, onClick = onSizes),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProductPhoto(row.product.photo, 52.dp)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(row.product.name, style = Type.Label)
                ProgressBar(progress.done / progress.forecast.coerceAtLeast(1).toFloat(), height = 7.dp, color = Colors.Wood)
                Row {
                    Text(
                        when {
                            progress.remaining == 0 -> "Done, ${progress.done.grouped()} pcs"
                            // Only loose space is left in a crate that is already open.
                            progress.cratesLeft == 0 -> "${progress.remaining.grouped()} pcs left"
                            else -> progress.cratesLeft?.plural("crate")?.plus(" left") ?: "${progress.remaining.grouped()} pcs left"
                        },
                        Modifier.weight(1f), style = Type.Small, color = Colors.InkSoft,
                    )
                    Text("${progress.percent}%", style = Type.Small, color = Colors.Ink)
                }
            }
        }
        Box(
            Modifier.pressable(true) {
                if (size == null) onSizes() else { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onCrate(size) }
            }
                .semantics { contentDescription = if (size == null) "Set crate size, ${row.product.name}" else "Add a crate of ${size.grouped()}, ${row.product.name}" }
                .clip(RoundedCornerShape(24.dp)).background(Colors.KhakiPale).size(74.dp, 52.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(size?.let { "+${it.grouped()}" } ?: "Set crate", style = if (size == null) Type.Small else Type.Heading, color = Colors.Ink, maxLines = 1)
        }
    }
}

@Composable
private fun RowScope.LastTap(last: ProductDay?, canCount: Boolean, onLoose: () -> Unit, onUndo: () -> Unit) {
    val entry = last?.lastEntry
    Column(Modifier.weight(1f)) {
        Text(
            entry?.let { "+${it.pieces.grouped()}, ${if (it.isCrate) "1 crate" else "loose"}" } ?: "Nothing counted yet",
            style = Type.Label, color = Color.White,
        )
        Text(
            last?.product?.name ?: "Tap + for each full crate",
            style = Type.Small, color = Colors.OnChocoSoft, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    ChocoButton("Loose", enabled = canCount, onClick = onLoose)
    LightButton("Undo", enabled = entry != null, onClick = onUndo)
}

/** For pieces that do not fill a crate. Starts on the flavor of the last tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LooseSheet(rows: List<ProductDay>, startWith: ProductDay, onClose: () -> Unit, onAdd: (ProductDay, Int) -> Unit) = Sheet(onClose) {
    var selectedId by rememberSaveable { mutableStateOf(startWith.product.id) }
    var pieces by rememberSaveable { mutableStateOf("") }
    val row = rows.firstOrNull { it.product.id == selectedId } ?: rows.first()
    fun add(amount: Int?) {
        if (amount != null && amount > 0) { onAdd(row, amount); onClose() }
    }

    Text("Loose pieces", style = Type.Heading)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { Chip(it.product.name, it == row) { selectedId = it.product.id } }
    }
    val quick = buildList {
        if (row.product.station == Station.BAKING) { add("+1" to 1); add("+5" to 5) }
        row.product.piecesPerScreen?.let { add("+1 screen (${it.grouped()})" to it) }
    }
    if (quick.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { (label, amount) -> LightButton(label) { add(amount) } }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        InputField(pieces, { pieces = it }, Modifier.weight(1f), "How many pieces", number = true, onDone = { add(pieces.toIntOrNull()) })
        PrimaryButton("Add", enabled = (pieces.toIntOrNull() ?: 0) > 0) { add(pieces.toIntOrNull()) }
    }
}

/** Plays once for every crate added, so Kyle can see that the tap was counted. */
@Composable
private fun CrateAnimation(crates: Int) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.crate_blue))
    val player = rememberLottieAnimatable()
    var shown by remember { mutableIntStateOf(crates) }
    LaunchedEffect(crates, composition) {
        val added = crates > shown
        shown = crates
        if (added) player.animate(composition, initialProgress = 0f)
    }
    LottieAnimation(composition, { player.progress }, Modifier.size(48.dp))
}
