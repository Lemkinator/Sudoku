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

package de.lemke.sudoku.ui.fragments

import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.widget.SeslSeekBar
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.PausableDispatcher
import de.lemke.commonutils.WhileResumed
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.returnFromLaunchedScreen
import de.lemke.commonutils.shouldBePlainStartTo
import de.lemke.commonutils.ui.utils.singleLaunchActivity
import de.lemke.sudoku.AdjustableClock
import de.lemke.sudoku.R
import de.lemke.sudoku.TestDispatchers
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.AppDatabase
import de.lemke.sudoku.data.database.SudokusRepository
import de.lemke.sudoku.di.ClockModule
import de.lemke.sudoku.di.PuzzleGeneratorModule
import de.lemke.sudoku.domain.PuzzleGenerator
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.TestPuzzleGenerator
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.DailySudokuActivity
import de.lemke.sudoku.ui.MainActivity
import de.lemke.sudoku.ui.MainTab
import de.lemke.sudoku.ui.SudokuActivity
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.SudokuLevelActivity
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@UninstallModules(PuzzleGeneratorModule::class, ClockModule::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class TabSudokuFragmentTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    private val pausableDefaultDispatcher = PausableDispatcher(Dispatchers.Main, WhileResumed.RunInPlace)

    private var generationFailure: Throwable? = null

    @BindValue
    @JvmField
    val puzzleGenerator: PuzzleGenerator =
        PuzzleGenerator { size, difficulty, mode ->
            generationFailure?.let { throw it }
            TestPuzzleGenerator().generate(size, difficulty, mode)
        }

    private val clock = AdjustableClock(Instant.parse("2026-01-15T12:00:00Z"))

    @BindValue
    @JvmField
    val boundClock: Clock = clock

    @Inject
    lateinit var testDispatchers: TestDispatchers

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Inject
    lateinit var sudokusRepository: SudokusRepository

    @Inject
    lateinit var userSettings: UserSettings

    @Inject
    lateinit var database: AppDatabase

    @Before
    fun setup() {
        hiltRule.inject()
        testDispatchers.default.redirectTo(pausableDefaultDispatcher)
        settings.bypassOobe()
        PlayGamesSdk.initialize(ApplicationProvider.getApplicationContext())
    }

    @After
    fun resetDispatchers() {
        testDispatchers.reset()
    }

    private fun formulaicSudoku(
        size: SudokuSize = SudokuSize.FOUR,
        mode: GameMode = GameMode.Normal,
        allCorrect: Boolean = false,
    ): Sudoku = testSudoku(size = size, mode = mode, difficulty = Difficulty.VERY_EASY, completed = allCorrect)

    private fun launch(block: (TabSudoku) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity ->
                val fragment =
                    activity.supportFragmentManager.fragments
                        .filterIsInstance<TabSudoku>()
                        .first()
                block(fragment)
            }
        }
    }

    private fun failOnUncaughtException(block: () -> Unit) {
        val thread = Thread.currentThread()
        val previous = thread.uncaughtExceptionHandler
        val uncaught = mutableListOf<Throwable>()
        thread.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, e -> uncaught += e }
        try {
            block()
        } finally {
            thread.uncaughtExceptionHandler = previous
        }
        uncaught.shouldBeEmpty()
    }

    private fun click(view: View) {
        view.performClick()
        idleMainLooper()
    }

    private fun doubleClick(view: View) {
        view.performClick()
        view.performClick()
        idleMainLooper()
    }

    @Test
    fun `newGameButton generates and starts a new sudoku`() =
        launch { fragment ->
            click(fragment.requireView().findViewById(R.id.newGameButton))
            val started = shadowOf(fragment.requireActivity()).nextStartedActivityForResult.shouldNotBeNull()
            started.intent.shouldBePlainStartTo(SudokuActivity::class.java, started.options)
        }

    @Test
    fun `a failed generation shows the error toast and the next tap starts a new sudoku`() =
        launch { fragment ->
            val view = fragment.requireView()
            val newGameButton = view.findViewById<View>(R.id.newGameButton)
            generationFailure = IllegalStateException("no board")

            click(newGameButton)

            ShadowToast.getTextOfLatestToast() shouldBe "Could not create the sudoku"
            shadowOf(fragment.requireActivity()).nextStartedActivity shouldBe null
            view.findViewById<View>(R.id.newSudokuProgressBar).isVisible.shouldBeFalse()
            view.findViewById<View>(R.id.newGameRow).isVisible.shouldBeTrue()

            generationFailure = null
            click(newGameButton)

            shadowOf(fragment.requireActivity()).nextStartedActivity.component?.className shouldBe SudokuActivity::class.java.name
        }

    @Test
    fun `a sudoku generated across a recreation opens from the recreated activity`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            pausableDefaultDispatcher.pause()
            scenario.onActivity { activity -> activity.findViewById<View>(R.id.newGameButton).performClick() }
            scenario.recreate()
            pausableDefaultDispatcher.resume()
            idleMainLooper()
            val generated = runBlocking { sudokusRepository.observeAllSummaries().first() }.single()
            scenario.onActivity { activity ->
                activity.supportFragmentManager.fragments.size shouldBe 3
                val started = shadowOf(activity).nextStartedActivity
                started.component?.className shouldBe SudokuActivity::class.java.name
                started.getStringExtra(KEY_SUDOKU_ID) shouldBe generated.info.id.value
                shadowOf(activity).nextStartedActivity shouldBe null
            }
        }
    }

    @Test
    fun `a new sudoku created while a launch is pending opens once the activity resumes again`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            lateinit var viewModel: TabSudokuViewModel
            scenario.onActivity { activity ->
                activity.singleLaunchActivity(Intent(activity, SudokuLevelActivity::class.java)) shouldBe true
                val fragment =
                    activity.supportFragmentManager.fragments
                        .filterIsInstance<TabSudoku>()
                        .first()
                viewModel = ViewModelProvider(fragment)[TabSudokuViewModel::class.java]
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.VERY_EASY)
            }
            idleMainLooper()
            val generated = runBlocking { sudokusRepository.observeAllSummaries().first() }.single()
            scenario.onActivity { activity ->
                shadowOf(activity).nextStartedActivity.component?.className shouldBe SudokuLevelActivity::class.java.name
                shadowOf(activity).nextStartedActivity shouldBe null
            }
            viewModel.newGame.value shouldBe NewGame.Created(generated.info.id)

            scenario.returnFromLaunchedScreen()
            idleMainLooper()

            scenario.onActivity { activity ->
                val started = shadowOf(activity).nextStartedActivity
                started.component?.className shouldBe SudokuActivity::class.java.name
                started.getStringExtra(KEY_SUDOKU_ID) shouldBe generated.info.id.value
                shadowOf(activity).nextStartedActivity shouldBe null
            }
            viewModel.newGame.value shouldBe NewGame.Opened
        }
    }

    @Test
    fun `the progress bar shows while a new sudoku generates`() =
        launch { fragment ->
            val progressBar = fragment.requireView().findViewById<View>(R.id.newSudokuProgressBar)
            pausableDefaultDispatcher.pause()
            fragment.requireView().findViewById<View>(R.id.newGameButton).performClick()
            idleMainLooper()
            progressBar.isVisible.shouldBeTrue()
            pausableDefaultDispatcher.resume()
            idleMainLooper()
            progressBar.isVisible.shouldBeFalse()
        }

    @Test
    fun `dailyButton opens the daily sudoku activity`() =
        launch { fragment ->
            click(fragment.requireView().findViewById(R.id.dailyButton))
            val started = shadowOf(fragment.requireActivity()).nextStartedActivityForResult.shouldNotBeNull()
            started.intent.shouldBePlainStartTo(DailySudokuActivity::class.java, started.options)
        }

    @Test
    fun `dailyAvailableButton opens the daily sudoku activity`() =
        launch { fragment ->
            click(fragment.requireView().findViewById(R.id.dailyAvailableButton))
            val started = shadowOf(fragment.requireActivity()).nextStartedActivityForResult.shouldNotBeNull()
            started.intent.shouldBePlainStartTo(DailySudokuActivity::class.java, started.options)
        }

    @Test
    fun `levelsButton opens the sudoku level activity`() =
        launch { fragment ->
            click(fragment.requireView().findViewById(R.id.levelsButton))
            val started = shadowOf(fragment.requireActivity()).nextStartedActivityForResult.shouldNotBeNull()
            started.intent.shouldBePlainStartTo(SudokuLevelActivity::class.java, started.options)
        }

    @Test
    fun `changing the difficulty seekbar persists the slider value`() =
        launch { fragment ->
            val seekBar =
                fragment.requireView().findViewById<SeslSeekBar>(
                    R.id.difficulty_seekbar,
                )
            seekBar.progress = 3
            idleMainLooper()
            userSettings.difficultySliderValue shouldBe 3
        }

    @Test
    fun `dragging the difficulty seekbar to its end persists the hardest difficulty`() =
        launch { fragment ->
            val seekBar = fragment.requireView().findViewById<SeslSeekBar>(R.id.difficulty_seekbar)
            userSettings.difficultySliderValue = 0
            seekBar.progress = 0

            seekBar.dragTo(seekBar.max)
            idleMainLooper()

            seekBar.progress shouldBe seekBar.max
            userSettings.difficultySliderValue shouldBe seekBar.max
        }

    @Test
    fun `dragging the size seekbar to its end persists the largest size`() =
        launch { fragment ->
            val seekBar = fragment.requireView().findViewById<SeslSeekBar>(R.id.size_seekbar)
            userSettings.newGameSize = SudokuSize.FOUR
            seekBar.progress = 0

            seekBar.dragTo(seekBar.max)
            idleMainLooper()

            seekBar.progress shouldBe 2
            userSettings.newGameSize shouldBe SudokuSize.SIXTEEN
        }

    private fun SeslSeekBar.dragTo(target: Int) {
        val y = height / 2f
        val trackWidth = width - paddingLeft - paddingRight
        val start = paddingLeft + trackWidth * progress / max.toFloat()
        val end = paddingLeft + trackWidth * target / max.toFloat()
        val downTime = SystemClock.uptimeMillis()
        val steps = 10
        dispatchTouchEvent(MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, start, y, 0))
        for (step in 1..steps) {
            val x = start + (end - start) * step / steps
            dispatchTouchEvent(MotionEvent.obtain(downTime, downTime + step, MotionEvent.ACTION_MOVE, x, y, 0))
        }
        dispatchTouchEvent(MotionEvent.obtain(downTime, downTime + steps + 1, MotionEvent.ACTION_UP, end, y, 0))
    }

    @Test
    fun `the size seekbar offers one step per sudoku size`() =
        launch { fragment ->
            fragment.requireView().findViewById<SeslSeekBar>(R.id.size_seekbar).max shouldBe 2
        }

    @Test
    fun `changing the size seekbar persists the size`() =
        launch { fragment ->
            val seekBar = fragment.requireView().findViewById<SeslSeekBar>(R.id.size_seekbar)
            seekBar.progress = 2
            idleMainLooper()
            userSettings.newGameSize shouldBe SudokuSize.SIXTEEN
        }

    @Test
    fun `the size seekbar opens at the stored size`() {
        listOf(SudokuSize.FOUR to 0, SudokuSize.NINE to 1, SudokuSize.SIXTEEN to 2).forEach { (size, progress) ->
            userSettings.newGameSize = size

            launch { fragment ->
                fragment.requireView().findViewById<SeslSeekBar>(R.id.size_seekbar).progress shouldBe progress
            }
        }
    }

    @Test
    fun `the seekbars and the stored slider values survive a recreation`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()

            scenario.chooseAndRecreate(size = SudokuSize.FOUR, difficulty = 3)
            scenario.chooseAndRecreate(size = SudokuSize.NINE, difficulty = 1)
        }
    }

    private fun ActivityScenario<MainActivity>.chooseAndRecreate(
        size: SudokuSize,
        difficulty: Int,
    ) {
        onActivity { activity ->
            activity.findViewById<SeslSeekBar>(R.id.size_seekbar).dragTo(size.ordinal)
            activity.findViewById<SeslSeekBar>(R.id.difficulty_seekbar).dragTo(difficulty)
        }
        idleMainLooper()

        recreate()
        idleMainLooper()

        onActivity { activity ->
            val sizeSeekBar = activity.findViewById<SeslSeekBar>(R.id.size_seekbar)
            val difficultySeekBar = activity.findViewById<SeslSeekBar>(R.id.difficulty_seekbar)
            listOf(sizeSeekBar.progress, difficultySeekBar.progress) shouldBe listOf(size.ordinal, difficulty)
        }
        userSettings.newGameSize shouldBe size
        userSettings.difficultySliderValue shouldBe difficulty
    }

    @Test
    fun `the continue button shows when a continuable sudoku exists`() {
        runBlocking { saveSudoku(formulaicSudoku()) }
        launch { fragment ->
            fragment
                .requireView()
                .findViewById<View>(R.id.continueGameButton)
                .isVisible
                .shouldBeTrue()
        }
    }

    @Test
    fun `continue button starts the continuable sudoku`() {
        runBlocking { saveSudoku(formulaicSudoku()) }
        launch { fragment ->
            click(fragment.requireView().findViewById(R.id.continueGameButton))
            val started = shadowOf(fragment.requireActivity()).nextStartedActivityForResult.shouldNotBeNull()
            started.intent.shouldBePlainStartTo(SudokuActivity::class.java, started.options)
            fragment
                .requireView()
                .findViewById<View>(R.id.continueGameButton)
                .isVisible
                .shouldBeTrue()
        }
    }

    @Test
    fun `a sudoku saved before MainActivity starts shows the continue button once the view is resumed`() =
        failOnUncaughtException {
            runBlocking { saveSudoku(formulaicSudoku()) }
            Robolectric.buildActivity(MainActivity::class.java).use { controller ->
                controller.create()
                idleMainLooper()
                controller.start().resume()
                idleMainLooper()
                controller
                    .get()
                    .findViewById<View>(R.id.continueGameButton)
                    .isVisible
                    .shouldBeTrue()
            }
        }

    @Test
    fun `a sudoku saved while another tab shows reaches the continue button`() =
        launch { fragment ->
            val activity = fragment.requireActivity() as MainActivity
            activity.selectTab(MainTab.HISTORY)
            idleMainLooper()
            runBlocking { saveSudoku(formulaicSudoku()) }
            activity.selectTab(MainTab.SUDOKU)
            idleMainLooper()
            fragment
                .requireView()
                .findViewById<View>(R.id.continueGameButton)
                .isVisible
                .shouldBeTrue()
        }

    @Test
    fun `both button rows are not shown while the tab loads`() {
        val rows = listOf(R.id.newGameRow, R.id.levelsRow)
        pausableDefaultDispatcher.pause()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.supportFragmentManager.fragments
                    .filterIsInstance<TabSudoku>()
                    .first()
                    .requireView()
                    .let { view -> rows.map { view.findViewById<View>(it).isInvisible } } shouldBe listOf(true, true)
            }
            pausableDefaultDispatcher.resume()
            idleMainLooper()
            scenario.onActivity { activity ->
                activity.supportFragmentManager.fragments
                    .filterIsInstance<TabSudoku>()
                    .first()
                    .requireView()
                    .let { view -> rows.map { view.findViewById<View>(it).isVisible } } shouldBe listOf(true, true)
            }
        }
    }

    @Test
    fun `returning to the tab does not resize newGameButton`() {
        runBlocking { saveSudoku(formulaicSudoku()) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            val widths = mutableSetOf<Int>()
            lateinit var newGameButton: View
            scenario.onActivity { activity ->
                newGameButton = activity.findViewById(R.id.newGameButton)
                widths += newGameButton.width
                newGameButton.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ -> widths += right - left }
            }

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()

            widths.size shouldBe 1
            widths.single() shouldBe newGameButton.width
            newGameButton.width shouldBeGreaterThan 0
        }
    }

    @Test
    fun `a new-game tap keeps the continue button gone and newGameButton at its width while the tab is started`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            val widths = mutableSetOf<Int>()
            lateinit var newGameButton: View
            lateinit var continueGameButton: View
            scenario.onActivity { activity ->
                newGameButton = activity.findViewById(R.id.newGameButton)
                continueGameButton = activity.findViewById(R.id.continueGameButton)
                widths += newGameButton.width
                newGameButton.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ -> widths += right - left }
                newGameButton.performClick()
            }
            idleMainLooper()

            runBlocking { sudokusRepository.observeAllSummaries().first() }.size shouldBe 1
            scenario.onActivity { activity ->
                shadowOf(activity).nextStartedActivity.component?.className shouldBe SudokuActivity::class.java.name
            }
            continueGameButton.isVisible.shouldBeFalse()
            widths.size shouldBe 1
            newGameButton.width shouldBeGreaterThan 0
        }
    }

    @Test
    fun `after a new-game tap the tab shows Continue from the first render once it returns within 5 s`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity -> activity.findViewById<View>(R.id.newGameButton).performClick() }
            idleMainLooper()
            runBlocking { sudokusRepository.observeAllSummaries().first() }.size shouldBe 1

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)

            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeTrue()
                listOf(R.id.newGameRow, R.id.levelsRow).map { activity.findViewById<View>(it).isVisible } shouldBe listOf(true, true)
            }
        }
    }

    @Test
    fun `a rotation after a new-game tap keeps the continue button gone`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity -> activity.findViewById<View>(R.id.newGameButton).performClick() }
            idleMainLooper()

            scenario.recreate()
            idleMainLooper()

            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeFalse()
                activity.findViewById<View>(R.id.newGameRow).isVisible.shouldBeTrue()
            }
        }
    }

    @Test
    fun `after a new-game tap the tab shows Continue when it resumes without a stop`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity -> activity.findViewById<View>(R.id.newGameButton).performClick() }
            idleMainLooper()
            scenario.onActivity { activity -> activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeFalse() }

            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()

            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeTrue()
                listOf(R.id.newGameRow, R.id.levelsRow).map { activity.findViewById<View>(it).isVisible } shouldBe listOf(true, true)
            }
        }
    }

    @Test
    fun `hiding and showing the tab keeps the continue button gone after a new-game tap`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity -> activity.findViewById<View>(R.id.newGameButton).performClick() }
            idleMainLooper()

            scenario.onActivity { activity ->
                activity.selectTab(MainTab.HISTORY)
                activity.selectTab(MainTab.SUDOKU)
            }
            idleMainLooper()

            scenario.onActivity { activity -> activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeFalse() }
        }
    }

    @Test
    fun `hiding and showing the tab keeps the continue button gone while a created game waits for the launch`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity ->
                activity.singleLaunchActivity(Intent(activity, SudokuLevelActivity::class.java)) shouldBe true
                val fragment =
                    activity.supportFragmentManager.fragments
                        .filterIsInstance<TabSudoku>()
                        .first()
                ViewModelProvider(fragment)[TabSudokuViewModel::class.java].onNewGame(SudokuSize.FOUR, Difficulty.VERY_EASY)
            }
            idleMainLooper()

            scenario.onActivity { activity ->
                activity.selectTab(MainTab.HISTORY)
                activity.selectTab(MainTab.SUDOKU)
            }
            idleMainLooper()

            scenario.onActivity { activity -> activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeFalse() }
        }
    }

    @Test
    fun `returning after more than 5 s hides both rows until the fresh state arrives`() {
        val unfinished = formulaicSudoku()
        runBlocking { saveSudoku(unfinished) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity -> activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeTrue() }
            scenario.moveToState(Lifecycle.State.CREATED)
            runBlocking { saveSudoku(unfinished.copy(board = formulaicSudoku(allCorrect = true).board)) }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
            pausableDefaultDispatcher.pause()

            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()

            scenario.onActivity { activity ->
                listOf(R.id.newGameRow, R.id.levelsRow).map { activity.findViewById<View>(it).isInvisible } shouldBe listOf(true, true)
            }
            pausableDefaultDispatcher.resume()
            idleMainLooper()
            scenario.onActivity { activity ->
                listOf(R.id.newGameRow, R.id.levelsRow).map { activity.findViewById<View>(it).isVisible } shouldBe listOf(true, true)
                activity.findViewById<View>(R.id.continueGameButton).isVisible.shouldBeFalse()
            }
        }
    }

    @Test
    fun `the continue button hides when there is nothing to continue`() =
        launch { fragment ->
            fragment
                .requireView()
                .findViewById<View>(R.id.continueGameButton)
                .isVisible
                .shouldBeFalse()
        }

    @Test
    fun `the daily button shows when today's daily sudoku is already completed`() {
        runBlocking { saveSudoku(formulaicSudoku(mode = GameMode.Daily(LocalDate.now(clock)), allCorrect = true)) }
        launch { fragment ->
            fragment
                .requireView()
                .findViewById<View>(R.id.dailyButton)
                .isVisible
                .shouldBeTrue()
            fragment
                .requireView()
                .findViewById<View>(R.id.dailyAvailableButton)
                .isVisible
                .shouldBeFalse()
        }
    }

    @Test
    fun `the daily-available button shows after midnight passes while the tab only pauses`() {
        runBlocking { saveSudoku(formulaicSudoku(mode = GameMode.Daily(LocalDate.now(clock)), allCorrect = true)) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.dailyButton).isVisible.shouldBeTrue()
                activity.findViewById<View>(R.id.dailyAvailableButton).isVisible.shouldBeFalse()
            }

            scenario.moveToState(Lifecycle.State.STARTED)
            clock.advanceTo(Instant.parse("2026-01-16T12:00:00Z"))
            scenario.moveToState(Lifecycle.State.RESUMED)
            idleMainLooper()

            scenario.onActivity { activity ->
                activity.findViewById<View>(R.id.dailyButton).isVisible.shouldBeFalse()
                activity.findViewById<View>(R.id.dailyAvailableButton).isVisible.shouldBeTrue()
            }
        }
    }

    @Test
    fun `the daily-available button shows once the tab starts after midnight, before it resumes`() {
        runBlocking { saveSudoku(formulaicSudoku(mode = GameMode.Daily(LocalDate.now(clock)), allCorrect = true)) }
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            idleMainLooper()
            controller
                .get()
                .findViewById<View>(R.id.dailyButton)
                .isVisible
                .shouldBeTrue()

            controller.pause().stop()
            clock.advanceTo(Instant.parse("2026-01-16T12:00:00Z"))
            // On API 26 to 28 split-screen the unfocused pane starts and never resumes.
            controller.restart()
            idleMainLooper()

            controller
                .get()
                .findViewById<View>(R.id.dailyButton)
                .isVisible
                .shouldBeFalse()
            controller
                .get()
                .findViewById<View>(R.id.dailyAvailableButton)
                .isVisible
                .shouldBeTrue()
        }
    }

    @Test
    fun `the daily-available button shows when today's daily sudoku is unfinished`() {
        runBlocking { saveSudoku(formulaicSudoku(mode = GameMode.Daily(LocalDate.now(clock)), allCorrect = false)) }
        launch { fragment ->
            fragment
                .requireView()
                .findViewById<View>(R.id.dailyButton)
                .isVisible
                .shouldBeFalse()
            fragment
                .requireView()
                .findViewById<View>(R.id.dailyAvailableButton)
                .isVisible
                .shouldBeTrue()
        }
    }

    @Test
    fun `double-clicking newGameButton starts a single game`() =
        launch { fragment ->
            doubleClick(fragment.requireView().findViewById(R.id.newGameButton))
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldNotBeNull()
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldBe(null)
            runBlocking { sudokusRepository.observeAllSummaries().first() }.size shouldBe 1
        }

    @Test
    fun `double-clicking dailyButton navigates once`() =
        launch { fragment ->
            doubleClick(fragment.requireView().findViewById(R.id.dailyButton))
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldNotBeNull()
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldBe(null)
        }

    @Test
    fun `double-clicking dailyAvailableButton navigates once`() =
        launch { fragment ->
            doubleClick(fragment.requireView().findViewById(R.id.dailyAvailableButton))
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldNotBeNull()
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldBe(null)
        }

    @Test
    fun `double-clicking levelsButton navigates once`() =
        launch { fragment ->
            doubleClick(fragment.requireView().findViewById(R.id.levelsButton))
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldNotBeNull()
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldBe(null)
        }

    @Test
    fun `double-clicking continueGameButton navigates once`() {
        runBlocking { saveSudoku(formulaicSudoku()) }
        launch { fragment ->
            doubleClick(fragment.requireView().findViewById(R.id.continueGameButton))
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldNotBeNull()
            shadowOf(fragment.requireActivity()).nextStartedActivity.shouldBe(null)
        }
    }

    @Test
    fun `newGameButton with the size seekbar at its minimum creates a 4x4 sudoku`() =
        launch { fragment ->
            fragment.requireView().findViewById<SeslSeekBar>(R.id.size_seekbar).progress = 0
            click(fragment.requireView().findViewById(R.id.newGameButton))
            runBlocking { sudokusRepository.observeAllSummaries().first() }.single().info.size shouldBe SudokuSize.FOUR
        }

    @Test
    fun `newGameButton with the size seekbar at its maximum creates a 16x16 sudoku`() =
        launch { fragment ->
            fragment.requireView().findViewById<SeslSeekBar>(R.id.size_seekbar).progress = 2
            click(fragment.requireView().findViewById(R.id.newGameButton))
            runBlocking { sudokusRepository.observeAllSummaries().first() }.single().info.size shouldBe SudokuSize.SIXTEEN
        }
}
