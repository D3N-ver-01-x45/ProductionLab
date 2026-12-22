package com.kyledenver.productionlab

import android.content.ClipboardManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import org.junit.Assert.assertTrue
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
    private fun waitForLabel(label: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun button(description: String) = rule.onNodeWithContentDescription(description).performScrollTo().performClick()
    private fun menu(item: String) { rule.onNodeWithContentDescription("Menu").performClick(); tap(item) }

    @Test fun `first morning at coating`() {
        waitFor("Your phone has no lock yet"); picture("01-lock")
        tap("Continue without a lock")
        waitFor("Time in"); picture("02-time-in")
        tap("Time in")
        waitFor("Coating"); picture("03-stations")
        tap("Coating")
        waitFor("Coating total")
        type("Choco Glaze, pieces", "2600")
        type("Smidgets Choco Butternut, pieces", "5200")
        picture("05-set-the-day")
        rule.onNodeWithContentDescription("7,800").assertExists()
        tap("Set the day")

        waitFor("Nothing counted yet"); picture("08-count-empty")
        rule.onAllNodesWithText("Choco Peanut").assertCountEquals(0)
        repeat(6) { button("Add a crate of 300, Smidgets Choco Butternut") }
        waitFor("+300, 1 crate")
        waitForLabel("1,800")
        rule.onNodeWithText("12 crates left").assertExists()
        rule.onNodeWithText("34%").assertExists()

        button("Set crate size, Choco Glaze")
        type("Add a size", "25"); picture("10-crate-size"); tap("Done")
        waitForLabel("Add a crate of 25, Choco Glaze")
        repeat(4) { button("Add a crate of 25, Choco Glaze") }
        waitFor("+25, 1 crate"); picture("09-count")
        waitForLabel("1,900")

        tap("Loose"); waitFor("Loose pieces"); type("How many pieces", "50"); picture("09-loose"); tap("Add")
        waitFor("+50, loose")
        waitForLabel("1,950")
        tap("Undo"); waitFor("+25, 1 crate")
        repeat(4) { tap("Undo") }
        waitFor("+300, 1 crate")
        waitForLabel("1,800")

        tap("Report"); waitFor("Paste it in Messenger or a text message"); picture("12-report")
        rule.onNodeWithText("1,800 of 5,200 pcs").assertExists()
        scrollTap("Copy for the manager"); waitFor("Copied"); picture("13-report-copied")
        rule.runOnUiThread {
            val copied = rule.activity.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text
            assertTrue(copied.toString(), "23% done, 1,800 of 7,800 pcs" in copied)
        }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Last copied", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
        waitFor("+300, 1 crate")

        menu("Today's totals"); waitFor("Coating total"); tap("Set the day"); waitFor("+300, 1 crate")
        menu("Crate sizes"); waitFor("Still needed"); picture("11-crates")
        rule.onNodeWithContentDescription("Back").performClick()

        rule.onNodeWithContentDescription("Menu").performScrollTo().performClick(); waitFor("Daily log"); picture("15-menu")
        tap("Daily log"); waitFor("Time out"); picture("16-at-work")
        tap("Time out"); waitFor("Save this day"); picture("17-shift")
        scrollTap("Save this day")
        scrollTap("See my log"); waitFor("Overtime"); picture("18-log")
        rule.onNodeWithContentDescription("Back").performClick(); rule.onNodeWithContentDescription("Back").performClick()

        menu("Add a product"); type("Product name", "Christmas special")
        tap("More options"); tap("Seasonal"); picture("19-add-product")
        scrollTap("Save product")
        waitFor("+300, 1 crate"); menu("Presets and products")
        waitFor("Christmas special"); picture("20-presets")
        type("Preset name", "December"); tap("Save"); waitFor("Use")
        scrollTap("Hide"); waitFor("Show")
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
        menu("Lock and backup"); waitFor("Backup file"); picture("21-lock-backup")
    }

    @Test fun `app keeps its place and numbers when the phone rotates or restarts it`() {
        tap("Continue without a lock"); tap("Not now"); tap("Coating")
        waitFor("Coating total"); type("Choco Glaze, pieces", "2600"); tap("Set the day")
        tap("Loose"); type("How many pieces", "80"); tap("Add"); waitFor("+80, loose")
        rule.activityRule.scenario.recreate()
        waitFor("+80, loose")
    }

    @Test fun `going back without totals does not trap you on Set the day`() {
        tap("Continue without a lock"); tap("Not now"); tap("Coating")
        waitFor("Coating total")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("The day is not set yet"); picture("04-not-set")
        tap("Set the day"); waitFor("Coating total")
    }

    @Test fun `leaving for a moment keeps the app open, 15 minutes away locks it, and the place is kept`() {
        tap("Continue without a lock"); tap("Not now"); tap("Coating")
        waitFor("Coating total"); type("Choco Glaze, pieces", "2600"); tap("Set the day")
        menu("Crate sizes"); waitFor("Still needed")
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
