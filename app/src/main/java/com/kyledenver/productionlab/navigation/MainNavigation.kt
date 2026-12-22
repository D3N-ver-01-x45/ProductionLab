package com.kyledenver.productionlab.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.components.Backdrop
import com.kyledenver.productionlab.ui.components.MenuItem
import com.kyledenver.productionlab.ui.components.MenuSheet
import com.kyledenver.productionlab.ui.count.CountActions
import com.kyledenver.productionlab.ui.count.CountScreen
import com.kyledenver.productionlab.ui.count.CountViewModel
import com.kyledenver.productionlab.ui.crates.CratesScreen
import com.kyledenver.productionlab.ui.forecast.SetDayScreen
import com.kyledenver.productionlab.ui.forecast.SetDayViewModel
import com.kyledenver.productionlab.ui.log.DailyLogScreen
import com.kyledenver.productionlab.ui.log.LogViewModel
import com.kyledenver.productionlab.ui.log.MonthLogScreen
import com.kyledenver.productionlab.ui.log.ShiftScreen
import com.kyledenver.productionlab.ui.log.StartShiftScreen
import com.kyledenver.productionlab.ui.manage.AddProductScreen
import com.kyledenver.productionlab.ui.manage.AddProductViewModel
import com.kyledenver.productionlab.ui.manage.LockBackupScreen
import com.kyledenver.productionlab.ui.manage.LockBackupViewModel
import com.kyledenver.productionlab.ui.manage.PresetsScreen
import com.kyledenver.productionlab.ui.manage.PresetsViewModel
import com.kyledenver.productionlab.ui.manage.StoresScreen
import com.kyledenver.productionlab.ui.manage.StoresViewModel
import com.kyledenver.productionlab.ui.partial.PartialScreen
import com.kyledenver.productionlab.ui.partial.PartialViewModel
import com.kyledenver.productionlab.ui.station.StationsScreen
import com.kyledenver.productionlab.ui.station.StationsViewModel
import kotlinx.serialization.Serializable

@Serializable data object StartShift : NavKey
@Serializable data object Stations : NavKey
@Serializable data object Count : NavKey
@Serializable data object SetDay : NavKey
@Serializable data object Crates : NavKey
@Serializable data object PartialReport : NavKey
@Serializable data object DailyLog : NavKey
@Serializable data object MonthLog : NavKey
@Serializable data class ShiftDetail(val id: Long) : NavKey
@Serializable data object AddProduct : NavKey
@Serializable data object Stores : NavKey
@Serializable data object Presets : NavKey
@Serializable data object LockBackup : NavKey

private fun NavBackStack<NavKey>.back() { if (size > 1) removeAt(lastIndex) }

/** A second quick tap must not open the same screen twice. */
private fun NavBackStack<NavKey>.open(key: NavKey) { if (lastOrNull() != key) add(key) }

