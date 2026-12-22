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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.asTime
import com.kyledenver.productionlab.ui.components.Backdrop
import com.kyledenver.productionlab.ui.components.MenuItem
import com.kyledenver.productionlab.ui.components.MenuSheet
import com.kyledenver.productionlab.ui.count.ClearDayDialog
import com.kyledenver.productionlab.ui.count.ClearDayViewModel
import com.kyledenver.productionlab.ui.count.CountActions
import com.kyledenver.productionlab.ui.count.CountScreen
import com.kyledenver.productionlab.ui.count.CountViewModel
import com.kyledenver.productionlab.ui.forecast.SetDayScreen
import com.kyledenver.productionlab.ui.forecast.SetDayViewModel
import com.kyledenver.productionlab.ui.log.DailyLogScreen
import com.kyledenver.productionlab.ui.log.LogViewModel
import com.kyledenver.productionlab.ui.log.MonthLogScreen
import com.kyledenver.productionlab.ui.log.ShiftScreen
import com.kyledenver.productionlab.ui.manage.AddProductScreen
import com.kyledenver.productionlab.ui.manage.AddProductViewModel
import com.kyledenver.productionlab.ui.manage.LockBackupScreen
import com.kyledenver.productionlab.ui.manage.LockBackupViewModel
import com.kyledenver.productionlab.ui.manage.ProductActions
import com.kyledenver.productionlab.ui.manage.ProductsScreen
import com.kyledenver.productionlab.ui.manage.ProductsViewModel
import com.kyledenver.productionlab.ui.manage.StoreNoteActions
import com.kyledenver.productionlab.ui.manage.StoreNotesScreen
import com.kyledenver.productionlab.ui.manage.StoreNotesViewModel
import com.kyledenver.productionlab.ui.report.ReportScreen
import com.kyledenver.productionlab.ui.report.ReportViewModel
import com.kyledenver.productionlab.ui.station.StationsScreen
import com.kyledenver.productionlab.ui.station.StationsViewModel
import kotlinx.serialization.Serializable

@Serializable data object Stations : NavKey
@Serializable data object Count : NavKey
@Serializable data object SetDay : NavKey
@Serializable data object Report : NavKey
@Serializable data object DailyLog : NavKey
@Serializable data object MonthLog : NavKey
@Serializable data class ShiftDetail(val id: Long) : NavKey
@Serializable data object AddProduct : NavKey
@Serializable data object StoreNotes : NavKey
@Serializable data object Products : NavKey
@Serializable data object LockBackup : NavKey

private fun NavBackStack<NavKey>.back() { if (size > 1) removeAt(lastIndex) }

/** A second quick tap must not open the same screen twice. */
private fun NavBackStack<NavKey>.open(key: NavKey) { if (lastOrNull() != key) add(key) }

@Composable
fun MainNavigation(timedInAt: Long?, storeNotes: Boolean, onLockSwitch: (Boolean, () -> Unit) -> Unit) {
    val stack = rememberNavBackStack(Count)
    var menu by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    var setDayOpened by rememberSaveable { mutableStateOf("") }
    val openMenu = { menu = true }
    val current = stack.lastOrNull()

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
                entry<Stations> {
                    val vm = hiltViewModel<StationsViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { StationsScreen(it, { stack.back() }) { station -> vm.choose(station) { stack.back() } } }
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
                        CountScreen(d, vm.actions(d), openMenu, { stack.open(Report) }, { stack.open(SetDay) }, { stack.open(AddProduct) })
                    }
                }
                entry<SetDay> {
                    val vm = hiltViewModel<SetDayViewModel>()
                    val day by vm.day.collectAsStateWithLifecycle()
                    day?.let { d -> SetDayScreen(d, { p, n -> vm.set(d.day, p, n) }) { stack.back() } }
                }
                entry<Report> {
                    val vm = hiltViewModel<ReportViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { ReportScreen(it, { vm.copy(it.day) }) { stack.back() } }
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
                entry<Products> {
                    val vm = hiltViewModel<ProductsViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { ProductsScreen(it, vm.actions(it.station), { stack.back() }) { stack.open(AddProduct) } }
                }
                entry<StoreNotes> {
                    val vm = hiltViewModel<StoreNotesViewModel>()
                    val state by vm.state.collectAsStateWithLifecycle()
                    state?.let { StoreNotesScreen(it, vm.actions(it.day)) { stack.back() } }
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
                MenuItem(R.drawable.ic_clear, "Clear this day", "Start today over") { clearing = true },
                MenuItem(R.drawable.ic_clock, "Daily log", timedInAt?.let { "At work since ${it.asTime()}" } ?: "Not timed in") { stack.open(DailyLog) },
                MenuItem(R.drawable.ic_crates, "Products and crates", "Add, hide, pieces per crate") { stack.open(Products) },
                MenuItem(R.drawable.ic_lock, "Lock and backup", "Phone lock, backup file") { stack.open(LockBackup) },
                MenuItem(R.drawable.ic_today, "Change station", "Baking, Frying, Filling, Toppings") { stack.open(Stations) },
                MenuItem(R.drawable.ic_partial, "Store notes", if (storeNotes) "On, for documentation only" else "Off") { stack.open(StoreNotes) },
            ),
        ) { menu = false }
    }
    if (clearing) {
        val vm = hiltViewModel<ClearDayViewModel>()
        val day by vm.day.collectAsStateWithLifecycle()
        day?.let { d -> ClearDayDialog(d, { clearing = false }) { vm.clear(d) { stack.open(SetDay) } } }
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

private fun ProductsViewModel.actions(station: Station) = ProductActions(
    hide = { product, hidden -> hide(product, hidden) },
    useSize = { product, size -> useSize(product, size) },
    removeSize = { product, size -> removeSize(product, size) },
    screenSize = { product, size -> screenSize(product, size) },
    savePreset = { name -> save(station, name) },
    usePreset = { preset -> apply(preset) },
    deletePreset = { preset -> delete(preset) },
)

private fun StoreNotesViewModel.actions(day: Long) = StoreNoteActions(
    turn = { on -> turn(on) },
    move = { days -> move(days) },
    note = { product, store, pieces -> note(day, product, store, pieces) },
    save = { store, name -> save(store, name) },
    remove = { store -> remove(store) },
)
