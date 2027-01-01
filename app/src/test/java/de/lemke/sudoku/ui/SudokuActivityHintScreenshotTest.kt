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
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.commonutils.idleMainLooper
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.board.POINTING
import de.lemke.sudoku.ui.board.TWO_SOLUTIONS
import de.lemke.sudoku.ui.game.HintPanel
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LARGE_FONT_SCALE = 1.3f

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(application = HiltTestApplication::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SudokuActivityHintScreenshotTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    /** Two cells hold notes of the player, so the others show the pale ones. */
    private val example4 = testSudoku(size = POINTING.board.size).copy(board = POINTING.noted(8, 53))

    @Before
    fun setup() {
        hiltRule.inject()
        ApplicationProvider.getApplicationContext<HiltTestApplication>().startColorOnPrimaryCheck()
        settings.bypassOobe()
    }

    private fun capture(
        fileName: String,
        sudoku: Sudoku = example4,
        prepare: SudokuViewModel.() -> Unit,
    ) {
        runBlocking { saveSudoku(sudoku) }
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        val intent = Intent(context, SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, sudoku.info.id.value)
        ActivityScenario.launch<SudokuActivity>(intent).use { scenario ->
            idleMainLooper()
            scenario.onActivity { it.viewModel.prepare() }
            idleMainLooper()
            onView(isRoot()).captureRoboImage("src/test/screenshots/$fileName")
        }
    }

    private fun SudokuViewModel.open() {
        onHint()
        idleMainLooper()
    }

    private fun SudokuViewModel.explain() {
        open()
        onHintExplained(hint.value as HintPanel.Look)
    }

    private fun SudokuViewModel.carryOut() {
        explain()
        onHintCarriedOut(hint.value as HintPanel.Why)
    }

    private fun SudokuViewModel.goToNext() {
        carryOut()
        onNextHint(hint.value as HintPanel.NotesDone)
        idleMainLooper()
    }

    @Test
    fun hint_look() = capture("hint_look.png") { open() }

    @Test
    fun hint_why() = capture("hint_why.png") { explain() }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-hdpi")
    fun hint_why_small() = capture("hint_why_small.png") { explain() }

    @Test
    fun hint_done() =
        capture("hint_done.png") {
            goToNext()
            onHintExplained(hint.value as HintPanel.Look)
            onHintCarriedOut(hint.value as HintPanel.Why)
        }

    @Test
    fun hint_next_step() = capture("hint_next_step.png") { carryOut() }

    @Test
    @Config(qualifiers = "+night")
    fun hint_why_dark() = capture("hint_why_dark.png") { explain() }

    @Test
    @Config(qualifiers = "de-w923dp-h411dp-land-420dpi")
    fun hint_why_landscape_de() {
        RuntimeEnvironment.setFontScale(LARGE_FONT_SCALE)
        capture("hint_why_landscape_de.png") { explain() }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xlarge-land-mdpi")
    fun hint_why_tablet() = capture("hint_why_tablet.png") { explain() }

    @Test
    fun hint_wrong_number() =
        capture("hint_wrong_number.png") {
            onMove(BoardMove.Enter(35, 8))
            open()
        }

    @Test
    fun hint_unexplained() = capture("hint_unexplained.png", TWO_SOLUTIONS) { open() }
}
