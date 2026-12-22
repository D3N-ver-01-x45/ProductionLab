package com.kyledenver.productionlab.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.activity.ComponentActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.kyledenver.productionlab.R
import com.kyledenver.productionlab.domain.Cake
import com.kyledenver.productionlab.domain.CountEntry
import com.kyledenver.productionlab.domain.CountMoment
import com.kyledenver.productionlab.domain.CountingRules
import com.kyledenver.productionlab.domain.Product
import com.kyledenver.productionlab.domain.ProductDay
import com.kyledenver.productionlab.domain.RackRules
import com.kyledenver.productionlab.domain.Station
import com.kyledenver.productionlab.domain.StationDay
import com.kyledenver.productionlab.ui.components.Backdrop
import com.kyledenver.productionlab.ui.components.Tab
import com.kyledenver.productionlab.ui.components.TabBar
import com.kyledenver.productionlab.ui.theme.ProductionLabTheme
import com.kyledenver.productionlab.ui.today.TodayScreen
import com.kyledenver.productionlab.ui.today.TodayState
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val SCREENS = List(9) { 20 } + List(4) { 18 } + List(5) { 17 } + List(4) { 16 } + List(2) { 12 }

/** The graph in the middle of a working day, which the whole-app test is too quick to show. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class TodayScreenTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun at(time: String) =
        LocalDate.of(2027, 1, 5).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun show(picture: String) {
        val times = listOf("06:10", "06:35", "06:50", "07:30", "07:42", "08:05", "08:40", "08:52", "09:20", "09:34", "10:05", "10:16", "10:38")
        val crates = times.mapIndexed { i, _ -> CountEntry(i + 1L, 300, isCrate = true) }
        val product = Product(1, Station.COATING, "Smidgets Choco Butternut", null, false, false, 300, listOf(300), null)
        val day = StationDay(
            Station.COATING, 0, listOf(ProductDay(product, CountingRules.progress(10_200, crates, 300), crates.last())),
            moments = times.map { CountMoment(at(it), 300, 1) },
        )
        rule.setContent {
            ProductionLabTheme {
                Backdrop("today") {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) { TodayScreen(TodayState(day, at("10:45"), mapOf(
                            Cake.REGULAR to RackRules.status(1_224, SCREENS, 0, at("10:30")),
                            Cake.SMIDGETS to RackRules.status(5_800, listOf(150, 140, 120, 135), 0, at("10:34")),
                        )), {}) {} }
                        TabBar(
                            listOf(Tab(R.drawable.ic_today, "Today"), Tab(R.drawable.ic_count, "Count"), Tab(R.drawable.ic_forecast, "Report"), Tab(R.drawable.ic_more, "More")), 0,
                        ) {}
                    }
                }
            }
        }
        rule.waitForIdle()
        captureScreenRoboImage("build/screens/$picture.png")
        rule.onNodeWithContentDescription("38% done since 6:10 AM", substring = true).assertExists()
    }

    @Test fun `graph through the morning`() = show("07-today-graph")

    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun `graph on a small phone with large text`() = show("07-today-small")
}
