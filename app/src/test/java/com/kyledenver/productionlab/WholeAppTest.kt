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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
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

    /** The button works only once the typed total is saved, so a tap before that would do nothing. */
    private fun setDay() {
        val button = hasText("Set the day") and hasClickAction() and isEnabled()
        rule.waitUntil(10_000) { rule.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(button).onFirst().performClick()
    }

    /** Scrolling stops as soon as the row shows, which can be behind the floating menu, so this does not tap by position. */
    private fun scrollTap(text: String) { waitFor(text); rule.onAllNodesWithText(text).onFirst().performScrollTo().performSemanticsAction(SemanticsActions.OnClick) }

    private fun type(field: String, text: String) = rule.onNodeWithContentDescription(field).performScrollTo().performTextInput(text)
    private fun waitForLabel(label: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun button(description: String) = rule.onNodeWithContentDescription(description).performScrollTo().performClick()
    private fun tab(name: String) {
        rule.waitUntil(10_000) { rule.onAllNodes(hasText(name) and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasText(name) and isSelectable()).performClick()
        rule.waitForIdle()
    }
    private fun more(item: String) { tab("More"); scrollTap(item) }

    @Test fun `first morning at coating`() {
        waitFor("Your phone has no lock yet"); picture("01-lock")
        tap("Continue without a lock")
        waitFor("Coating total")
        type("Choco Glaze, pieces", "2600")
        type("Smidgets Choco Butternut, pieces", "5200")
        picture("05-set-the-day")
        rule.onNodeWithContentDescription("7,800").assertExists()
        setDay()

        waitFor("The graph starts with your first crate."); picture("06-today-empty")
        tab("Count"); waitFor("Nothing counted yet"); picture("08-count-empty")
        rule.onAllNodesWithText("Choco Peanut").assertCountEquals(0)
        repeat(6) { button("Add a crate of 300, Smidgets Choco Butternut") }
        waitFor("+300, 1 crate")
        waitFor("34%"); waitFor("23% done")
        rule.onNodeWithText("12 crates left").assertExists()

        button("Set crate size, Choco Glaze")
        type("Add a size", "25"); picture("10-crate-size"); tap("Done")
        waitForLabel("Add a crate of 25, Choco Glaze")
        repeat(4) { button("Add a crate of 25, Choco Glaze") }
        waitFor("+25, 1 crate"); picture("09-count")
        waitFor("24% done")

        tap("Loose"); waitFor("Loose pieces"); type("How many pieces", "50"); picture("09-loose"); tap("Add")
        waitFor("+50, loose")
        waitFor("25% done")
        tap("Undo"); waitFor("+25, 1 crate")
        repeat(4) { tap("Undo") }
        waitFor("+300, 1 crate")
        waitFor("23% done")

        tab("Today"); waitForLabel("1,800"); waitForLabel("116"); picture("07-today")
        tab("Report"); waitFor("Paste it in Messenger or a text message"); picture("12-report")
        rule.onNodeWithText("1,800 of 5,200 pcs").assertExists()
        rule.onNodeWithText("116 crates left, 6 used").assertExists()
        scrollTap("Copy for the manager"); waitFor("Copied"); picture("13-report-copied")
        rule.runOnUiThread {
            val copied = rule.activity.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text
            assertTrue(copied.toString(), "23% done, 1,800 of 7,800 pcs" in copied)
        }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Last copied", substring = true).fetchSemanticsNodes().isNotEmpty() }
        tab("Count"); waitFor("+300, 1 crate")

        more("Set the day"); waitFor("Coating total"); setDay(); waitFor("What you finished today")
        more("Products and crates"); waitFor("Saved setups"); picture("11-products")
        rule.onNodeWithContentDescription("Back").performClick()

        tab("More"); waitFor("Not timed in"); picture("15-more")
        scrollTap("Daily log"); waitFor("Not timed in yet"); picture("16-time-in")
        tap("Time in"); waitFor("Time out"); picture("17-at-work")
        tap("Time out"); waitFor("Save this day"); picture("17-shift")
        scrollTap("Save this day")
        scrollTap("See my log"); waitFor("Overtime"); picture("18-log")
        rule.onNodeWithContentDescription("Back").performClick(); rule.onNodeWithContentDescription("Back").performClick()

        more("Products and crates"); scrollTap("Add a product"); type("Product name", "Christmas special")
        tap("More options"); tap("Seasonal"); picture("19-add-product")
        scrollTap("Save product")
        waitFor("Saved setups"); waitFor("Christmas special")
        type("Setup name", "December"); scrollTap("Save"); waitFor("Use")
        scrollTap("Christmas special"); waitFor("Hide this product"); picture("20-product"); scrollTap("Hide this product")
        waitFor("Hidden products")
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()

        more("Lock and backup"); waitFor("Backup file"); picture("21-lock-backup")
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
        more("Change station"); waitFor("Baking"); picture("22-stations")
        tap("Coating"); waitFor("What you finished today")
    }

    @Test fun `store notes stay off until asked for, and never change the total`() {
        tap("Continue without a lock")
        waitFor("Coating total"); type("Choco Glaze, pieces", "2600"); setDay(); waitForLabel("2,600")
        tab("More"); waitFor("Off"); scrollTap("Store notes")
        waitFor("Keep store notes"); picture("23-store-notes-off")
        rule.onAllNodesWithText("Add a store").assertCountEquals(0)
        button("Keep store notes"); tap("Add a store"); type("Store name", "Store 1"); tap("Save")
        tap("Store 1"); waitFor("Rename or remove store"); type("Choco Glaze, note", "900"); scrollTap("Done")
        waitFor("1 flavor, 900 pcs"); picture("24-store-notes-on")
        button("Day before"); waitFor("No numbers"); button("Day after"); waitFor("1 flavor, 900 pcs")
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
        tab("Today"); waitForLabel("2,600")
    }

    @Test fun `clearing the day asks first, and undo brings it back`() {
        tap("Continue without a lock")
        waitFor("Coating total"); type("Choco Glaze, pieces", "2600"); setDay()
        tab("Count"); tap("Loose"); type("How many pieces", "80"); tap("Add"); waitFor("+80, loose")
        tab("More"); tap("Clear this day"); waitFor("Clear this day?"); picture("26-clear-day")
        tap("Cancel"); tab("Count"); waitFor("+80, loose")

        more("Clear this day"); tap("Yes, clear it")
        waitFor("Day cleared"); picture("27-cleared")
        tap("Undo"); waitForLabel("80"); waitForLabel("2,600")

        more("Clear this day"); tap("Yes, clear it"); waitFor("Day cleared")
        type("Choco Glaze, pieces", "100"); waitForLabel("100"); setDay()
        waitFor("The graph starts with your first crate."); tab("More"); waitFor("Undo clear"); picture("28-undo-clear")
        tap("Undo clear"); waitFor("Bring back the cleared day?"); tap("Bring it back")
        waitForLabel("80"); waitForLabel("2,600")
    }

    @Test fun `rack check tells the fryer how many screens to cook`() {
        tap("Continue without a lock")
        waitFor("Coating total"); type("Choco Glaze, pieces", "400"); setDay()
        waitFor("Rack not checked yet"); picture("30-today-unchecked")
        more("Rack check"); waitFor("Good pieces on screen 1"); picture("31-rack-empty")
        listOf(20, 20, 17, 16, 12).forEachIndexed { i, n -> button("$n good pieces"); waitFor("Good pieces on screen ${i + 2}") }
        waitFor("5 screens, last 12"); picture("32-rack")
        waitForLabel("19"); waitFor("315")
        tap("Undo"); waitFor("4 screens, last 16"); waitFor("327")
        scrollTap("Other number"); type("How many good pieces", "9"); tap("Add"); waitFor("5 screens, last 9"); waitFor("318")
        scrollTap("Choco cake flavors: 2 chosen"); waitFor("Which flavors use choco cake?"); picture("33-rack-flavors")
        scrollTap("Done")
        tap("Choco smidgets"); waitFor("No screens yet"); button("150 good pieces"); waitFor("1 screen, last 150"); picture("35-rack-smidgets")
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
        tab("Today"); waitFor("318 pcs"); picture("34-today-checked")
        tap("Rack check"); scrollTap("New check"); waitFor("Start a new check?"); tap("Start new"); waitFor("No screens yet")
    }

    @Test fun `the station shows on Set the day and can be changed there`() {
        tap("Continue without a lock")
        waitFor("Coating total"); tap("Coating"); tap("Frying 2")
        waitFor("Frying 2 total"); waitFor("Choco cake smidgets"); picture("36-set-day-frying")
        type("Choco cake smidgets, pieces", "900"); setDay(); waitForLabel("900")
    }

    @Test fun `app keeps its place and numbers when the phone rotates or restarts it`() {
        tap("Continue without a lock");
        waitFor("Coating total"); type("Choco Glaze, pieces", "2600"); setDay()
        tab("Count"); tap("Loose"); type("How many pieces", "80"); tap("Add"); waitFor("+80, loose")
        rule.activityRule.scenario.recreate()
        waitFor("+80, loose")
    }

    @Test fun `going back without totals does not trap you on Set the day`() {
        tap("Continue without a lock");
        waitFor("Coating total")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("The day is not set yet"); picture("04-not-set")
        setDay(); waitFor("Coating total")
    }

    @Test fun `leaving for a moment keeps the app open, 15 minutes away locks it, and the place is kept`() {
        tap("Continue without a lock");
        waitFor("Coating total"); type("Choco Glaze, pieces", "2600"); setDay()
        more("Products and crates"); waitFor("Saved setups")
        leaveFor(minutes = 14); waitFor("Saved setups")
        leaveFor(minutes = 15); waitFor("Your phone has no lock yet")
        rule.onAllNodesWithText("Saved setups").assertCountEquals(0)
        tap("Continue without a lock"); waitFor("Saved setups")
    }

    private fun leaveFor(minutes: Long) {
        rule.waitForIdle()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(minutes))
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }
}
