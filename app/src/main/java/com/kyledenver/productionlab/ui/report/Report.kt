package com.kyledenver.productionlab.ui.report

import android.content.ClipData
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyledenver.productionlab.data.ProductionRepository
import com.kyledenver.productionlab.data.Workday
import com.kyledenver.productionlab.domain.Partial
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.asDate
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.ProductRow
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.Title
import com.kyledenver.productionlab.ui.grouped
import com.kyledenver.productionlab.ui.plural
import com.kyledenver.productionlab.ui.reportText
import com.kyledenver.productionlab.ui.theme.Colors
import com.kyledenver.productionlab.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReportState(val day: StationDay, val now: Long, val lastCopied: Partial?)

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val production: ProductionRepository, workday: Workday, private val clock: Clock,
) : ViewModel() {
    val state: StateFlow<ReportState?> =
        combine(production.stationDay, workday.now, production.partials) { day, now, saved ->
            ReportState(day, now, saved.maxByOrNull { it.savedAt })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The text to send. It is also kept, so the app remembers what the manager was told and when. */
    fun copy(day: StationDay): String {
        val text = reportText(day, clock.millis())
        viewModelScope.launch { production.savePartial(day, text) }
        return text
    }
}

@Composable
fun ReportScreen(state: ReportState, onCopy: () -> String, onSetDay: () -> Unit) = Page {
    val day = state.day
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2_500); copied = false } }

    Title("Progress", "report")
    if (day.active.isEmpty()) {
        EmptyNote("Nothing to report yet", "Type one total for each flavor.", "Set the day", onSetDay)
        return@Page
    }
    ChocoCard {
        Text("${day.station.title}, ${state.now.asDate()}, ${state.now.asTime()}", style = Type.Small, color = Colors.OnChocoSoft)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RollingNumber("${day.percent}%", Type.NumberXL, color = Color.White) }
            Column(horizontalAlignment = Alignment.End) {
                RollingNumber(day.done.grouped(), Type.NumberL, color = Color.White)
                Text("of ${day.total.grouped()} pcs", style = Type.Small, color = Colors.OnChocoSoft)
            }
        }
        Text("${day.cratesLeft.plural("crate")} left, ${day.cratesUsed.grouped()} used", style = Type.Label, color = Color.White)
        if (day.withoutCrateSize > 0) {
            Text("${day.withoutCrateSize.plural("flavor")} not in crates left, no crate size yet", style = Type.Small, color = Colors.Sun)
        }
    }
    GlassCard(gap = 0.dp) {
        day.active.forEachIndexed { index, row ->
            if (index > 0) Line()
            ProductRow(row.product.photo, row.product.name, "${row.progress.done.grouped()} of ${row.progress.forecast.grouped()} pcs") {
                Text("${row.progress.percent}%", style = Type.NumberM)
            }
        }
    }
    PrimaryButton(if (copied) "Copied" else "Copy for the manager", Modifier.fillMaxWidth()) {
        val text = onCopy()
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText("Progress report", text).toClipEntry()); copied = true }
    }
    Text(
        state.lastCopied?.let { "Last copied ${it.savedAt.asTime()}, ${it.percent}%" } ?: "Paste it in Messenger or a text message",
        Modifier.fillMaxWidth(), style = Type.Small, color = Colors.InkSoft, textAlign = TextAlign.Center,
    )
}
