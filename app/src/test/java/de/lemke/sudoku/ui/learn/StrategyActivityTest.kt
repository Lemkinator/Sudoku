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
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.ui.NAVIGATION_BAR_HEIGHT
import de.lemke.sudoku.ui.bottomInWindow
import de.lemke.sudoku.ui.page
import de.lemke.sudoku.ui.showNavigationBar
import io.kotest.assertions.withClue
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import dev.oneuiproject.oneui.design.R as designR

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class StrategyActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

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

    private val StrategyActivity.scene: String get() = binding.explanation.sceneText.string

    private val StrategyActivity.progress: String get() = binding.navigation.progress.string

    private fun StrategyActivity.next() = binding.navigation.nextButton.performClick()

    private fun StrategyActivity.back() = binding.navigation.backButton.performClick()

    /** `CardItemView` registers its click listener on the inner container, so a click on the card itself reaches no listener. */
    private fun StrategyActivity.openNextPage() =
        binding.explanation.nextPage
            .findViewById<View>(designR.id.cardview_container)
            .performClick()

    @Test
    fun `Next and Back lead through the scenes`() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.pageTitle shouldBe "Pointing"
            activity.binding.toolbarLayout.collapsedSubtitle
                .shouldBeNull()
            activity.binding.lookForText.string shouldBe "A number whose places in a block all lie in one row or one column."
            activity.binding.explanation.tipText.string shouldBe "Three places in one line work just as well as two."
            activity.scene shouldBe "This block still needs an 8."
            activity.progress shouldBe "1 of 4"
            activity.binding.navigation.backButton.isEnabled
                .shouldBeFalse()

            activity.next()
            activity.scene shouldBe "It fits only into the two cells with the filled spot. Both lie in the same column."
            activity.binding.navigation.backButton.isEnabled
                .shouldBeTrue()
            activity.next()
            activity.scene shouldBe "One of them gets the 8. So no other cell of the column can have it. The crossed-out 8s go."
            activity.binding.navigation.nextButton.isEnabled
                .shouldBeTrue()
            activity.next()
            activity.scene shouldBe "Done. No number yet, but it helps: the fourth row now has only one place for the 8."
            activity.progress shouldBe "4 of 4"
            activity.binding.navigation.nextButton.isEnabled
                .shouldBeFalse()

            activity.back()
            activity.progress shouldBe "3 of 4"
        }

    @Test
    fun `the board follows the scene and takes no taps`() =
        onPage(StrategyPage.POINTING) { activity ->
            val board = activity.binding.board
            board.onCellClick.shouldBeNull()
            board.isFocusable.shouldBeFalse()
            board.render shouldBe StrategyPage.POINTING.example.render(0)

            activity.next()

            board.render shouldBe StrategyPage.POINTING.example.render(1)
        }

    @Test
    fun `each scene is announced once`() =
        launch(StrategyPage.POINTING) { scenario ->
            var changes = 0
            scenario.onActivity { activity ->
                activity.binding.explanation.sceneText
                    .doAfterTextChanged { changes++ }
                ViewCompat.getAccessibilityLiveRegion(activity.binding.explanation.sceneText) shouldBe
                    ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE
                activity.next()
                changes shouldBe 1
            }

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity { activity ->
                changes shouldBe 1
                activity.openNextPage()
                changes shouldBe 2
            }
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun `each scene text comes into view with the largest font in landscape`() {
        RuntimeEnvironment.setFontScale(2f)
        shouldShowEachSceneText()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun `each scene text comes into view on a small phone`() = shouldShowEachSceneText()

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun `each scene text comes into view with the largest font on a small phone`() {
        RuntimeEnvironment.setFontScale(2f)
        shouldShowEachSceneText()
    }

    private fun shouldShowEachSceneText() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.showNavigationBar()
            activity.settle()
            activity.binding.pageScroll.scrollY shouldBe 0

            repeat(3) {
                activity.next()
                activity.settle()
                activity.shouldShowSceneText()
            }
            activity.binding.pageScroll.scrollTo(0, 0)
            activity.back()
            activity.settle()
            activity.shouldShowSceneText()
        }

    private fun shouldShowTheSceneAfter(change: () -> Unit) =
        launch(StrategyPage.EMPTY_RECTANGLE) { scenario ->
            scenario.onActivity { activity ->
                activity.settle()
                activity.next()
                activity.settle()
                activity.shouldShowSceneText()
            }

            change()
            scenario.recreate()

            scenario.onActivity { activity ->
                activity.settle()
                activity.progress shouldStartWith "2 of "
                activity.shouldShowSceneText()
            }
        }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-hdpi")
    fun `a rotation keeps the scene text in view`() = shouldShowTheSceneAfter { RuntimeEnvironment.setQualifiers("w640dp-h360dp-land") }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-hdpi")
    fun `a change to dark mode keeps the scroll position`() =
        launch(StrategyPage.EMPTY_RECTANGLE) { scenario ->
            var before = 0
            scenario.onActivity { activity ->
                activity.settle()
                activity.next()
                activity.settle()
                activity.binding.pageScroll.scrollBy(0, 10)
                before = activity.binding.pageScroll.scrollY
                before shouldBeGreaterThan 10
            }

            RuntimeEnvironment.setQualifiers("+night")
            scenario.recreate()

            scenario.onActivity { activity ->
                activity.settle()
                activity.binding.pageScroll.scrollY shouldBe before
            }
        }

    private fun StrategyActivity.shouldShowSceneText() {
        val text = binding.explanation.sceneText
        val top = topInPage(text)
        top shouldBeInRange shownPart()
        if (text.height <= binding.pageScroll.height) top + text.height shouldBeInRange shownPart()
    }

    @Test
    @Config(qualifiers = "w411dp-h731dp-port-xhdpi")
    fun `the board stays in view with the scene text where both fit`() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.showNavigationBar()
            activity.settle()
            with(activity.binding.pageScroll) { scrollTo(0, getChildAt(0).height - height) }
            activity.topInPage(activity.binding.board) shouldBeLessThan activity.shownPart().first

            activity.next()
            activity.settle()

            activity.topInPage(activity.binding.board) shouldBeInRange activity.shownPart()
            activity.shouldShowSceneText()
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
    fun `the cards below the scene keep their place`() {
        shouldKeepTheCardsInPlace()
    }

    @Test
    @Config(qualifiers = "+de-w411dp-h731dp-port-xhdpi")
    fun `the cards below the scene keep their place in German`() {
        shouldKeepTheCardsInPlace() shouldBeGreaterThan 4
    }

    @Test
    @Config(qualifiers = "+es-w360dp-h640dp-port-xhdpi")
    fun `the cards below the scene keep their place in Spanish`() {
        shouldKeepTheCardsInPlace() shouldBeGreaterThan 4
    }

    /** Walks through all pages and returns the most lines of a scene. */
    private fun shouldKeepTheCardsInPlace(): Int {
        var mostLines = 0
        onPage(StrategyPage.entries.first()) { activity ->
            StrategyPage.entries.forEach { page ->
                val places =
                    page.example.scenes.map {
                        activity.settle()
                        mostLines = maxOf(mostLines, activity.binding.explanation.sceneText.lineCount)
                        val place = activity.topInPage(activity.binding.explanation.tipTitle)
                        activity.next()
                        place
                    }
                withClue(page) { places.distinct().size shouldBe 1 }
                if (page.next != null) activity.openNextPage()
            }
        }
        return mostLines
    }

    @Test
    fun `the page reserves no more than its longest scene needs`() =
        onPage(StrategyPage.POINTING) { activity ->
            activity.settle()
            val explanation = activity.binding.explanation

            explanation.sceneSpace.childCount shouldBe 4
            explanation.sceneSpace.height shouldBe explanation.sceneText.height

            activity.openNextPage()

            explanation.sceneSpace.childCount shouldBe StrategyPage.CLAIMING.example.scenes.size
        }

    @Test
    fun `the board tells TalkBack its marked cells`() =
        onPage(StrategyPage.POINTING) { activity ->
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
                "Sudoku board, 9 by 9. Row 4, column 9, empty, notes 3. Row 6, column 9, empty, notes 2, 3, 6"
        }

    @Test
    fun `the board tells TalkBack where the number goes`() =
        onPage(StrategyPage.FULL_HOUSE) { activity ->
            activity.next()
            activity.binding.board.contentDescription
                .toString() shouldContain "Row 4, column 3, empty, target"

            activity.next()
            activity.binding.board.contentDescription shouldBe "Sudoku board, 9 by 9. Row 4, column 3, 7"
        }

    @Test
    fun `the link opens the next page at its first scene`() =
        onPage(StrategyPage.HIDDEN_SINGLE) { activity ->
            activity.showNavigationBar()
            activity.next()
            activity.binding.pageScroll.scrollTo(0, 50)
            activity.binding.explanation.nextPage.title shouldBe "Naked Single"

            activity.openNextPage()

            activity.pageTitle shouldBe "Naked Single"
            ViewCompat.getAccessibilityPaneTitle(activity.binding.content) shouldBe "Naked Single"
            activity.progress shouldBe "1 of 4"
            activity.binding.pageScroll.scrollY shouldBe 0
            activity.binding.explanation.nextPage.title shouldBe "Pointing"
        }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun `the next page starts at the top while the last scene still scrolls`() {
        RuntimeEnvironment.setFontScale(2f)
        onPage(StrategyPage.POINTING) { activity ->
            activity.showNavigationBar()
            activity.settle()
            activity.next()
            idleMainLooper()

            activity.openNextPage()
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
            activity.next()
            activity.settle()
            activity.binding.pageScroll.scrollY shouldBeGreaterThan 0

            activity.openNextPage()
            activity.settle()

            activity.binding.pageScroll.scrollY shouldBe 0
        }
    }

    @Test
    fun `a scene without a step names its marked cells`() =
        onPage(StrategyPage.LINKS) { activity ->
            repeat(4) {
                activity.binding.navigation.nextButton
                    .performClick()
            }

            activity.binding.board.contentDescription
                .toString() shouldBe
                "Sudoku board, 9 by 9. Row 3, column 1, empty, notes 4, 7, 7 filled. Row 9, column 5, empty, notes 5, 7, 7 outlined"
        }

    @Test
    fun `only the strategies for one solution say that they need it`() =
        onPage(StrategyPage.XY_CHAIN) { activity ->
            activity.binding.oneSolution.root.isVisible
                .shouldBeFalse()

            activity.openNextPage()

            activity.pageTitle shouldBe "Unique Rectangle"
            activity.binding.oneSolution.root.isVisible
                .shouldBeTrue()
            activity.binding.oneSolution.oneSolutionTitle.string shouldBe "Needs exactly one solution"
            ViewCompat.isAccessibilityHeading(activity.binding.oneSolution.oneSolutionTitle).shouldBeTrue()
        }

    @Test
    fun `the last page has no link`() =
        onPage(StrategyPage.entries.last()) { activity ->
            activity.binding.explanation.nextPageCard.isVisible
                .shouldBeFalse()
        }

    @Test
    fun `without a page the first one opens`() = onPage(page = null) { activity -> activity.pageTitle shouldBe "Full House" }

    @Test
    fun `a rotation keeps the page and the scene`() =
        launch(StrategyPage.POINTING) { scenario ->
            scenario.onActivity { activity ->
                activity.openNextPage()
                activity.next()
            }

            RuntimeEnvironment.setQualifiers("+land")
            scenario.recreate()

            scenario.onActivity { activity ->
                activity.pageTitle shouldBe "Claiming"
                activity.progress shouldBe "2 of 4"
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

            activity.binding.navigation.root
                .bottomInWindow() shouldBeLessThanOrEqual activity.page.height - NAVIGATION_BAR_HEIGHT
            activity.binding.navigation.root.descendants
                .filterIsInstance<TextView>()
                .forEach { it.shouldNotBeCut() }
            activity.binding.pageScroll.height shouldBeGreaterThan 0
            activity.binding.board.height shouldBeGreaterThan 0
        }
    }

    private fun TextView.shouldNotBeCut() {
        val layout = layout.shouldNotBeNull()
        (0 until layout.lineCount).sumOf { layout.getEllipsisCount(it) } shouldBe 0
        layout.height shouldBeLessThanOrEqual height - compoundPaddingTop - compoundPaddingBottom
    }
}
