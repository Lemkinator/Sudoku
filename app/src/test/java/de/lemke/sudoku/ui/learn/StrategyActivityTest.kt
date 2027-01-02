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
import android.graphics.Rect
import android.view.View
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.descendants
import androidx.core.view.drawToBitmap
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.TestDispatchers
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.ui.NAVIGATION_BAR_HEIGHT
import de.lemke.sudoku.ui.bottomInWindow
import de.lemke.sudoku.ui.page
import de.lemke.sudoku.ui.showNavigationBar
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import dev.oneuiproject.oneui.design.R as designR

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class StrategyActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: UserSettings

    @Inject
    lateinit var testDispatchers: TestDispatchers

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @After
    fun tearDown() = testDispatchers.reset()

    private fun launch(
        page: StrategyPage?,
        block: (ActivityScenario<StrategyActivity>) -> Unit,
    ) {
        val intent = Intent(ApplicationProvider.getApplicationContext(), StrategyActivity::class.java)
        if (page != null) intent.putExtra("page", page)
        ActivityScenario.launch<StrategyActivity>(intent).use(block)
    }

    private fun onPage(
        page: StrategyPage?,
        block: (StrategyActivity) -> Unit,
    ) = launch(page) { scenario -> scenario.onActivity(block) }

    private val StrategyActivity.pageTitle: String get() = binding.toolbarLayout.collapsedTitle.toString()

    private val TextView.string: String get() = text.toString()

    private val StrategyActivity.step: String get() = binding.step.text.string

    private val StrategyActivity.label: String get() = binding.step.label.string

    private val StrategyActivity.nextLabel: String get() = binding.navigation.nextButton.string

    private val StrategyActivity.backLabel: String get() = binding.navigation.backButton.string

    private fun StrategyActivity.next() = binding.navigation.nextButton.performClick()

    private fun StrategyActivity.back() = binding.navigation.backButton.performClick()

    private fun StrategyActivity.openNextPage() {
        val page = pageTitle
        while (pageTitle == page) next()
    }

    private fun View.titleOfTip(): TextView = findViewById(designR.id.tv_tip_title)

    private fun View.textOfTip(): String = findViewById<TextView>(designR.id.tv_tip_content).string

    @Test
    fun `Next and Back lead through the steps`() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.pageTitle shouldBe "Pointing"
            activity.binding.toolbarLayout.collapsedSubtitle
                .shouldBeNull()
            activity.label shouldBe "Look for"
            activity.step shouldBe "A number whose places in a block all lie in one row or one column."
            activity.binding.step.progress.max shouldBe 5
            activity.binding.step.progress.progress shouldBe 1
            activity.backLabel shouldBe "Previous strategy\nNaked Single"
            activity.nextLabel shouldBe "Next"

            activity.next()
            activity.label shouldBe "Step 2 of 5"
            activity.step shouldBe "This block still needs an 8."
            activity.binding.step.progress.progress shouldBe 2
            activity.backLabel shouldBe "Back"
            activity.next()
            activity.step shouldBe "It fits only into the two cells with the filled spot. Both lie in the same column."
            activity.next()
            activity.step shouldBe "One of them gets the 8. So no other cell of the column can have it. The crossed-out 8s go."
            activity.binding.step.tip.isVisible
                .shouldBeFalse()
            activity.next()
            activity.step shouldBe "Done. No number yet, but it helps: the fourth row now has only one place for the 8."
            activity.label shouldBe "Step 5 of 5"
            activity.nextLabel shouldBe "Next strategy\nClaiming"

            activity.back()
            activity.label shouldBe "Step 4 of 5"
        }

    @Test
    fun `only the last step gives the tip`() =
        onPage(StrategyPage.POINTING) { activity ->
            repeat(4) { activity.next() }

            val tip = activity.binding.step.tip
            tip.isVisible.shouldBeTrue()
            tip.titleOfTip().string shouldBe "Tip"
            tip.textOfTip() shouldBe "Three places in one line work just as well as two."
            ViewCompat.isAccessibilityHeading(tip.titleOfTip()).shouldBeTrue()
        }

    @Test
    fun `the board follows the step and takes no taps`() =
        onPage(StrategyPage.POINTING) { activity ->
            val board = activity.binding.board
            board.onCellClick.shouldBeNull()
            board.isFocusable.shouldBeFalse()
            board.render shouldBe StrategyPage.POINTING.example.render(1)

            activity.next()

            board.render shouldBe StrategyPage.POINTING.example.render(0)
        }

    @Test
    fun `the text shows before the engine has found the step`() {
        val engine = StandardTestDispatcher()
        testDispatchers.default.redirectTo(engine)
        onPage(StrategyPage.POINTING) { activity ->
            activity.label shouldBe "Look for"
            activity.binding.board.render
                .shouldBeNull()

            engine.scheduler.advanceUntilIdle()
            idleMainLooper()

            activity.binding.board.render shouldBe StrategyPage.POINTING.example.render(1)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a page recreated before the engine has found the step shows the board at rest`() {
        val engine = StandardTestDispatcher()
        testDispatchers.default.redirectTo(engine)
        launch(StrategyPage.POINTING) { scenario ->
            scenario.recreate()
            scenario.onActivity { activity ->
                activity.label shouldBe "Look for"
                activity.binding.board.render
                    .shouldBeNull()

                engine.scheduler.advanceUntilIdle()
                activity.settle()

                activity.binding.board.render shouldBe StrategyPage.POINTING.example.render(1)
                activity.marksMove().shouldBeFalse()
            }
        }
    }

    @Test
    fun `each step is announced once`() =
        launch(StrategyPage.POINTING) { scenario ->
            var changes = 0
            scenario.onActivity { activity ->
                activity.binding.step.text
                    .doAfterTextChanged { changes++ }
                ViewCompat.getAccessibilityLiveRegion(activity.binding.step.text) shouldBe
                    ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE
                activity.next()
                changes shouldBe 1
            }

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity { activity ->
                changes shouldBe 1
                activity.back()
                changes shouldBe 2
                activity.back()
                changes shouldBe 3
            }
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun `each step text comes into view with the largest font in landscape`() {
        RuntimeEnvironment.setFontScale(2f)
        shouldShowEachStepText()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun `each step text comes into view on a small phone`() = shouldShowEachStepText()

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun `each step text comes into view with the largest font on a small phone`() {
        RuntimeEnvironment.setFontScale(2f)
        shouldShowEachStepText()
    }

    private fun shouldShowEachStepText() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.showNavigationBar()
            activity.settle()
            activity.binding.pageScroll.scrollY shouldBe 0

            repeat(4) {
                activity.next()
                activity.settle()
                activity.shouldShowStepText()
            }
            activity.binding.pageScroll.scrollTo(0, 0)
            activity.back()
            activity.settle()
            activity.shouldShowStepText()
        }

    private fun shouldShowTheStepAfter(change: () -> Unit) =
        launch(StrategyPage.UNIQUE_RECTANGLE_1) { scenario ->
            scenario.onActivity { activity ->
                activity.settle()
                repeat(3) { activity.next() }
                activity.settle()
                activity.binding.pageScroll.scrollY shouldBeGreaterThan 0
                activity.shouldShowStepText()
            }

            change()
            scenario.recreate()

            scenario.onActivity { activity ->
                activity.settle()
                activity.label shouldBe "Step 4 of 5"
                activity.shouldShowStepText()
            }
        }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-hdpi")
    fun `a rotation keeps the step text in view`() = shouldShowTheStepAfter { RuntimeEnvironment.setQualifiers("w640dp-h360dp-land") }

    /** Recreates the page at [scrollTo], in the same layout without other [qualifiers]. Returns the scroll positions around it. */
    private fun ActivityScenario<StrategyActivity>.recreateAt(
        qualifiers: String = "+night",
        scrollTo: StrategyActivity.() -> Int,
    ): Pair<Int, Int> {
        var before = 0
        var after = 0
        onActivity { activity ->
            activity.settle()
            activity.binding.pageScroll.scrollTo(0, activity.scrollTo())
            before = activity.binding.pageScroll.scrollY
        }
        RuntimeEnvironment.setQualifiers(qualifiers)
        recreate()
        onActivity { activity ->
            activity.settle()
            after = activity.binding.pageScroll.scrollY
        }
        return before to after
    }

    private val StrategyActivity.pageEnd: Int
        get() = with(binding.pageScroll) { getChildAt(0).height - height }

    private fun ActivityScenario<StrategyActivity>.goOn(steps: Int) =
        onActivity { activity ->
            activity.settle()
            repeat(steps) { activity.next() }
            activity.settle()
        }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-hdpi")
    fun `a change to dark mode keeps the scroll position`() =
        launch(StrategyPage.UNIQUE_RECTANGLE_1) { scenario ->
            scenario.goOn(steps = 3)

            val (before, after) = scenario.recreateAt { pageEnd - 10 }

            before shouldBeGreaterThan 0
            after shouldBe before
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-hdpi")
    fun `a change to dark mode leaves the reader at the tip`() {
        RuntimeEnvironment.setFontScale(2f)
        launch(StrategyPage.POINTING) { scenario ->
            scenario.goOn(steps = 4)

            val (before, after) = scenario.recreateAt { pageEnd }

            after shouldBe before
            scenario.onActivity { activity ->
                activity.topInPage(activity.binding.step.text) + activity.binding.step.text.height shouldBeLessThan after
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h400dp-port-hdpi")
    fun `a recreated page shows the text where neither it nor the tip was in view`() =
        launch(StrategyPage.POINTING) { scenario ->
            scenario.goOn(steps = 1)

            val (before, after) = scenario.recreateAt { 0 }

            before shouldBe 0
            after shouldBeGreaterThan 0
            scenario.onActivity { it.shouldShowStepText() }
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-hdpi")
    fun `a change to dark mode leaves the reader at the note about one solution`() {
        RuntimeEnvironment.setFontScale(2f)
        launch(StrategyPage.UNIQUE_RECTANGLE_1) { scenario ->
            val (before, after) = scenario.recreateAt { pageEnd }

            before shouldBeGreaterThan 0
            after shouldBe before
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h400dp-port-hdpi")
    fun `a recreated page shows the text where only the top of the step was in view`() =
        launch(StrategyPage.POINTING) { scenario ->
            scenario.goOn(steps = 1)

            scenario.recreateAt { topInPage(binding.step.root) - binding.pageScroll.height + 5 }

            scenario.onActivity { it.shouldShowStepText() }
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-hdpi")
    fun `a rotation to upright shows the board with the text where both fit`() =
        launch(StrategyPage.UNIQUE_RECTANGLE_1) { scenario ->
            scenario.goOn(steps = 3)

            val (before, _) = scenario.recreateAt("w411dp-h731dp-port") { pageEnd }

            before shouldBeGreaterThan 0
            scenario.onActivity { activity ->
                activity.topInPage(activity.binding.board) shouldBeInRange activity.shownPart()
                activity.shouldShowStepText()
            }
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-hdpi")
    fun `a rotation to upright keeps to the text where the board does not fit`() =
        launch(StrategyPage.UNIQUE_RECTANGLE_1) { scenario ->
            scenario.goOn(steps = 3)

            scenario.recreateAt("w360dp-h400dp-port") { 0 }

            scenario.onActivity { it.shouldShowStepText() }
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-hdpi")
    fun `a recreated page lets the reader go on and scroll`() {
        RuntimeEnvironment.setFontScale(2f)
        launch(StrategyPage.POINTING) { scenario ->
            scenario.goOn(steps = 3)
            scenario.recreateAt { 0 }
            scenario.goOn(steps = 1)
            scenario.onActivity { activity ->
                activity.binding.pageScroll.scrollTo(0, activity.pageEnd)
                val atTip = activity.binding.pageScroll.scrollY

                activity.showNavigationBar()

                activity.binding.pageScroll.scrollY shouldBe atTip
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-hdpi")
    fun `a recreated page stays where the reader scrolls before its height settles`() =
        launch(StrategyPage.UNIQUE_RECTANGLE_1) { scenario ->
            scenario.goOn(steps = 3)
            scenario.recreateAt { pageEnd }
            scenario.onActivity { activity ->
                activity.binding.pageScroll.scrollTo(0, 0)

                activity.showNavigationBar()

                activity.binding.pageScroll.scrollY shouldBe 0
            }
        }

    private fun StrategyActivity.shouldShowStepText() {
        val text = binding.step.text
        val top = topInPage(text)
        top shouldBeInRange shownPart()
        if (text.height <= binding.pageScroll.height) top + text.height shouldBeInRange shownPart()
    }

    @Test
    @Config(qualifiers = "w411dp-h720dp-port-xhdpi")
    fun `the board stays in view with the step text where both fit`() =
        onPage(StrategyPage.UNIQUE_RECTANGLE_1) { activity ->
            activity.showNavigationBar()
            repeat(3) { activity.next() }
            activity.settle()
            with(activity.binding.pageScroll) { scrollTo(0, getChildAt(0).height - height) }
            activity.topInPage(activity.binding.board) shouldBeLessThan activity.shownPart().first

            activity.next()
            activity.settle()

            activity.topInPage(activity.binding.board) shouldBeInRange activity.shownPart()
            activity.shouldShowStepText()
        }

    private fun StrategyActivity.topInPage(view: View): Int =
        Rect().also { binding.pageScroll.offsetDescendantRectToMyCoords(view, it) }.top

    private fun StrategyActivity.shownPart(): IntRange = with(binding.pageScroll) { scrollY..scrollY + height }

    /** Robolectric draws no frames, so the scroll position of an ended scroll needs a call. */
    private fun StrategyActivity.settle() {
        shadowOf(mainLooper).idleFor(1, TimeUnit.SECONDS)
        binding.pageScroll.computeScroll()
    }

    @Test
    fun `the board tells TalkBack its marked cells`() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.next()
            val board = activity.binding.board
            val look = board.contentDescription.toString()
            look shouldStartWith "Sudoku board, 9 by 9. Row 1, column 7, 6, given. "
            look shouldEndWith "Row 3, column 9, empty, notes 7, 8"

            activity.next()
            board.contentDescription shouldBe
                "Sudoku board, 9 by 9. Row 1, column 9, empty, notes 7, 8, reason. Row 3, column 9, empty, notes 7, 8, reason"

            activity.next()
            board.contentDescription shouldBe
                "Sudoku board, 9 by 9. Row 1, column 9, empty, notes 7, 8, reason. Row 3, column 9, empty, notes 7, 8, reason. " +
                "Row 4, column 9, empty, notes 3, 8, 8 goes away. Row 6, column 9, empty, notes 2, 3, 6, 8, 8 goes away"

            activity.next()
            board.contentDescription shouldBe
                "Sudoku board, 9 by 9. Row 4, column 9, empty, notes 3, changed. Row 6, column 9, empty, notes 2, 3, 6, changed"
        }

    @Test
    fun `the board tells TalkBack where the number goes`() =
        onPage(StrategyPage.FULL_HOUSE) { activity ->
            activity.next()
            activity.next()
            activity.binding.board.contentDescription
                .toString() shouldContain "Row 4, column 3, empty, target"

            activity.next()
            activity.binding.board.contentDescription shouldBe "Sudoku board, 9 by 9. Row 4, column 3, 7, changed"
        }

    @Test
    fun `the last step opens the next page at its first step`() =
        onPage(StrategyPage.HIDDEN_SINGLE) { activity ->
            activity.showNavigationBar()
            activity.openNextPage()

            activity.pageTitle shouldBe "Naked Single"
            ViewCompat.getAccessibilityPaneTitle(activity.binding.content) shouldBe "Naked Single"
            activity.label shouldBe "Look for"
            activity.binding.pageScroll.scrollY shouldBe 0
        }

    @Test
    fun `the first step opens the page before at its first step`() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.back()

            activity.pageTitle shouldBe "Naked Single"
            activity.label shouldBe "Look for"
            activity.backLabel shouldBe "Previous strategy\nHidden Single"
        }

    @Test
    fun `the first page has no way back and the last one ends with Done`() {
        onPage(StrategyPage.entries.first()) { activity ->
            activity.binding.navigation.backButton.isVisible
                .shouldBeFalse()
            activity.next()
            activity.binding.navigation.backButton.isVisible
                .shouldBeTrue()
        }
        onPage(StrategyPage.entries.last()) { activity ->
            while (activity.nextLabel == "Next") activity.next()
            activity.nextLabel shouldBe "Done"
            activity.isFinishing.shouldBeFalse()

            activity.next()

            activity.isFinishing.shouldBeTrue()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `new marks enter when the page goes on and stand still when it goes back`() =
        launch(StrategyPage.POINTING) { scenario ->
            scenario.onActivity { activity ->
                activity.settle()
                activity.marksMove().shouldBeTrue()
                repeat(2) {
                    activity.next()
                    activity.marksMove().shouldBeTrue()
                }
                activity.back()
                activity.marksMove().shouldBeFalse()
                activity.next()
                activity.marksMove().shouldBeTrue()
            }

            scenario.recreate()

            scenario.onActivity { activity ->
                activity.settle()
                activity.marksMove().shouldBeFalse()
            }
        }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `without animations the marks stand still`() {
        settings.animationsEnabled = false
        onPage(StrategyPage.POINTING) { activity ->
            activity.settle()
            activity.next()
            activity.marksMove().shouldBeFalse()
        }
    }

    private fun StrategyActivity.marksMove(): Boolean {
        val before = binding.board.drawToBitmap()
        shadowOf(mainLooper).idleFor(500, TimeUnit.MILLISECONDS)
        return !binding.board.drawToBitmap().sameAs(before)
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun `the next page starts at the top while the last scene still scrolls`() {
        RuntimeEnvironment.setFontScale(2f)
        onPage(StrategyPage.POINTING) { activity ->
            activity.showNavigationBar()
            activity.settle()
            repeat(4) { activity.next() }
            idleMainLooper()

            activity.next()
            activity.settle()

            activity.binding.pageScroll.scrollY shouldBe 0
        }
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun `the next page starts at the top after a scroll has ended`() {
        RuntimeEnvironment.setFontScale(2f)
        onPage(StrategyPage.POINTING) { activity ->
            activity.showNavigationBar()
            activity.settle()
            repeat(4) { activity.next() }
            activity.settle()
            activity.binding.pageScroll.scrollY shouldBeGreaterThan 0

            activity.next()
            activity.settle()

            activity.binding.pageScroll.scrollY shouldBe 0
        }
    }

    @Test
    fun `a scene without a step names its marked cells`() =
        onPage(StrategyPage.LINKS) { activity ->
            repeat(5) { activity.next() }

            activity.binding.board.contentDescription
                .toString() shouldBe
                "Sudoku board, 9 by 9. Row 3, column 1, empty, notes 4, 7, 7 filled. Row 9, column 5, empty, notes 5, 7, 7 outlined"
        }

    @Test
    fun `only the strategies for one solution say that they need it`() =
        onPage(StrategyPage.XY_CHAIN) { activity ->
            activity.binding.step.oneSolution.isVisible
                .shouldBeFalse()

            activity.openNextPage()

            activity.pageTitle shouldBe "Unique Rectangle"
            val oneSolution = activity.binding.step.oneSolution
            oneSolution.isVisible.shouldBeTrue()
            oneSolution.titleOfTip().string shouldBe "Needs exactly one solution"
            ViewCompat.isAccessibilityHeading(oneSolution.titleOfTip()).shouldBeTrue()

            activity.next()

            oneSolution.isVisible.shouldBeFalse()
        }

    @Test
    fun `without a page the first one opens`() = onPage(page = null) { activity -> activity.pageTitle shouldBe "Full House" }

    @Test
    fun `a rotation keeps the page and the step`() =
        launch(StrategyPage.POINTING) { scenario ->
            scenario.onActivity { activity ->
                activity.openNextPage()
                activity.next()
            }

            RuntimeEnvironment.setQualifiers("+land")
            scenario.recreate()

            scenario.onActivity { activity ->
                activity.pageTitle shouldBe "Claiming"
                activity.label shouldBe "Step 2 of 5"
            }
        }

    @Test
    fun `a resting page has no enabled back callback`() =
        onPage(StrategyPage.POINTING) { activity ->
            idleMainLooper()
            activity.onBackPressedDispatcher.hasEnabledCallbacks().shouldBeFalse()
        }

    @Test
    @Config(qualifiers = "+de")
    fun `German shows the English name below its own`() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.pageTitle shouldBe "Zeigendes Paar"
            activity.binding.toolbarLayout.collapsedSubtitle
                .toString() shouldBe "Pointing"
        }

    @Test
    @Config(qualifiers = "de-w320dp-h640dp-port-xhdpi")
    fun `German with the largest font keeps the buttons whole in portrait`() = shouldKeepTheButtons()

    @Test
    @Config(qualifiers = "de-w640dp-h360dp-land-xhdpi")
    fun `German with the largest font keeps the buttons whole in landscape`() = shouldKeepTheButtons()

    private fun shouldKeepTheButtons() {
        RuntimeEnvironment.setFontScale(2f)
        onPage(StrategyPage.HIDDEN_SINGLE) { activity ->
            activity.showNavigationBar()

            activity.binding.navigation.nextButton.top shouldBeLessThan activity.binding.navigation.backButton.top
            activity.binding.navigation.root
                .bottomInWindow() shouldBeLessThanOrEqual activity.page.height - NAVIGATION_BAR_HEIGHT
            activity.binding.navigation.root.descendants
                .filterIsInstance<TextView>()
                .forEach { it.shouldNotBeCut() }
            activity.binding.pageScroll.height shouldBeGreaterThan 0
            activity.binding.board.height shouldBeGreaterThan 0

            activity.next()
            activity.settle()
            activity.binding.navigation.nextButton.top shouldBe activity.binding.navigation.backButton.top
        }
    }

    private fun TextView.shouldNotBeCut() {
        val layout = layout.shouldNotBeNull()
        (0 until layout.lineCount).sumOf { layout.getEllipsisCount(it) } shouldBe 0
        layout.height shouldBeLessThanOrEqual height - compoundPaddingTop - compoundPaddingBottom
    }
}
