package com.kyledenver.productionlab.ui.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.CatalogRepository
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.Workday
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.Store
import com.kyledenver.productionlab.ui.asDate
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.ConfirmDialog
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InputField
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.Sheet
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.plural
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class StoreNotesState(
    val on: Boolean, val day: Long, val isToday: Boolean,
    val stores: List<Store>, val products: List<Product>,
    /** Pieces by store id, then by product id. */
    val notes: Map<Long, Map<Long, Int>>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StoreNotesViewModel @Inject constructor(
    private val catalog: CatalogRepository, private val production: ProductionRepository,
    private val settings: SettingsRepository, workday: Workday,
) : ViewModel() {
    private val daysBack = MutableStateFlow(0L)
    private val shownDay = combine(workday.day, daysBack) { today, back -> today - back }.distinctUntilChanged()
    private val typing = Mutex()

    val state: StateFlow<StoreNotesState?> = combine(
        settings.settings, catalog.stores, catalog.products, daysBack,
        shownDay.flatMapLatest { day -> production.storeNotes(day).map { day to it } },
    ) { settings, stores, products, back, (day, rows) ->
        val notes = rows.groupBy { it.storeId }.mapValues { (_, list) -> list.associate { it.productId to it.pieces } }
        val used = rows.mapTo(HashSet()) { it.productId }
        StoreNotesState(
            settings.storeNotes, day, back == 0L, stores,
            products.filter { it.station == settings.station && (!it.hidden || it.id in used) }, notes,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun turn(on: Boolean) = viewModelScope.launch { settings.setStoreNotes(on) }
    fun move(days: Long) { daysBack.update { (it - days).coerceAtLeast(0) } }
    fun note(day: Long, product: Long, store: Long, pieces: Int?) = viewModelScope.launch {
        typing.withLock { production.setStoreNote(day, product, store, pieces) }
    }
    fun save(store: Store?, name: String) = viewModelScope.launch { catalog.saveStore(store?.id, name, store?.areaName.orEmpty()) }
    fun remove(store: Store) = viewModelScope.launch { catalog.removeStore(store) }
}

class StoreNoteActions(
    val turn: (Boolean) -> Unit,
    /** Days forward, or back when negative. */
    val move: (Long) -> Unit,
    val note: (productId: Long, storeId: Long, pieces: Int?) -> Unit,
    val save: (Store?, String) -> Unit,
    val remove: (Store) -> Unit,
)

/** Off by default. What each store ordered, for Kyle's own records: nothing in the day depends on it. */
@Composable
fun StoreNotesScreen(state: StoreNotesState, actions: StoreNoteActions, onBack: () -> Unit) = Page {
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    BackTitle("Store", "notes", onBack)
    GlassCard {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Keep store notes", style = Type.Heading)
                Text("For documentation only. They never change your totals, percent or report.", style = Type.Small, color = Colors.InkSoft)
            }
            Switch(
                state.on, actions.turn, Modifier.semantics { contentDescription = "Keep store notes" },
                colors = SwitchDefaults.colors(checkedTrackColor = Colors.Wood),
            )
        }
    }
    if (!state.on) return@Page

    GlassCard(gap = 0.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DayArrow(R.drawable.ic_back, "Day before", true) { actions.move(-1) }
            Text(
                if (state.isToday) "Today" else LocalDate.ofEpochDay(state.day).asDate(),
                Modifier.weight(1f), style = Type.Heading, textAlign = TextAlign.Center,
            )
            DayArrow(R.drawable.ic_next, "Day after", !state.isToday) { actions.move(1) }
        }
        state.stores.forEach { store ->
            Line()
            val notes = state.notes[store.id].orEmpty()
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { open = store.id }.heightIn(min = 56.dp).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(store.name, style = Type.Label)
                    Text(
                        if (notes.isEmpty()) "No numbers" else "${notes.size.plural("flavor")}, ${notes.values.sum().grouped()} pcs",
                        style = Type.Small, color = Colors.InkSoft,
                    )
                }
                AppIcon(R.drawable.ic_next, null)
            }
        }
        if (state.stores.isEmpty()) Text("No stores yet.", style = Type.Small, color = Colors.InkSoft)
    }
    PrimaryButton("Add a store", Modifier.fillMaxWidth()) { adding = true }

    if (adding) NameSheet(null, { adding = false }, actions)
    state.stores.firstOrNull { it.id == open }?.let { store -> NotesSheet(store, state, { open = null }, actions) }
}

@Composable
private fun DayArrow(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { AppIcon(icon, label, tint = if (enabled) Colors.Ink else Colors.Ink.copy(alpha = .25f)) }

@Composable
private fun NotesSheet(store: Store, state: StoreNotesState, onClose: () -> Unit, actions: StoreNoteActions) = Sheet(onClose) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    Text(store.name, style = Type.Heading)
    Column {
        state.products.forEachIndexed { index, product ->
            if (index > 0) Line()
            ProductRow(product.photo, product.name, null) {
                var text by rememberSaveable { mutableStateOf(state.notes[store.id]?.get(product.id)?.toString().orEmpty()) }
                InputField(
                    text, { text = it; actions.note(product.id, store.id, it.toIntOrNull()) }, Modifier.width(96.dp),
                    hint = "0", description = "${product.name}, note",
                    number = true, align = TextAlign.End, last = index == state.products.lastIndex,
                )
            }
        }
    }
    PrimaryButton("Done", Modifier.fillMaxWidth(), onClick = onClose)
    TextButton({ renaming = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Rename or remove store", color = Colors.InkSoft) }
    if (renaming) NameSheet(store, { renaming = false }, actions)
}

@Composable
private fun NameSheet(store: Store?, onClose: () -> Unit, actions: StoreNoteActions) = Sheet(onClose) {
    var name by rememberSaveable { mutableStateOf(store?.name.orEmpty()) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    Text(if (store == null) "Add a store" else "Rename store", style = Type.Heading)
    InputField(name, { name = it }, Modifier.fillMaxWidth(), "Store name")
    PrimaryButton("Save", Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { actions.save(store, name); onClose() }
    if (store != null) {
        TextButton({ confirm = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Remove store", color = Colors.InkSoft) }
        if (confirm) {
            ConfirmDialog("Remove ${store.name}?", "It leaves this list. Your totals stay the same.", "Remove", { confirm = false }) {
                actions.remove(store); onClose()
            }
        }
    }
}
