package com.kyledenver.productionlab.ui.log

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.kyledenver.productionlab.data.AppSettings
import com.kyledenver.productionlab.data.SettingsRepository
import com.kyledenver.productionlab.data.ShiftRepository
import com.kyledenver.productionlab.data.Workday
import com.kyledenver.productionlab.domain.Shift
import com.kyledenver.productionlab.ui.asDate
import com.kyledenver.productionlab.ui.asHours
import com.kyledenver.productionlab.ui.asMonth
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.at
import com.kyledenver.productionlab.ui.components.AppIcon
import com.kyledenver.productionlab.ui.components.BackTitle
import com.kyledenver.productionlab.ui.components.BigButton
import com.kyledenver.productionlab.ui.components.Chip
import com.kyledenver.productionlab.ui.components.ConfirmDialog
import com.kyledenver.productionlab.ui.components.EmptyNote
import com.kyledenver.productionlab.ui.components.GlassCard
import com.kyledenver.productionlab.ui.components.InfoRow
import com.kyledenver.productionlab.ui.components.LightButton
import com.kyledenver.productionlab.ui.components.Line
import com.kyledenver.productionlab.ui.components.NumberDialog
import com.kyledenver.productionlab.ui.components.Page
import com.kyledenver.productionlab.ui.components.Pill
import com.kyledenver.productionlab.ui.components.ChocoCard
import com.kyledenver.productionlab.ui.components.PrimaryButton
import com.kyledenver.productionlab.ui.components.RollingNumber
import com.kyledenver.productionlab.ui.components.TapField
import com.kyledenver.productionlab.ui.components.TimeDialog
import com.kyledenver.productionlab.ui.components.Title
import com.kyledenver.productionlab.ui.minuteOfDay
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

data class LogState(val shifts: List<Shift>, val now: Long, val settings: AppSettings) {
    val open: Shift? get() = shifts.firstOrNull { it.timeOut == null }
    val lastDone: Shift? get() = shifts.firstOrNull { it.timeOut != null }
}

