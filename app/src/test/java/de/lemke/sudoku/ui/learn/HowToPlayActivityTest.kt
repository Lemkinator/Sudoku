/*
 * Copyright 2022-2026 Leonard Lemke
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package de.lemke.sudoku.ui.learn

import android.content.Intent
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.R
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.ui.NAVIGATION_BAR_HEIGHT
import de.lemke.sudoku.ui.bottomInWindow
import de.lemke.sudoku.ui.finishAnimationsAtFirstFrame
import de.lemke.sudoku.ui.page
import de.lemke.sudoku.ui.showNavigationBar
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import javax.inject.Inject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.shadows.ShadowDialog

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class HowToPlayActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: UserSettings

    @Before
    fun setup() {
        hiltRule.inject()
        finishAnimationsAtFirstFrame()
        settings.bypassOobe()
    }

    private fun intent(openedFromSettings: Boolean = false): Intent =
        Intent(ApplicationProvider.getApplicationContext(), HowToPlayActivity::class.java)
            .putExtra("openedFromSettings", openedFromSettings)

    private fun launch(
        openedFromSettings: Boolean = false,
        block: (HowToPlayActivity) -> Unit,
    ) {
        ActivityScenario.launch<HowToPlayActivity>(intent(openedFromSettings)).use { scenario -> scenario.onActivity(block) }
    }

    private val HowToPlayActivity.text: String
        get() =
            binding.controls.text.text
                .toString()

    private val HowToPlayActivity.progress: String get() = binding.toolbarLayout.collapsedSubtitle.toString()

    private val HowToPlayActivity.pageTitle: String get() = binding.toolbarLayout.collapsedTitle.toString()

    private val HowToPlayActivity.isSkipVisible: Boolean
        get() =
            binding.toolbarLayout.toolbar.menu
                .findItem(R.id.menu_skip)
                .isVisible

    private fun HowToPlayActivity.skip() = onOptionsItemSelected(RoboMenuItem(R.id.menu_skip)).shouldBeTrue()

    private fun shownQuestions(): Int = ShadowDialog.getShownDialogs().filterIsInstance<AlertDialog>().count { it.isShowing }

    @Test
    fun `the whole lesson leads from the first row to the last page`() =
        launch { activity ->
            idleMainLooper()
            activity.pageTitle shouldBe "How to play"
            activity.progress shouldBe "1 of 7"
            activity.text shouldBe "Every row needs 1, 2, 3 and 4. Once each. One is missing here. Tap the gap, then the number."
            activity.binding.controls.noteButton.isEnabled
                .shouldBeFalse()

            activity.enter(2, 1)
            activity.progress shouldBe "2 of 7"
            activity.text shouldBe "Columns are just as picky. Which number is missing here?"
            activity.enter(6, 2)
            activity.text shouldBe "The same goes for each 2×2 block. That's all the rules. Really."
            activity.enter(7, 4)
            activity.text shouldBe "Now row, column and block work together. Which number is left for this cell?"
            activity.enter(13, 3)
            activity.progress shouldBe "5 of 7"
            activity.text shouldBe "1 or 2 could fit here. Turn on Note, then put both numbers into the cell."
            activity.binding.controls.noteButton
                .performClick()
            activity.binding.controls.noteButton.isSelected
                .shouldBeTrue()
            activity.enter(15, 1)
            activity.text shouldBe "Good. Tap the cell again, then the other number."
            activity.enter(15, 2)
            activity.text shouldBe "Turn Note off and fill the cell above. Keep an eye on the notes."
            activity.binding.controls.noteButton
                .performClick()
            activity.enter(11, 2)
            activity.progress shouldBe "7 of 7"
            activity.text shouldBe "The last cells are yours. You don't need me for this."
            activity.enter(5, 1)
            activity.enter(12, 2)
            activity.enter(15, 1)
            idleMainLooper()

            activity.pageTitle shouldBe "Solved!"
            activity.binding.toolbarLayout.collapsedSubtitle shouldBe null
            activity.binding.gameLayout.isVisible
                .shouldBeFalse()
            activity.binding.end.root.isVisible
                .shouldBeTrue()
            activity.binding.end.solvedText.isVisible
                .shouldBeTrue()
            ViewCompat.getAccessibilityPaneTitle(activity.binding.end.root) shouldBe "Solved!"
            activity.isSkipVisible.shouldBeFalse()
        }

    @Test
    fun `without animations the last number opens the last page at once`() {
        settings.animationsEnabled = false
        launch { activity ->
            activity.solveToNotes()
            activity.binding.board.isAnimating
                .shouldBeFalse()

            activity.solveFromNotes()

            activity.pageTitle shouldBe "Solved!"
        }
    }

    @Test
    fun `a new task pulses its cell and the last number starts a wave`() =
        launch { activity ->
            activity.solveToNotes()
            activity.binding.board.isAnimating
                .shouldBeTrue()
            idleMainLooper()
            activity.binding.board.isAnimating
                .shouldBeFalse()

            activity.solveFromNotes()

            activity.binding.board.isAnimating
                .shouldBeTrue()
            activity.binding.end.root.isVisible
                .shouldBeFalse()
        }

    @Test
    fun `each wrong move gets its own reply`() =
        launch { activity ->
            activity.tapCell(0)
            activity.text shouldBe "First comes row 1, column 3."
            activity.enter(2, 3)
            activity.text shouldBe "The 3 is already in this row. Try another number."
            activity.enter(2, 1)
            activity.enter(6, 3)
            activity.text shouldBe "The 3 is already in this column. Try another number."
            activity.enter(6, 2)
            activity.enter(7, 3)
            activity.text shouldBe "The 3 is already in this block. Try another number."
            activity.enter(7, 4)
            activity.enter(13, 3)
            activity.enter(15, 1)
            activity.text shouldBe "Turn on Note first."
            activity.binding.controls.noteButton
                .performClick()
            activity.tapDigit(1)
            activity.enter(15, 2)
            activity.enter(11, 2)
            activity.text shouldBe "Note is still on. Turn it off first."
        }

    private fun HowToPlayActivity.countTextChanges(taps: () -> Unit): Int {
        var changes = 0
        binding.controls.text.doAfterTextChanged { changes++ }
        taps()
        idleMainLooper()
        return changes
    }

    @Test
    fun `a tap that keeps the text does not announce it again`() =
        launch { activity -> activity.countTextChanges { activity.tapCell(2) } shouldBe 0 }

    @Test
    fun `the same refusal is announced each time`() =
        launch { activity ->
            activity.countTextChanges {
                activity.tapCell(0)
                activity.tapCell(0)
            } shouldBe 2
        }

    @Test
    fun `the same wrong number is refused each time when the number was selected first`() =
        launch { activity ->
            activity.countTextChanges {
                activity.tapDigit(3)
                activity.tapCell(2)
                activity.tapCell(2)
            } shouldBe 2
            activity.text shouldBe "The 3 is already in this row. Try another number."
        }

    @Test
    fun `the keyboard can reach the board`() =
        launch { activity ->
            activity.binding.board.isFocusable
                .shouldBeTrue()
        }

    @Test
    fun `a long press erases the wrong number`() =
        launch { activity ->
            activity.enter(2, 3)

            checkNotNull(activity.binding.board.onCellLongClick)(2)

            checkNotNull(activity.binding.board.render).board[2].value shouldBe null
        }

    @Test
    fun `the board marks the cells of the task and the number buttons show the selection`() =
        launch { activity ->
            checkNotNull(activity.binding.board.render).highlighted shouldBe setOf(0, 1, 2, 3)

            activity.tapDigit(1)

            activity.binding.controls.numberButton1.isSelected
                .shouldBeTrue()
        }

    @Test
    fun `a number that is complete turns its button off`() =
        launch { activity ->
            activity.solveToNotes()

            activity.binding.controls.numberButton3.isEnabled
                .shouldBeFalse()
            activity.binding.controls.numberButton1.isEnabled
                .shouldBeTrue()
        }

    @Test
    fun `Skip opens the last page without a question`() =
        launch { activity ->
            idleMainLooper()
            activity.isSkipVisible.shouldBeTrue()

            activity.skip()
            idleMainLooper()

            activity.pageTitle shouldBe "Good to know"
            activity.binding.end.solvedText.isVisible
                .shouldBeFalse()
            activity.isSkipVisible.shouldBeFalse()
            shownQuestions() shouldBe 0
        }

    @Test
    fun `an unknown menu item falls through to the default behavior`() =
        launch { activity -> activity.onOptionsItemSelected(RoboMenuItem(-12345)).shouldBeFalse() }

    @Test
    fun `a rotation keeps the notes task with its first note`() {
        ActivityScenario.launch<HowToPlayActivity>(intent()).use { scenario ->
            scenario.onActivity { activity ->
                activity.solveToNotes()
                activity.binding.controls.noteButton
                    .performClick()
                activity.enter(15, 1)
            }

            RuntimeEnvironment.setQualifiers("+land")
            scenario.recreate()

            scenario.onActivity { activity ->
                activity.progress shouldBe "5 of 7"
                activity.binding.controls.noteButton.isSelected
                    .shouldBeTrue()
                checkNotNull(activity.binding.board.render).board[15].notes.digits shouldBe listOf(1)
                activity.enter(15, 2)
                activity.progress shouldBe "6 of 7"
            }
        }
    }

    @Test
    fun `a rotation on the last page keeps it`() {
        ActivityScenario.launch<HowToPlayActivity>(intent()).use { scenario ->
            scenario.onActivity { it.solveLesson() }

            scenario.recreate()

            scenario.onActivity { activity ->
                activity.pageTitle shouldBe "Solved!"
                activity.binding.board.isAnimating
                    .shouldBeFalse()
                activity.isSkipVisible.shouldBeFalse()
            }
        }
    }

    @Test
    fun `a return to the app shows the last page without another wave`() {
        ActivityScenario.launch<HowToPlayActivity>(intent()).use { scenario ->
            scenario.onActivity { it.solveLesson() }
            idleMainLooper()

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)

            scenario.onActivity { activity ->
                activity.pageTitle shouldBe "Solved!"
                activity.binding.board.isAnimating
                    .shouldBeFalse()
            }
        }
    }

    @Test
    fun `on the first start the last button asks about the daily reminder once`() =
        launch { activity ->
            activity.binding.toolbarLayout.showNavigationButtonAsBack
                .shouldBeFalse()
            activity.skip()

            activity.binding.end.playButton
                .performClick()
            activity.binding.end.playButton
                .performClick()

            shownQuestions() shouldBe 1
            activity.isFinishing.shouldBeFalse()
        }

    @Test
    fun `the last page opens the strategies and stays open`() =
        launch { activity ->
            activity.skip()

            activity.binding.end.strategiesButton
                .performClick()

            shadowOf(activity).nextStartedActivity?.component?.className shouldBe StrategiesActivity::class.java.name
            shownQuestions() shouldBe 0
            activity.isFinishing.shouldBeFalse()
        }

    @Test
    fun `from the settings the last button closes the page without a question`() =
        launch(openedFromSettings = true) { activity ->
            activity.binding.toolbarLayout.showNavigationButtonAsBack
                .shouldBeTrue()
            activity.skip()

            activity.binding.end.playButton
                .performClick()

            shownQuestions() shouldBe 0
            activity.isFinishing.shouldBeTrue()
        }

    @Test
    fun `a resting page has no enabled back callback`() =
        launch(openedFromSettings = true) { activity ->
            idleMainLooper()
            activity.onBackPressedDispatcher
                .hasEnabledCallbacks()
                .shouldBeFalse()
        }

    @Test
    fun `the controls end inside a window without a navigation bar`() =
        launch { activity ->
            idleMainLooper()

            val margin = (10 * activity.resources.displayMetrics.density).toInt()
            activity.binding.gameLayout.bottomInWindow() shouldBe activity.page.height - margin
        }

    @Test
    fun `the controls and the last button end above the navigation bar`() =
        launch { activity ->
            idleMainLooper()
            activity.showNavigationBar()
            val limit = activity.page.height - NAVIGATION_BAR_HEIGHT - (10 * activity.resources.displayMetrics.density).toInt()

            activity.binding.gameLayout.bottomInWindow() shouldBe limit
            activity.skip()
            idleMainLooper()

            activity.binding.end.playButton
                .bottomInWindow() shouldBeLessThanOrEqual limit
        }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-port-xhdpi")
    fun `German with the largest font keeps every text reachable in portrait`() = shouldShowEveryText()

    @Test
    @Config(qualifiers = "de-w640dp-h360dp-land-xhdpi")
    fun `German with the largest font keeps every text reachable in landscape`() = shouldShowEveryText()

    private fun shouldShowEveryText() {
        RuntimeEnvironment.setFontScale(2f)
        launch { activity ->
            activity.showNavigationBar()
            val controls = activity.binding.controls
            controls.text.bottom shouldBeLessThanOrEqual controls.textScroll.getChildAt(0).height
            (controls.textScroll.height > controls.text.lineHeight).shouldBeTrue()
            controls.root.bottomInWindow() shouldBeLessThanOrEqual activity.page.height - NAVIGATION_BAR_HEIGHT
            controls.noteButton.shouldNotBeCut()

            activity.skip()
            idleMainLooper()

            activity.binding.end.playButton
                .shouldNotBeCut()
            (activity.binding.end.endScroll.height > 0).shouldBeTrue()
        }
    }

    private fun TextView.shouldNotBeCut() {
        val layout = checkNotNull(layout)
        (0 until layout.lineCount).sumOf { layout.getEllipsisCount(it) } shouldBe 0
        layout.height shouldBeLessThanOrEqual height - compoundPaddingTop - compoundPaddingBottom
        (height > 0).shouldBeTrue()
    }
}