@Composable
fun MainNavigation(askTimeIn: Boolean, stationChosen: Boolean, askOnNewDay: suspend () -> Boolean, onLockSwitch: (Boolean, () -> Unit) -> Unit) {
    val afterStart: NavKey = if (stationChosen) Count else Stations
    val stack = rememberNavBackStack(if (askTimeIn) StartShift else afterStart)
    var menu by rememberSaveable { mutableStateOf(false) }
    var setDayOpened by rememberSaveable { mutableStateOf("") }
    val openMenu = { menu = true }
    val current = stack.lastOrNull()

    fun replace(key: NavKey) { stack.add(key); while (stack.size > 1) stack.removeAt(0) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (askOnNewDay() && stack.lastOrNull() != StartShift) { menu = false; replace(StartShift) }
        }
    }

    Backdrop(current) {
        NavDisplay(
            backStack = stack,
            modifier = Modifier.fillMaxSize(),
            onBack = { stack.back() },
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), .97f)) togetherWith fadeOut(tween(160)) },
            popTransitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), 1.03f)) togetherWith fadeOut(tween(160)) },
            predictivePopTransitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), 1.03f)) togetherWith fadeOut(tween(160)) },
            entryProvider = entryProvider {
                entry<StartShift> {
                    val vm = hiltViewModel<LogViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { StartShiftScreen(it, { at -> vm.timeIn(at) { replace(afterStart) } }, { replace(afterStart) }) }
                }
                entry<Stations> {
                    val vm = hiltViewModel<StationsViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { StationsScreen(it) { station -> vm.choose(station) { replace(Count) } } }
                }
                entry<Count> {
                    val vm = hiltViewModel<CountViewModel>()
                    val day by vm.day.collectAsStateWithLifecycle()
                    day?.let { d ->
                        val unset = d.products.isNotEmpty() && d.active.isEmpty()
                        LaunchedEffect(unset, d.station, d.day) {
                            // Opens by itself once per station and day. After Back, the note on Count leads there.
                            val now = "${d.station} ${d.day}"
                            if (unset && setDayOpened != now) { setDayOpened = now; stack.open(SetDay) }
                        }
                        CountScreen(d, vm.actions(d), openMenu, { stack.open(PartialReport) }, { stack.open(SetDay) }, { stack.open(AddProduct) })
                    }
                }
                entry<SetDay> {
                    val vm = hiltViewModel<SetDayViewModel>()
                    val day by vm.day.collectAsStateWithLifecycle()
                    day?.let { d -> SetDayScreen(d, { p, n -> vm.set(d.day, p, n) }) { stack.back() } }
                }
                entry<Crates> {
                    val vm = hiltViewModel<CountViewModel>()
                    val day by vm.day.collectAsStateWithLifecycle()
                    day?.let { CratesScreen(it, vm.actions(it)) { stack.back() } }
                }
                entry<PartialReport> {
                    val vm = hiltViewModel<PartialViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { PartialScreen(it, { vm.save(it.day) }, { minute -> vm.truck(minute) }) { stack.back() } }
                }
                entry<DailyLog> {
                    val vm = hiltViewModel<LogViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let {
                        DailyLogScreen(
                            it, { stack.back() }, { at -> vm.timeIn(at) }, { vm.timeOut { id -> stack.add(ShiftDetail(id)) } },
                            { stack.add(MonthLog) }, { h -> vm.normal(h) }, { m -> vm.rest(m) },
                        )
                    }
                }
                entry<MonthLog> {
                    val vm = hiltViewModel<LogViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { MonthLogScreen(it, { stack.back() }) { id -> stack.add(ShiftDetail(id)) } }
                }
                entry<ShiftDetail> { key ->
                    val vm = hiltViewModel<LogViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.shifts?.firstOrNull { it.id == key.id }?.let { shift ->
                        ShiftScreen(shift, { stack.back() }, { vm.save(it) { stack.back() } }, { vm.delete(shift.id) { stack.back() } })
                    }
                }
                entry<AddProduct> {
                    val vm = hiltViewModel<AddProductViewModel>()
                    val station by vm.station.collectAsStateWithLifecycle()
                    station?.let { AddProductScreen(it, { stack.back() }) { form -> vm.save(form) { stack.back() } } }
                }
                entry<Stores> {
                    val vm = hiltViewModel<StoresViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { StoresScreen(it, { stack.back() }, { id, name, area -> vm.save(id, name, area) }, { s -> vm.remove(s) }) }
                }
                entry<Presets> {
                    val vm = hiltViewModel<PresetsViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let {
                        PresetsScreen(
                            it, { stack.back() }, { stack.add(Stores) }, { p, hidden -> vm.hide(p, hidden) },
                            { name -> vm.save(it.station, name) }, { p -> vm.apply(p) }, { p -> vm.delete(p) },
                        )
                    }
                }
                entry<LockBackup> {
                    val vm = hiltViewModel<LockBackupViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let {
                        LockBackupScreen(
                            it, System.currentTimeMillis(), { stack.back() }, { on -> onLockSwitch(on) { vm.lock(on) } },
                            { m -> vm.relock(m) }, { uri -> vm.save(uri) }, { uri -> vm.restore(uri) },
                        )
                    }
                }
            },
        )
    }

    if (menu) {
        MenuSheet(
            listOf(
                MenuItem(R.drawable.ic_forecast, "Today's totals", "Change the numbers from the sheet") { stack.open(SetDay) },
                MenuItem(R.drawable.ic_clock, "Daily log", "Time in, time out, overtime") { stack.open(DailyLog) },
                MenuItem(R.drawable.ic_count, "Add a product", "Seasonal or small batch") { stack.open(AddProduct) },
                MenuItem(R.drawable.ic_partial, "Stores and areas", "Store names, area-only flavors") { stack.open(Stores) },
                MenuItem(R.drawable.ic_crates, "Crate sizes", "Pieces per crate and per screen") { stack.open(Crates) },
                MenuItem(R.drawable.ic_settings, "Presets and products", "Saved setups, hide seasonal products") { stack.open(Presets) },
                MenuItem(R.drawable.ic_lock, "Lock and backup", "Phone lock, backup file") { stack.open(LockBackup) },
                MenuItem(R.drawable.ic_today, "Change station", "Coating, Baking, Filling and more") { stack.open(Stations) },
            ),
        ) { menu = false }
    }
}

private fun CountViewModel.actions(day: StationDay) = CountActions(
    crate = { row, size -> crate(day.day, row.product.id, size) },
    loose = { row, pieces -> loose(day.day, row.product.id, pieces) },
    undo = { undo(day) },
    useSize = { row, size -> useSize(row.product.id, size) },
    removeSize = { row, size -> removeSize(row.product.id, size) },
    screenSize = { row, size -> screenSize(row.product.id, size) },
)