@HiltViewModel
class LogViewModel @Inject constructor(
    private val shifts: ShiftRepository, private val settings: SettingsRepository, workday: Workday,
) : ViewModel() {
    val state: StateFlow<LogState?> = combine(shifts.shifts, workday.now, settings.settings, ::LogState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun timeIn(at: Long? = null, then: () -> Unit = {}) = viewModelScope.launch {
        if (at == null) shifts.timeIn() else shifts.timeIn(at)
        then()
    }
    fun timeOut(then: (Long) -> Unit) = viewModelScope.launch { shifts.timeOut()?.let(then) }
    fun save(shift: Shift, then: () -> Unit) = viewModelScope.launch { shifts.save(shift); then() }
    fun delete(id: Long, then: () -> Unit) = viewModelScope.launch { shifts.delete(id); then() }
    fun normal(hours: Int) = viewModelScope.launch { settings.setNormalMinutes(hours * 60) }
    fun rest(minutes: Int) = viewModelScope.launch { settings.setBreakMinutes(minutes) }
}

/** Same day as [this], at another time of day. */
internal fun Long.withMinute(minute: Int): Long =
    at().toLocalDate().atTime(minute / 60, minute % 60).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

internal const val DAY = 24 * 60 * 60_000L

/** A time picked for "earlier" that lies ahead of now must mean yesterday, as after a night shift. */
internal fun earlierTime(now: Long, minute: Int): Long = now.withMinute(minute).let { if (it > now) it - DAY else it }

/** The first moment after time in when the clock shows [minute]. */
internal fun timeOutAt(timeIn: Long, minute: Int): Long = timeIn.withMinute(minute).let { if (it <= timeIn) it + DAY else it }

@Composable
fun TimeInCard(now: Long, onTimeIn: (Long?) -> Unit) {
    var pick by rememberSaveable { mutableStateOf(false) }
    ChocoCard {
        Text("Not timed in yet", style = Type.Heading, color = Color.White)
        RollingNumber(now.asTime(), Type.NumberXL, color = Color.White)
        BigButton("Time in", "Saves the time now", gold = true, onClick = { onTimeIn(null) }) {
            AppIcon(R.drawable.ic_clock, null, Modifier.size(34.dp), tint = Colors.Choco)
        }
        Text(
            "Forgot earlier? Change the time",
            Modifier.fillMaxWidth().clickable(role = Role.Button) { pick = true }.heightIn(min = 44.dp).padding(vertical = 12.dp),
            style = Type.Small, color = Colors.OnChocoSoft,
        )
    }
    if (pick) TimeDialog("When did you start?", now.minuteOfDay(), { pick = false }) { onTimeIn(earlierTime(now, it)) }
}

/** Offered once when the app opens on a day without a time in. */
@Composable
fun StartShiftScreen(state: LogState, onTimeIn: (Long?) -> Unit, onNotNow: () -> Unit) = Page(bottom = 24.dp) {
    Pill(state.now.asDate())
    Title("Start your", "shift")
    TimeInCard(state.now, onTimeIn)
    LightButton("Not now", Modifier.fillMaxWidth(), onClick = onNotNow)
    state.lastDone?.let { LastShift(it) }
}

@Composable
private fun LastShift(shift: Shift) = GlassCard {
    Text("Last shift", style = Type.Heading)
    InfoRow(shift.timeIn.asDate(), shift.worked?.workedMinutes?.asHours().orEmpty())
    Text(shift.span() + overtimeNote(shift), style = Type.Small, color = Colors.InkSoft)
}

private fun Shift.span() = "${timeIn.asTime()} to ${timeOut?.asTime() ?: "now"}"

private fun overtimeNote(shift: Shift) = if (shift.overtimeMinutes > 0) ", OT ${shift.overtimeMinutes.asHours()}" else ""

@Composable
fun DailyLogScreen(
    state: LogState, onBack: () -> Unit, onTimeIn: (Long?) -> Unit, onTimeOut: () -> Unit, onLog: () -> Unit,
    onNormal: (Int) -> Unit, onRest: (Int) -> Unit,
) = Page(bottom = 24.dp) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val open = state.open
    if (open == null) {
        BackTitle("Daily", "log", onBack)
        TimeInCard(state.now, onTimeIn)
    } else {
        BackTitle("You are", "at work", onBack)
        ChocoCard {
            InfoRow("Timed in ${open.timeIn.asDate()}", open.timeIn.asTime(), onChoco = true)
            RollingNumber(((state.now - open.timeIn) / 60_000).toInt().coerceAtLeast(0).asHours(), Type.NumberXL, color = Color.White)
            Text("since time in, now ${state.now.asTime()}", style = Type.Small, color = Colors.OnChocoSoft)
            BigButton("Time out", "Saves the time now", gold = true, onClick = onTimeOut) {
                AppIcon(R.drawable.ic_clock, null, Modifier.size(34.dp), tint = Colors.Choco)
            }
        }
    }
    LightButton("See my log", Modifier.fillMaxWidth(), onClick = onLog)
    GlassCard {
        Text("Usual day", style = Type.Heading)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TapField("Normal hours", "${state.settings.normalMinutes / 60}h", Modifier.weight(1f)) { editing = "normal" }
            TapField("Meal break", "${state.settings.breakMinutes} min", Modifier.weight(1f)) { editing = "break" }
        }
        Text("Used for each new time in. Change it once your store tells you.", style = Type.Small, color = Colors.InkSoft)
    }
    when (editing) {
        "normal" -> NumberDialog("Normal hours a day", "Hours", state.settings.normalMinutes / 60, onClose = { editing = null }) { onNormal(it.coerceAtMost(24)) }
        "break" -> NumberDialog("Meal break in minutes", "Minutes", state.settings.breakMinutes, min = 0, onClose = { editing = null }) { onRest(it.coerceAtMost(600)) }
    }
}

