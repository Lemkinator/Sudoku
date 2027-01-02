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

package de.lemke.sudoku.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.drawToBitmap
import androidx.core.view.isVisible
import androidx.core.widget.doOnTextChanged
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.PausableDispatcher
import de.lemke.commonutils.WhileResumed
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.R
import de.lemke.sudoku.TestDispatchers
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.miniSudoku
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.board.KITE_16
import de.lemke.sudoku.ui.board.POINTING
import de.lemke.sudoku.ui.board.SEVERAL_SOLUTIONS
import de.lemke.sudoku.ui.board.TWO_SOLUTIONS
import de.lemke.sudoku.ui.game.HintText
import de.lemke.sudoku.ui.game.StackedIconButton
import de.lemke.sudoku.ui.learn.StrategyActivity
import de.lemke.sudoku.ui.learn.StrategyPage
import io.kotest.assertions.withClue
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
import org.robolectric.shadows.ShadowChoreographer

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SudokuActivityHintTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var userSettings: UserSettings

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    private val example4 = testSudoku(size = POINTING.board.size).copy(board = POINTING.board)

    /** Holds the search for a step until the test lets it go on. */
    private val search = PausableDispatcher(Dispatchers.Main, WhileResumed.RunInPlace)

    @Inject
    lateinit var testDispatchers: TestDispatchers

    @Before
    fun setup() {
        hiltRule.inject()
        testDispatchers.default.redirectTo(search)
        userSettings.bypassOobe()
        userSettings.animationsEnabled = false
    }

    @After
    fun resetDispatchersAndTouchMode() {
        testDispatchers.reset()
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
    }

    private fun launchScenario(
        sudoku: Sudoku,
        block: (ActivityScenario<SudokuActivity>) -> Unit,
    ) {
        runBlocking { saveSudoku(sudoku) }
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        val intent = Intent(context, SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, sudoku.info.id.value)
        ActivityScenario.launch<SudokuActivity>(intent).use { scenario ->
            idleMainLooper()
            block(scenario)
        }
    }

    private fun launch(
        sudoku: Sudoku = example4,
        block: (SudokuActivity) -> Unit,
    ) = launchScenario(sudoku) { it.onActivity(block) }

    private fun turnTalkBackOn() {
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).apply {
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }
    }

    private fun useKeyboard() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)

    private val SudokuActivity.hintButtons: List<StackedIconButton>
        get() = listOf(R.id.hint_button_1, R.id.hint_button_2, R.id.hint_button_3).map { findViewById<StackedIconButton>(it) }

    private fun SudokuActivity.labels(): List<String> = hintButtons.filter { it.isVisible }.map { it.text.toString() }

    private fun SudokuActivity.textOf(id: Int): String = findViewById<TextView>(id).text.toString()

    private fun SudokuActivity.title(): String = textOf(R.id.hint_title)

    private fun SudokuActivity.hintText(): String = textOf(R.id.hint_text)

    private fun SudokuActivity.openHint() {
        tapHint()
        idleMainLooper()
    }

    private fun SudokuActivity.tapPanel(label: String) {
        hintButtons.single { it.isVisible && it.text.toString() == label }.performClick()
        idleMainLooper()
    }

    private fun SudokuActivity.isPanelOpen(): Boolean = binding.hintPanel.isVisible

    private fun SudokuActivity.hintResult(): CharSequence? = ViewCompat.getStateDescription(binding.hintButton)

    /** Robolectric's `currentFocus` only returns what a test has set. */
    private fun SudokuActivity.focused(): View? = window.decorView.findFocus()

    private fun SudokuActivity.focusedLabel(): String? = (focused() as? TextView)?.text?.toString()

    @Test
    fun `the hint first says where to look`() =
        launch { activity ->
            activity.binding.hintButton.text
                .toString() shouldBe "Hint"

            activity.openHint()

            activity.isPanelOpen().shouldBeTrue()
            activity.binding.gameButtons.visibility shouldBe View.INVISIBLE
            activity.title() shouldBe "Hint"
            activity.hintText() shouldBe "Look at the marked block. No number yet, but some notes can go."
            activity.labels() shouldBe listOf("Close", "Why?")
            activity.binding.board.render
                ?.marks
                ?.area shouldBe setOf(6, 7, 8, 15, 16, 17, 24, 25, 26)
        }

    @Test
    fun `the reason names the strategy and leads back`() =
        launch { activity ->
            activity.openHint()
            activity.tapPanel("Why?")

            activity.title() shouldBe "Pointing"
            activity
                .findViewById<View>(R.id.hint_english_title)
                .isVisible
                .shouldBeFalse()
            activity.hintText() shouldBe
                "In this block, the 8 fits only into the marked cells. They share a line, so the rest of the line loses the 8. " +
                "The pale notes are missing in your notes."
            activity.labels() shouldBe listOf("Close", "Back", "Do it")

            activity.tapPanel("Back")
            activity.title() shouldBe "Hint"
        }

    @Test
    @Config(qualifiers = "+de")
    fun `a German strategy shows its English name below`() =
        launch { activity ->
            activity.openHint()
            activity.tapPanel("Warum?")

            activity.title() shouldBe "Zeigendes Paar"
            activity.textOf(R.id.hint_english_title) shouldBe "Pointing"
            activity
                .findViewById<View>(R.id.hint_english_title)
                .isVisible
                .shouldBeTrue()
        }

    @Test
    fun `a removal leads to the next step and to its number`() =
        launch { activity ->
            activity.openHint()
            activity.tapPanel("Why?")
            activity.tapPanel("Do it")

            activity.hintText() shouldBe "These notes are gone. No number yet."
            activity.labels() shouldBe listOf("Done", "Next step")
            activity.binding.board.render
                ?.ringed shouldBe setOf(35, 53)

            activity.tapPanel("Next step")
            activity.labels() shouldBe listOf("Close", "Why?")
            activity.tapPanel("Why?")
            activity.tapPanel("Do it")

            activity.hintText() shouldBe "The 8 is in."
            activity.labels() shouldBe listOf("Done")
            activity.binding.board.render
                ?.ringed shouldBe setOf(33)
            activity.tapPanel("Done")
            activity.binding.board.render
                ?.marks
                .shouldBeNull()
            activity.isPanelOpen().shouldBeFalse()
            activity.binding.gameButtons.isVisible
                .shouldBeTrue()
        }

    @Test
    fun `the button is off while the next step is searched`() =
        launch { activity ->
            activity.openHint()
            activity.tapPanel("Why?")
            activity.tapPanel("Do it")
            val next = activity.hintButtons[1]
            next.isEnabled.shouldBeTrue()

            search.pause()
            activity.tapPanel("Next step")
            next.isEnabled.shouldBeFalse()
            search.resume()
            idleMainLooper()

            activity.labels() shouldBe listOf("Close", "Why?")
        }

    @Test
    fun `a move during the search drops the hint`() =
        launch { activity ->
            search.pause()
            activity.openHint()
            activity.isPanelOpen().shouldBeFalse()
            activity.viewModel.onMove(BoardMove.ToggleNote(35, 3))
            search.resume()
            idleMainLooper()

            activity.isPanelOpen().shouldBeFalse()
            activity.sudoku.info.hintsUsed shouldBe 0
        }

    private fun SudokuActivity.searchUntilItShows() {
        search.pause()
        tapHint()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(299))
        shouldNotSearch()
        tapHint()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1))
        shouldSearch()
    }

    private fun whileSearching(block: (SudokuActivity) -> Unit) =
        launch { activity ->
            activity.searchUntilItShows()
            block(activity)
            search.resume()
            idleMainLooper()
        }

    private fun SudokuActivity.shouldSearch() {
        hintState() shouldBe "Searching. Tap again to cancel."
        runningArc()
    }

    /** The animation waits for its first frame, and Robolectric draws none. */
    private fun SudokuActivity.runningArc(): Animatable {
        hintIcon().draw(Canvas(createBitmap(24, 24)))
        return hintIcon().shouldBeInstanceOf<Animatable>().also { it.isRunning.shouldBeTrue() }
    }

    /** Holds the frames back, because Robolectric runs an endless animation to an end as soon as the looper is idle. */
    private fun Animatable.shouldStopBy(change: () -> Unit) {
        ShadowChoreographer.setPaused(true)
        try {
            idleMainLooper()
            isRunning.shouldBeTrue()
            change()
            idleMainLooper()
            isRunning.shouldBeFalse()
        } finally {
            ShadowChoreographer.setPaused(false)
        }
    }

    private fun SudokuActivity.hintState(): String? = ViewCompat.getStateDescription(binding.hintButton)?.toString()

    private fun SudokuActivity.hintIcon(): Drawable = binding.hintButton.compoundDrawables[1]

    private fun SudokuActivity.shouldNotSearch() {
        hintState().shouldBeNull()
        (hintIcon() is Animatable).shouldBeFalse()
        ViewCompat.getAccessibilityLiveRegion(binding.hintButton) shouldBe ViewCompat.ACCESSIBILITY_LIVE_REGION_NONE
    }

    @Test
    fun `a long search shows on the button until the hint opens`() =
        whileSearching { activity ->
            ViewCompat.getAccessibilityLiveRegion(activity.binding.hintButton) shouldBe ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE
            activity.runningArc().shouldStopBy { search.resume() }
            idleMainLooper()
            activity.isPanelOpen().shouldBeTrue()
            activity.shouldNotSearch()
        }

    @Test
    fun `the state of a search stays while the game goes on`() =
        whileSearching { activity ->
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
            activity.hintState() shouldBe "Searching. Tap again to cancel."
        }

    private fun shouldCancelBy(cancel: SudokuActivity.() -> Unit) =
        whileSearching { activity ->
            activity.runningArc().shouldStopBy { activity.cancel() }
            idleMainLooper()
            activity.shouldNotSearch()
            search.resume()
            idleMainLooper()

            activity.isPanelOpen().shouldBeFalse()
            activity.isFinishing.shouldBeFalse()
            activity.sudoku.info.hintsUsed shouldBe 0
            activity.openHint()
            activity.isPanelOpen().shouldBeTrue()
        }

    @Test
    fun `a second tap cancels a search that shows`() = shouldCancelBy { tapHint() }

    @Test
    fun `Back cancels a search that shows`() = shouldCancelBy { onBackPressedDispatcher.onBackPressed() }

    @Test
    fun `leaving the screen stops the arc and the way back starts it again`() =
        launchScenario(example4) { scenario ->
            lateinit var arc: Animatable
            scenario.onActivity { activity ->
                activity.searchUntilItShows()
                arc = activity.runningArc()
            }

            arc.shouldStopBy { scenario.moveToState(Lifecycle.State.CREATED) }

            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()
            scenario.onActivity { it.shouldSearch() }
        }

    @Test
    fun `a recreated screen still shows the search`() =
        launchScenario(example4) { scenario ->
            scenario.onActivity { it.searchUntilItShows() }

            scenario.recreate()
            idleMainLooper()
            scenario.onActivity { it.shouldSearch() }
            search.resume()
            idleMainLooper()
            scenario.onActivity { activity ->
                activity.isPanelOpen().shouldBeTrue()
                activity.shouldNotSearch()
            }
        }

    @Test
    fun `a hint found during a pause opens once and counts once`() =
        launchScenario(example4) { scenario ->
            scenario.onActivity { it.searchUntilItShows() }
            scenario.moveToState(Lifecycle.State.CREATED)
            search.resume()
            idleMainLooper()

            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()
            scenario.onActivity { activity ->
                activity.resumeGame()
                activity.isPanelOpen().shouldBeTrue()
                activity.shouldNotSearch()
                activity.sudoku.info.hintsUsed shouldBe 1
                activity.tapPanel("Close")
            }

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()
            scenario.onActivity { activity ->
                activity.isPanelOpen().shouldBeFalse()
                activity.sudoku.info.hintsUsed shouldBe 1
            }
        }

    @Test
    fun `a move ends the sign of the search`() =
        whileSearching { activity ->
            activity.viewModel.onMove(BoardMove.ToggleNote(35, 3))
            idleMainLooper()
            activity.shouldNotSearch()
        }

    @Test
    fun `a wrong number gets the ring and can be deleted`() =
        launch(miniSudoku()) { activity ->
            activity.viewModel.onMove(BoardMove.Enter(5, 2))
            idleMainLooper()

            activity.openHint()
            activity.hintText() shouldBe "One number is wrong. Delete it first."
            activity.labels() shouldBe listOf("Close", "Delete number")
            activity.binding.board.render
                ?.ringed shouldBe setOf(5)

            activity.tapPanel("Delete number")
            activity.isPanelOpen().shouldBeFalse()
            activity.hintResult() shouldBe "Row 2, column 2, empty"
            activity.sudoku.board[5]
                .value
                .shouldBeNull()
        }

    @Test
    fun `without an explanation the hint offers to fill in a cell`() =
        launch(TWO_SOLUTIONS) { activity ->
            activity.openHint()
            activity.hintText() shouldBe "I cannot explain this one. Shall I fill in a cell?"
            activity.labels() shouldBe listOf("Close", "Fill in")

            activity.tapPanel("Fill in")
            activity.labels() shouldBe listOf("Done")
        }

    @Test
    fun `the panel has a pane title and a heading that its live text never repeats`() =
        launch { activity ->
            val title = activity.findViewById<View>(R.id.hint_title)
            val text = activity.findViewById<View>(R.id.hint_text)
            ViewCompat.isAccessibilityHeading(title).shouldBeTrue()
            title.accessibilityLiveRegion shouldBe View.ACCESSIBILITY_LIVE_REGION_NONE
            text.accessibilityLiveRegion shouldBe View.ACCESSIBILITY_LIVE_REGION_POLITE

            activity.openHint()
            ViewCompat.getAccessibilityPaneTitle(activity.binding.hintPanel) shouldBe "Hint"
            activity.hintText() shouldNotContain "Hint"

            activity.tapPanel("Why?")
            ViewCompat.getAccessibilityPaneTitle(activity.binding.hintPanel) shouldBe "Pointing"
            activity.hintText() shouldNotContain "Pointing"
        }

    @Test
    fun `a closed hint tells the changed cell until the board changes again`() =
        launch { activity ->
            val button = activity.binding.hintButton
            activity.openHint()
            activity.tapPanel("Why?")
            activity.tapPanel("Do it")
            activity.tapPanel("Done")
            activity.hintResult() shouldBe
                "Row 4, column 9, empty, notes 3, 8 goes away. Row 6, column 9, empty, notes 2, 3, 6, 8 goes away"
            button.accessibilityLiveRegion shouldBe View.ACCESSIBILITY_LIVE_REGION_POLITE

            activity.openHint()
            activity.hintResult().shouldBeNull()
            activity.tapPanel("Why?")
            activity.tapPanel("Do it")
            activity.tapPanel("Done")
            activity.hintResult() shouldBe "Row 4, column 7, 8, hint"

            activity.viewModel.onMove(BoardMove.ToggleNote(35, 3))
            idleMainLooper()
            activity.hintResult().shouldBeNull()
            button.accessibilityLiveRegion shouldBe View.ACCESSIBILITY_LIVE_REGION_NONE
        }

    @Test
    fun `a closed hint that changed nothing tells nothing and is read again when it opens again`() =
        launch { activity ->
            activity.openHint()
            val text = activity.hintText()
            activity.tapPanel("Close")
            activity.hintResult().shouldBeNull()
            activity.hintText() shouldBe ""

            activity.openHint()
            activity.hintText() shouldBe text
        }

    @Test
    fun `the keyboard stays on the button that goes on and returns to the hint button`() {
        useKeyboard()
        launch { activity ->
            activity.binding.hintButton
                .requestFocus()
                .shouldBeTrue()

            activity.openHint()
            activity.focusedLabel() shouldBe "Why?"
            activity.tapPanel("Why?")
            activity.focusedLabel() shouldBe "Do it"
            activity.tapPanel("Do it")
            activity.focusedLabel() shouldBe "Next step"

            search.pause()
            activity.tapPanel("Next step")
            activity.focusedLabel() shouldBe "Done"
            search.resume()
            idleMainLooper()
            activity.focusedLabel() shouldBe "Why?"

            activity.tapPanel("Close")
            activity.focused() shouldBe activity.binding.hintButton
        }
    }

    @Test
    fun `a hint opened by key leaves the keyboard on the board`() {
        useKeyboard()
        launch { activity ->
            activity.binding.board
                .requestFocus()
                .shouldBeTrue()

            activity.openHint()
            activity.focused() shouldBe activity.binding.board
            activity.tapPanel("Close")
            activity.focused() shouldBe activity.binding.board
        }
    }

    @Test
    fun `with TalkBack the hint also says where`() {
        turnTalkBackOn()
        launch { activity ->
            activity.openHint()
            activity.hintText() shouldBe
                "Look at the marked block. No number yet, but some notes can go. Block, rows 1 to 3, columns 7 to 9."
        }
    }

    @Test
    fun `each stage sets its text once, however long the game runs`() =
        launch { activity ->
            val texts = mutableListOf<String>()
            val text = activity.findViewById<TextView>(R.id.hint_text)
            text.doOnTextChanged { changed, _, _, _ -> texts += changed.toString() }

            activity.openHint()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            activity.tapPanel("Why?")
            activity.tapPanel("Do it")
            activity.tapPanel("Next step")

            texts.map { it.substringBefore('.') } shouldBe
                listOf(
                    "Look at the marked block",
                    "In this block, the 8 fits only into the marked cells",
                    "These notes are gone",
                    "Look at the marked row",
                )
        }

    @Test
    fun `back closes only the hint`() =
        launch { activity ->
            activity.onBackPressedDispatcher
                .hasEnabledCallbacks()
                .shouldBeFalse()
            activity.openHint()

            activity.onBackPressedDispatcher.onBackPressed()
            idleMainLooper()

            activity.isPanelOpen().shouldBeFalse()
            activity.isFinishing.shouldBeFalse()
            activity.onBackPressedDispatcher
                .hasEnabledCallbacks()
                .shouldBeFalse()
        }

    @Test
    fun `a rotation keeps the stage`() =
        launchScenario(example4) { scenario ->
            scenario.onActivity {
                it.openHint()
                it.tapPanel("Why?")
            }

            RuntimeEnvironment.setQualifiers("+land")
            scenario.recreate()
            idleMainLooper()

            scenario.onActivity {
                it.title() shouldBe "Pointing"
                it.labels() shouldBe listOf("Close", "Back", "Do it")
            }
        }

    private fun SudokuActivity.boardPicture(): Bitmap = binding.board.drawToBitmap()

    /** Whether the marks change within half a breath. */
    private fun SudokuActivity.marksMove(): Boolean {
        val before = boardPicture()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        return !boardPicture().sameAs(before)
    }

    @Test
    fun `the marks move when the hint goes on and stand still when it goes back`() {
        userSettings.animationsEnabled = true
        launchScenario(example4) { scenario ->
            scenario.onActivity { activity ->
                activity.openHint()
                activity.marksMove().shouldBeTrue()
                activity.tapPanel("Why?")
                activity.marksMove().shouldBeTrue()
                activity.tapPanel("Back")
                activity.marksMove().shouldBeFalse()
                activity.tapPanel("Why?")
                activity.tapPanel("Do it")
                activity.marksMove().shouldBeTrue()
            }
        }
    }

    @Test
    fun `the marks of a recreated screen stand still`() {
        userSettings.animationsEnabled = true
        launchScenario(example4) { scenario ->
            scenario.onActivity { it.openHint() }

            scenario.recreate()
            idleMainLooper()

            scenario.onActivity { it.marksMove().shouldBeFalse() }
        }
    }

    @Test
    fun `a pause hides the hint and keeps it`() =
        launch { activity ->
            activity.openHint()

            activity.viewModel.onPaused()
            idleMainLooper()
            activity.onBackPressedDispatcher
                .hasEnabledCallbacks()
                .shouldBeFalse()

            activity.resumeGame()
            idleMainLooper()
            activity.isPanelOpen().shouldBeTrue()
            activity.binding.hintPanel.alpha shouldBe 1f
            activity.hintText() shouldBe "Look at the marked block. No number yet, but some notes can go."
        }

    private fun SudokuActivity.aboutLink(): View = findViewById(R.id.hint_about)

    @Test
    fun `the reason links to the page of its strategy`() =
        launch { activity ->
            activity.openHint()
            activity.aboutLink().isVisible.shouldBeFalse()

            activity.tapPanel("Why?")
            activity.aboutLink().isVisible.shouldBeTrue()
            repeat(2) { activity.aboutLink().performClick() }

            val started = shadowOf(activity).nextStartedActivity
            started.component?.className shouldBe StrategyActivity::class.java.name
            started.getSerializableExtra("page", StrategyPage::class.java) shouldBe StrategyPage.POINTING
            shadowOf(activity).nextStartedActivity.shouldBeNull()
        }

    @Test
    fun `a rare strategy has a link too`() =
        launch(SEVERAL_SOLUTIONS) { activity ->
            activity.openHint()
            activity.tapPanel("Why?")
            activity.title() shouldBe "Finned Fish"
            activity.aboutLink().performClick()

            shadowOf(activity)
                .nextStartedActivity
                .getSerializableExtra("page", StrategyPage::class.java) shouldBe StrategyPage.FINNED_FISH
        }

    @Test
    fun `only the real way back from a strategy leads to the open hint`() =
        launchScenario(example4) { scenario ->
            scenario.onActivity { activity ->
                activity.openHint()
                activity.tapPanel("Why?")
                activity.aboutLink().performClick()
                activity.onWindowFocusChanged(false)
            }
            // A rotation behind a pop-over resumes the game for a moment, but gives it no focus.
            repeat(2) {
                scenario.moveToState(Lifecycle.State.STARTED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                idleMainLooper()
                scenario.onActivity { activity ->
                    activity.viewModel.game.value
                        .shouldBeInstanceOf<SudokuGame.Playing>()
                        .running
                        .shouldBeFalse()
                }
            }

            scenario.onActivity { activity ->
                activity.onWindowFocusChanged(true)
                idleMainLooper()

                activity.isPanelOpen().shouldBeTrue()
                activity.binding.hintPanel.alpha shouldBe 1f
                activity.labels() shouldBe listOf("Close", "Back", "Do it")
                activity.onBackPressedDispatcher
                    .hasEnabledCallbacks()
                    .shouldBeTrue()
                activity.sudoku.info.hintsUsed shouldBe 1
            }
        }

    @Test
    fun `a game left without a strategy stays paused`() =
        launchScenario(example4) { scenario ->
            scenario.onActivity { it.openHint() }
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()

            scenario.onActivity {
                it.onBackPressedDispatcher
                    .hasEnabledCallbacks()
                    .shouldBeFalse()
            }
        }

    private fun View.centerInWindow(): Pair<Float, Float> {
        val corner = IntArray(2).also(::getLocationInWindow)
        return corner[0] + width / 2f to corner[1] + height / 2f
    }

    private fun SudokuActivity.swipeUpOn(view: View) {
        val (x, y) = view.centerInWindow()
        val start = SystemClock.uptimeMillis()

        fun send(
            action: Int,
            step: Int,
        ) {
            val event = MotionEvent.obtain(start, start + step * 16L, action, x, y - step * 20f, 0)
            window.decorView.dispatchTouchEvent(event)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, step = 0)
        repeat(10) { send(MotionEvent.ACTION_MOVE, step = it + 1) }
        send(MotionEvent.ACTION_UP, step = 10)
        idleMainLooper()
    }

    private fun SudokuActivity.shouldStayInPlace(view: SudokuActivity.() -> View) {
        val header = binding.sudokuToolbarLayout.appBarLayout
        val headerBefore = header.top to header.bottom
        val boardBefore = binding.board.centerInWindow()
        headerBefore.first shouldBe 0

        swipeUpOn(view())

        header.top to header.bottom shouldBe headerBefore
        binding.board.centerInWindow() shouldBe boardBefore
    }

    private fun SudokuActivity.turnWheelOnHeader() {
        val header = binding.sudokuToolbarLayout.appBarLayout
        val pointer = MotionEvent.PointerProperties().apply { toolType = MotionEvent.TOOL_TYPE_MOUSE }
        val coords = MotionEvent.PointerCoords().apply { setAxisValue(MotionEvent.AXIS_VSCROLL, -1f) }
        val now = SystemClock.uptimeMillis()
        val source = InputDevice.SOURCE_MOUSE
        val event =
            MotionEvent.obtain(
                now,
                now,
                MotionEvent.ACTION_SCROLL,
                1,
                arrayOf(pointer),
                arrayOf(coords),
                0,
                0,
                1f,
                1f,
                0,
                0,
                source,
                0,
            )
        header.dispatchGenericMotionEvent(event)
        event.recycle()
        idleMainLooper()
        header.top shouldBe 0
    }

    private fun noSwipeMovesTheGame() =
        launch { activity ->
            with(activity) {
                shouldStayInPlace { binding.sudokuToolbarLayout.appBarLayout }
                shouldStayInPlace { binding.board }
                shouldStayInPlace { binding.gameButtons }
                openHint()
                tapPanel("Why?")
                shouldStayInPlace { findViewById(R.id.hint_text) }
                shouldStayInPlace { binding.hintPanel }
                shouldStayInPlace { binding.sudokuToolbarLayout.appBarLayout }
                turnWheelOnHeader()
            }
        }

    @Test
    fun `no swipe hides the header or moves the board`() = noSwipeMovesTheGame()

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-hdpi")
    fun `no swipe hides the header or moves the board in landscape`() = noSwipeMovesTheGame()

    private fun panelFitsWith(vararg labels: String) =
        launch { activity ->
            RuntimeEnvironment.getFontScale() shouldBe 2f
            val panel = activity.binding.hintPanel
            activity.openHint()
            labels.forEach { label ->
                activity.tapPanel(label)
                activity.hintButtons.filter { it.isVisible }.forEach { button ->
                    withClue("${button.text} after $label") {
                        val bounds = Rect(0, 0, button.width, button.height)
                        panel.offsetDescendantRectToMyCoords(button, bounds)
                        Rect(0, 0, panel.width, panel.height).contains(bounds).shouldBeTrue()
                        button.height shouldBeGreaterThanOrEqual
                            button.layout.height + button.compoundPaddingTop + button.compoundPaddingBottom
                        (0 until button.layout.lineCount).sumOf(button.layout::getEllipsisCount) shouldBe 0
                    }
                }
                withClue("text after $label") {
                    val line = activity.findViewById<TextView>(R.id.hint_text).lineHeight
                    activity.findViewById<View>(R.id.hint_scroll).height shouldBeGreaterThan line
                }
            }
        }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun `the largest font keeps the buttons whole and room for the text`() {
        RuntimeEnvironment.setFontScale(2f)
        panelFitsWith("Why?", "Do it", "Next step", "Why?", "Do it")
    }

    @Test
    @Config(qualifiers = "de-w320dp-h640dp")
    fun `the largest font keeps the German buttons whole and room for the text`() {
        RuntimeEnvironment.setFontScale(2f)
        panelFitsWith("Warum?", "Mach es", "Nächster Schritt", "Warum?", "Mach es")
    }

    private fun everyNameLeavesRoomFor(why: String) {
        RuntimeEnvironment.setFontScale(2f)
        launch { activity ->
            activity.openHint()
            activity.tapPanel(why)
            val panel = activity.binding.hintPanel
            val height = panel.height
            val reason = activity.findViewById<TextView>(R.id.hint_text)
            val buttons = activity.viewModel.hintButtonsOf(checkNotNull(activity.viewModel.hint.value))
            val pages = Technique.entries.map(StrategyPage::of).distinct()
            pages.size shouldBe 28

            pages.forEach { page ->
                val name = activity.getString(page.texts.title)
                panel.bind(HintText(name, page.englishTitle(activity), reason.text.toString()), buttons, onAbout = {}, takesFocus = false)
                idleMainLooper()
                withClue(name) {
                    activity.title() shouldBe name
                    reason.top + reason.paddingTop + reason.layout.getLineBottom(0) shouldBeLessThanOrEqual
                        activity.findViewById<View>(R.id.hint_scroll).height
                    panel.height shouldBe height
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun `the largest font shows the reason below every English name`() = everyNameLeavesRoomFor("Why?")

    @Test
    @Config(qualifiers = "de-w320dp-h640dp")
    fun `the largest font shows the reason below every German name`() = everyNameLeavesRoomFor("Warum?")

    @Test
    @Config(qualifiers = "es-w320dp-h640dp")
    fun `the largest font shows the reason below every Spanish name`() = everyNameLeavesRoomFor("¿Por qué?")

    @Test
    @Config(qualifiers = "de")
    fun `the English name comes after the reason and before the link`() =
        launch { activity ->
            activity.openHint()
            activity.tapPanel("Warum?")
            val english = activity.findViewById<TextView>(R.id.hint_english_title)

            english.text.toString() shouldBe "Pointing"
            english.isVisible.shouldBeTrue()
            (english.parent as ViewGroup).children.map { it.id }.toList() shouldBe
                listOf(R.id.hint_title, R.id.hint_text, R.id.hint_english_title, R.id.hint_about)
        }

    @Test
    fun `opening a hint resets the zoom and a new stage keeps it`() =
        launch(testSudoku(size = SudokuSize.SIXTEEN).copy(board = KITE_16.board)) { activity ->
            activity.pinchBoardOpen()
            activity.openHint()
            activity.binding.board.zoom.scale shouldBe 1f

            activity.pinchBoardOpen()
            activity.tapPanel("Why?")
            activity.binding.board.zoom.scale shouldBe (2f plusOrMinus 0.01f)
        }

    @Test
    fun `the last number of a hint shows the won game without the panel`() {
        val sudoku = miniSudoku()
        val open =
            sudoku.board.cells.indices
                .filter { sudoku.board[it].value == null } - 15
        val nearlyDone =
            open.fold(sudoku) { game, cell ->
                checkNotNull(game.play(BoardMove.Enter(cell, game.board[cell].solution))).sudoku
            }
        useKeyboard()
        launch(nearlyDone) { activity ->
            activity.binding.hintButton
                .requestFocus()
                .shouldBeTrue()
            activity.openHint()
            activity.tapPanel("Why?")
            activity.tapPanel("Do it")

            activity.playing.phase shouldBe Phase.Won
            activity.isPanelOpen().shouldBeFalse()
            activity.binding.gameButtons
                .hasFocus()
                .shouldBeFalse()
        }
    }

    @Test
    fun `the key H opens a hint`() =
        launch { activity ->
            activity.onKeyUp(KeyEvent.KEYCODE_H, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_H)).shouldBeTrue()
            idleMainLooper()

            activity.isPanelOpen().shouldBeTrue()
        }

    @Test
    fun `a level and a daily sudoku give no hint`() {
        listOf(GameMode.Level(1), GameMode.Daily(LocalDate.now())).forEach { mode ->
            launch(miniSudoku(mode = mode)) { activity ->
                activity.binding.hintButton.isVisible
                    .shouldBeFalse()
                activity.onKeyUp(KeyEvent.KEYCODE_H, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_H)).shouldBeFalse()
                activity.openHint()

                activity.isPanelOpen().shouldBeFalse()
                activity.sudoku.info.hintsUsed shouldBe 0
            }
        }
    }
}
