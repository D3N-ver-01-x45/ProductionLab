package com.kyledenver.productionlab

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import java.time.Duration
import org.robolectric.shadows.ShadowSystemClock
import androidx.compose.ui.test.printToString
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uses the real app the way Kyle would on the first morning, and keeps a picture of every screen. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp-xhdpi")
class WholeAppTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun picture(name: String) {
        rule.waitForIdle()
        captureScreenRoboImage("build/screens/$name.png")
    }

    private fun waitFor(text: String) = try {
        rule.waitForIdle()
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    } catch (e: Throwable) {
        val seen = rule.onAllNodes(isRoot()).fetchSemanticsNodes().size
        throw AssertionError("\"$text\" never appeared. $seen roots:\n" + rule.onAllNodes(isRoot()).printToString(12), e)
    }
    private fun tap(text: String) { waitFor(text); rule.onAllNodesWithText(text).onFirst().performClick() }

    /** Scrolling stops as soon as the row shows, which can be behind the floating menu, so this does not tap by position. */
    private fun scrollTap(text: String) { waitFor(text); rule.onAllNodesWithText(text).onFirst().performScrollTo().performSemanticsAction(SemanticsActions.OnClick) }

    private fun type(field: String, text: String) = rule.onNodeWithContentDescription(field).performScrollTo().performTextInput(text)
    private fun menu(item: String) { rule.onNodeWithContentDescription("Menu").performClick(); tap(item) }

    @Test fun `first morning at coating`() {
        waitFor("Your phone has no lock yet"); picture("01-lock")
        tap("Continue without a lock")
        waitFor("Time in"); picture("02-time-in")
        tap("Time in")
        waitFor("Coating"); picture("03-stations")
        tap("Coating")
        waitFor("No forecast for today yet"); picture("04-today-empty")
        scrollTap("Enter forecast")
        tap("Add stores")
        tap("Add store"); type("Store name", "Store 1"); picture("05-add-store")
        tap("Save and add another"); type("Store name", "Store 2"); type("Area (optional)", "Catanduanes")
        rule.onNodeWithText("Save").performClick()
        waitFor("Catanduanes"); picture("06-stores")
        rule.onNodeWithContentDescription("Back").performClick()

        tap("Store 1")
        type("Choco Glaze, pieces for Store 1", "2600")
        type("Smidgets Choco Butternut, pieces for Store 1", "3000")
        tap("Store 2")
        type("Smidgets Choco Butternut, pieces for Store 2", "2200")
        picture("07-forecast-store")
        rule.onNodeWithText("Total").performScrollTo().performClick()
        waitFor("3,000 + 2,200"); picture("08-forecast-total")
        rule.onNodeWithContentDescription("7,800").assertExists()

        tap("Today"); waitFor("Shift progress")
        scrollTap("Smidgets Choco Butternut")
        waitFor("+300")
        repeat(6) { rule.onNodeWithText("+300").performClick() }
        waitFor("Last: +300 (1 crate)")
        rule.onNodeWithContentDescription("1,800").assertExists()
        rule.onNodeWithContentDescription("34%").assertExists()
        rule.onNodeWithContentDescription("12").assertExists()
        picture("09-count")
        tap("400 pcs"); tap("+400"); waitFor("Last: +400 (1 crate)")
        tap("Undo"); waitFor("Last: +300 (1 crate)")
        tap("300 pcs")
        type("Loose pieces", "50"); tap("Add"); waitFor("Last: +50 loose")
        rule.onNodeWithContentDescription("1,850").assertExists()
        tap("Undo")

        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Choco Glaze"))
        tap("Choco Glaze"); tap("Set crate size")
        type("Add a size", "25"); picture("10-crate-size"); tap("Done")
        waitFor("+25"); repeat(4) { rule.onNodeWithText("+25").performClick() }
        waitFor("Last: +25 (1 crate)")

        tap("Crates"); waitFor("Still needed"); picture("11-crates")
        tap("Partial"); waitFor("Save partial"); tap("Save partial"); waitFor("Saved partials")
        rule.onAllNodesWithText("1,900 of 7,800 pcs").onFirst().assertExists()
        tap("Copy summary"); waitFor("Copied"); picture("12-partial")
        tap("Today"); waitFor("Shift progress"); picture("13-today")
        rule.onNodeWithText("Tap a donut to count it").performScrollTo(); picture("14-today-lower")

        rule.onNodeWithContentDescription("Menu").performScrollTo().performClick(); waitFor("Daily log"); picture("15-menu")
        tap("Daily log"); waitFor("Time out"); picture("16-at-work")
        tap("Time out"); waitFor("Save this day"); picture("17-shift")
        scrollTap("Save this day")
        scrollTap("See my log"); waitFor("Overtime"); picture("18-log")
        rule.onNodeWithContentDescription("Back").performClick(); rule.onNodeWithContentDescription("Back").performClick()

        menu("Add a product"); type("Product name", "Christmas special")
        tap("More options"); tap("Seasonal"); picture("19-add-product")
        scrollTap("Save product")
        waitFor("Shift progress"); menu("Presets and products")
        waitFor("Christmas special"); picture("20-presets")
        type("Preset name", "December"); tap("Save"); waitFor("Use")
        scrollTap("Hide"); waitFor("Show")
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
        menu("Lock and backup"); waitFor("Backup file"); picture("21-lock-backup")
    }

    @Test fun `app keeps its place and numbers when the phone rotates or restarts it`() {
        tap("Continue without a lock"); tap("Not now"); tap("Coating")
        tap("Count"); waitFor("Set crate size")
        type("Loose pieces", "80"); tap("Add"); waitFor("Last: +80 loose")
        rule.activityRule.scenario.recreate()
        waitFor("Last: +80 loose")
    }

    @Test fun `leaving for a moment keeps the app open, 15 minutes away locks it, and the place is kept`() {
        tap("Continue without a lock"); tap("Not now"); tap("Coating")
        tap("Crates"); waitFor("Still needed")
        leaveFor(minutes = 14); waitFor("Still needed")
        leaveFor(minutes = 15); waitFor("Your phone has no lock yet")
        rule.onAllNodesWithText("Still needed").assertCountEquals(0)
        tap("Continue without a lock"); waitFor("Still needed")
    }

    private fun leaveFor(minutes: Long) {
        rule.waitForIdle()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(minutes))
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }
}
