package com.kyledenver.productionlab.ui.more

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.ConfirmDialog
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.Title
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MoreState(val day: StationDay, val clearedAt: Long?)

@HiltViewModel
class MoreViewModel @Inject constructor(private val production: ProductionRepository) : ViewModel() {
    val state: StateFlow<MoreState?> = combine(production.stationDay, production.clearedAt, ::MoreState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun clear(day: StationDay, then: () -> Unit) = viewModelScope.launch { production.clearDay(day); then() }
    fun undoClear(day: StationDay, then: () -> Unit) = viewModelScope.launch { production.undoClear(day); then() }
}

class MoreActions(
    val setDay: () -> Unit,
    val clearDay: () -> Unit,
    val undoClear: () -> Unit,
    val rackCheck: () -> Unit,
    val dailyLog: () -> Unit,
    val products: () -> Unit,
    val station: () -> Unit,
    val lockBackup: () -> Unit,
    val storeNotes: () -> Unit,
)

/** Everything that is not needed for every crate. */
@Composable
fun MoreScreen(state: MoreState, timedInAt: Long?, storeNotes: Boolean, actions: MoreActions) = Page {
    val day = state.day
    var clearing by rememberSaveable { mutableStateOf(false) }
    var undoing by rememberSaveable { mutableStateOf(false) }

    Title("More", "tools")
    Group("This day") {
        Item(R.drawable.ic_forecast, "Set the day", "Type the totals from the sheet", actions.setDay)
        if (day.station == Station.COATING) {
            Line()
            Item(R.drawable.ic_check, "Rack check", "Choco cake left to cook", actions.rackCheck)
        }
        if (day.active.isNotEmpty()) {
            Line()
            Item(R.drawable.ic_clear, "Clear this day", "Start over, asks you first") { clearing = true }
        }
        state.clearedAt?.let {
            Line()
            Item(R.drawable.ic_back, "Undo clear", "Bring back the day cleared at ${it.asTime()}") {
                if (day.active.isEmpty()) actions.undoClear() else undoing = true
            }
        }
    }
    Group("My work") {
        Item(R.drawable.ic_clock, "Daily log", timedInAt?.let { "At work since ${it.asTime()}" } ?: "Not timed in", actions.dailyLog)
    }
    Group("Setup") {
        Item(R.drawable.ic_crates, "Products and crates", "Add, hide, pieces per crate", actions.products)
        Line()
        Item(R.drawable.ic_today, "Change station", "Now: ${day.station.title}", actions.station)
        Line()
        Item(R.drawable.ic_lock, "Lock and backup", "Phone lock, backup file", actions.lockBackup)
        Line()
        Item(R.drawable.ic_partial, "Store notes", if (storeNotes) "On, for documentation only" else "Off", actions.storeNotes)
    }

    if (clearing) {
        ConfirmDialog(
            "Clear this day?",
            "${day.done.grouped()} pcs counted and the total of ${day.total.grouped()} pcs for ${day.station.title} will be removed.\n\n" +
                "If it was a mistake, you can undo it until the day ends.",
            "Yes, clear it", { clearing = false }, actions.clearDay,
        )
    }
    if (undoing) {
        ConfirmDialog(
            "Bring back the cleared day?",
            "It replaces what you entered since then: ${day.done.grouped()} pcs counted, total ${day.total.grouped()} pcs.",
            "Bring it back", { undoing = false }, actions.undoClear,
        )
    }
}

@Composable
private fun Group(name: String, items: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(name, Modifier.padding(start = 8.dp), style = Type.Label, color = Colors.InkSoft)
    GlassCard(gap = 0.dp, padding = 6.dp) { items() }
}

@Composable
private fun Item(@DrawableRes icon: Int, title: String, detail: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).padding(12.dp, 10.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Colors.KhakiPale), contentAlignment = Alignment.Center) {
        AppIcon(icon, null)
    }
    Column(Modifier.weight(1f)) {
        Text(title, style = Type.Label)
        Text(detail, style = Type.Small, color = Colors.InkSoft)
    }
    AppIcon(R.drawable.ic_next, null, tint = Colors.InkSoft)
}