@Composable
fun ShiftScreen(shift: Shift, onBack: () -> Unit, onSave: (Shift) -> Unit, onDelete: () -> Unit) = Page(bottom = 24.dp) {
    var timeIn by rememberSaveable { mutableStateOf(shift.timeIn) }
    var timeOut by rememberSaveable { mutableStateOf(shift.timeOut) }
    var rest by rememberSaveable { mutableStateOf(shift.breakMinutes) }
    var overtime by rememberSaveable { mutableStateOf(shift.overtime) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val edited = shift.copy(timeIn = timeIn, timeOut = timeOut, breakMinutes = rest, overtime = overtime)
    val worked = edited.worked

    BackTitle(if (timeOut == null) "Shift" else "Shift", if (timeOut == null) "open" else "done", onBack)
    Pill(timeIn.asDate())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TapField("Time in", timeIn.asTime(), Modifier.weight(1f)) { editing = "in" }
        TapField("Time out", timeOut?.asTime() ?: "Not yet", Modifier.weight(1f)) { editing = "out" }
        TapField("Break", "$rest min", Modifier.weight(.85f)) { editing = "break" }
    }
    if (worked != null) {
        ChocoCard {
            Text("Hours worked", style = Type.Heading, color = Color.White)
            RollingNumber(worked.workedMinutes.asHours(), Type.NumberXL, color = Color.White)
            InfoRow("Normal", (worked.workedMinutes - worked.extraMinutes).asHours(), onChoco = true)
            InfoRow("Past normal hours", worked.extraMinutes.asHours(), onChoco = true, valueColor = if (worked.extraMinutes > 0) Colors.Sun else null)
        }
        if (worked.extraMinutes > 0) {
            GlassCard {
                Text("Was the extra ${worked.extraMinutes.asHours()} overtime?", style = Type.Heading)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("Yes, overtime", overtime == true, Modifier.weight(1f)) { overtime = true }
                    Chip("No", overtime == false, Modifier.weight(1f)) { overtime = false }
                }
            }
        }
    }
    PrimaryButton("Save this day", Modifier.fillMaxWidth()) { onSave(edited) }
    TextButton({ editing = "delete" }, Modifier.align(Alignment.CenterHorizontally)) { Text("Delete this day", color = Colors.InkSoft) }

    val close = { editing = null }
    when (editing) {
        "in" -> TimeDialog("Time in", timeIn.minuteOfDay(), close) {
            val out = timeOut
            timeIn = timeIn.withMinute(it)
            if (out != null) timeOut = timeOutAt(timeIn, out.minuteOfDay())
        }
        "out" -> TimeDialog("Time out", (timeOut ?: timeIn).minuteOfDay(), close) { timeOut = timeOutAt(timeIn, it) }
        "break" -> NumberDialog("Meal break in minutes", "Minutes", rest, min = 0, onClose = close) { rest = it.coerceAtMost(600) }
        "delete" -> ConfirmDialog("Delete this day?", "The hours for ${timeIn.asDate()} are removed from your log.", "Delete", close, onDelete)
    }
}

@Composable
fun MonthLogScreen(state: LogState, onBack: () -> Unit, onShift: (Long) -> Unit) = Page(bottom = 24.dp) {
    BackTitle("My daily", "log", onBack)
    if (state.shifts.isEmpty()) EmptyNote("Nothing here yet", "Your days appear here after your first time in.")
    state.shifts.groupBy { it.timeIn.asMonth() }.forEach { (month, shifts) ->
        val done = shifts.filter { it.timeOut != null }
        ChocoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(month, Modifier.weight(1f), style = Type.Heading, color = Color.White)
                Text(done.size.plural("shift"), style = Type.Small, color = Colors.OnChocoSoft)
            }
            Text(done.sumOf { it.worked?.workedMinutes ?: 0 }.asHours(), style = Type.NumberXL, color = Color.White)
            InfoRow("Overtime", done.sumOf { it.overtimeMinutes }.asHours(), onChoco = true, valueColor = Colors.Sun)
        }
        GlassCard(gap = 0.dp) {
            shifts.forEachIndexed { index, shift ->
                if (index > 0) Line()
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onShift(shift.id) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(shift.timeIn.asDate(), style = Type.Label)
                        Text(shift.span(), style = Type.Small, color = Colors.InkSoft)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(shift.worked?.workedMinutes?.asHours() ?: "Open", style = Type.Label)
                        val extra = shift.worked?.extraMinutes ?: 0
                        when {
                            shift.overtimeMinutes > 0 -> Text("OT ${shift.overtimeMinutes.asHours()}", style = Type.Small, color = Colors.Wood)
                            extra > 0 && shift.overtime == null -> Text("OT? Tap to answer", style = Type.Small, color = Colors.Wood)
                        }
                    }
                }
            }
        }
    }
    if (state.shifts.isNotEmpty()) Text("Tap a day to fix it. Hours only for now, pay can be added later.", style = Type.Small, color = Colors.InkSoft)
}
