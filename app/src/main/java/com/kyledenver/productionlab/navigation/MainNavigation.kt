package com.kyledenver.productionlab.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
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
import com.kyledenver.productionlab.ui.components.Backdrop
import com.kyledenver.productionlab.ui.components.Tab
import com.kyledenver.productionlab.ui.components.TabBar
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
import com.kyledenver.productionlab.ui.more.MoreActions
import com.kyledenver.productionlab.ui.more.MoreScreen
import com.kyledenver.productionlab.ui.more.MoreViewModel
import com.kyledenver.productionlab.ui.rack.RackActions
import com.kyledenver.productionlab.ui.rack.RackCheckScreen
import com.kyledenver.productionlab.ui.rack.RackViewModel
import com.kyledenver.productionlab.ui.report.ReportScreen
import com.kyledenver.productionlab.ui.report.ReportViewModel
import com.kyledenver.productionlab.ui.station.StationsScreen
import com.kyledenver.productionlab.ui.station.StationsViewModel
import com.kyledenver.productionlab.ui.today.TodayScreen
import com.kyledenver.productionlab.ui.today.TodayViewModel
import kotlinx.serialization.Serializable

@Serializable data object Stations : NavKey
@Serializable data object Today : NavKey
@Serializable data object Count : NavKey
@Serializable data object SetDay : NavKey
@Serializable data object Report : NavKey
@Serializable data object More : NavKey
@Serializable data object RackCheck : NavKey
@Serializable data object DailyLog : NavKey
@Serializable data object MonthLog : NavKey
@Serializable data class ShiftDetail(val id: Long) : NavKey
@Serializable data object AddProduct : NavKey
@Serializable data object StoreNotes : NavKey
@Serializable data object Products : NavKey
@Serializable data object LockBackup : NavKey

private val Tabs: List<Pair<NavKey, Tab>> = listOf(
    Today to Tab(R.drawable.ic_today, "Today"),
    Count to Tab(R.drawable.ic_count, "Count"),
    Report to Tab(R.drawable.ic_forecast, "Report"),
    More to Tab(R.drawable.ic_more, "More"),
)

private fun NavBackStack<NavKey>.back() { if (size > 1) removeAt(lastIndex) }

/** A second quick tap must not open the same screen twice. */
private fun NavBackStack<NavKey>.open(key: NavKey) { if (lastOrNull() != key) add(key) }

/** Today is always at the bottom, so Back from another tab goes to Today, and from there out of the app. */
private fun NavBackStack<NavKey>.openTab(tab: NavKey) {
    if (lastOrNull() == tab) return
    if (tab != Today) add(tab)
    while (size > (if (tab == Today) 1 else 2)) removeAt(if (tab == Today) lastIndex else 1)
}

@Composable
fun MainNavigation(timedInAt: Long?, storeNotes: Boolean, onLockSwitch: (Boolean, () -> Unit) -> Unit) {
    val stack = rememberNavBackStack(Today)
    var setDayOpened by rememberSaveable { mutableStateOf("") }
    val current = stack.lastOrNull()

    val tab = Tabs.indexOfFirst { it.first == current }

    /** Set the day opens by itself once per station and day. After Back, a note on the page leads there. */
    @Composable
    fun AskForTotals(d: StationDay) {
        val unset = d.products.isNotEmpty() && d.active.isEmpty()
        LaunchedEffect(unset, d.station, d.day) {
            val now = "${d.station} ${d.day}"
            if (unset && setDayOpened != now) { setDayOpened = now; stack.open(SetDay) }
        }
    }
    val setDay = { stack.openTab(Today); stack.open(SetDay) }

    Backdrop(current) {
        Column(Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = stack,
                // The bar already keeps clear of the phone's own buttons.
                modifier = Modifier.weight(1f).then(if (tab >= 0) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
                onBack = { stack.back() },
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), .97f)) togetherWith fadeOut(tween(160)) },
                popTransitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), 1.03f)) togetherWith fadeOut(tween(160)) },
                predictivePopTransitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(320), 1.03f)) togetherWith fadeOut(tween(160)) },
                entryProvider = entryProvider {
                    entry<Stations> {
                        val vm = hiltViewModel<StationsViewModel>()
                        val state by vm.state.collectAsStateWithLifecycle()
                        state?.let { StationsScreen(it, { stack.back() }) { station -> vm.choose(station) { if (stack.getOrNull(stack.lastIndex - 1) == SetDay) stack.back() else stack.openTab(Today) } } }
                    }
                    entry<Today> {
                        val vm = hiltViewModel<TodayViewModel>()
                        val state by vm.state.collectAsStateWithLifecycle()
                        state?.let {
                            AskForTotals(it.day)
                            TodayScreen(it, { stack.open(SetDay) }) { stack.open(RackCheck) }
                        }
                    }
                    entry<Count> {
                        val vm = hiltViewModel<CountViewModel>()
                        val day by vm.day.collectAsStateWithLifecycle()
                        day?.let { d ->
                            AskForTotals(d)
                            CountScreen(d, vm.actions(d), { stack.open(SetDay) }, { stack.open(AddProduct) })
                        }
                    }
                    entry<SetDay> {
                        val vm = hiltViewModel<SetDayViewModel>()
                        val clearedAt by vm.clearedAt.collectAsStateWithLifecycle()
                        val day by vm.day.collectAsStateWithLifecycle()
                        // Shown for this station already, so Back does not open it a second time.
                        day?.let { d -> LaunchedEffect(d.station, d.day) { setDayOpened = "${d.station} ${d.day}" } }
                        day?.let { d -> SetDayScreen(d, clearedAt, { p, n -> vm.set(d.day, p, n) }, { vm.undoClear(d) { stack.back() } }, { stack.open(Stations) }) { stack.back() } }
                    }
                    entry<Report> {
                        val vm = hiltViewModel<ReportViewModel>()
                        val state by vm.state.collectAsStateWithLifecycle()
                        state?.let { ReportScreen(it, { vm.copy(it.day) }) { stack.open(SetDay) } }
                    }
                    entry<More> {
                        val vm = hiltViewModel<MoreViewModel>()
                        val state by vm.state.collectAsStateWithLifecycle()
                        state?.let {
                            MoreScreen(
                                it, timedInAt, storeNotes,
                                MoreActions(
                                    setDay = setDay,
                                    clearDay = { vm.clear(it.day, setDay) },
                                    undoClear = { vm.undoClear(it.day) { stack.openTab(Today) } },
                                    rackCheck = { stack.open(RackCheck) },
                                    dailyLog = { stack.open(DailyLog) },
                                    products = { stack.open(Products) },
                                    station = { stack.open(Stations) },
                                    lockBackup = { stack.open(LockBackup) },
                                    storeNotes = { stack.open(StoreNotes) },
                                ),
                            )
                        }
                    }
                    entry<RackCheck> {
                        val vm = hiltViewModel<RackViewModel>()
                        val state by vm.state.collectAsStateWithLifecycle()
                        state?.let { RackCheckScreen(it, vm.actions(it.coating.day)) { stack.back() } }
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
            if (tab >= 0) TabBar(Tabs.map { it.second }, tab) { stack.openTab(Tabs[it].first) }
        }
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

private fun RackViewModel.actions(day: Long) = RackActions(
    add = { cake, good -> add(day, cake, good) },
    undo = { cake -> undo(cake) },
    startOver = { cake -> startOver(cake) },
    setCake = { product, cake -> setCake(product.id, cake) },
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
