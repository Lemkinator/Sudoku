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
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.tutorialSudoku
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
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

/**
 * Seeds a fixed, hand-formulaic board (not solver-generated, see [tutorialSudoku]) under a known [SudokuId] so the
 * activity loads deterministic data instead of a board from a random seed.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(application = HiltTestApplication::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SudokuActivityScreenshotTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Before
    fun setup() {
        hiltRule.inject()
        ApplicationProvider.getApplicationContext<HiltTestApplication>().startColorOnPrimaryCheck()
        settings.bypassOobe()
        runBlocking { saveSudoku(tutorialSudoku(sudokuId = SUDOKU_ID)) }
    }

    private fun captureSudokuScreenshot(
        fileName: String,
        sudoku: Sudoku? = null,
        prepare: (SudokuActivity) -> Unit = {},
    ) {
        sudoku?.let { runBlocking { saveSudoku(it) } }
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        val intent = Intent(context, SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, (sudoku?.info?.id ?: SUDOKU_ID).value)
        ActivityScenario.launch<SudokuActivity>(intent).use { scenario ->
            scenario.onActivity(prepare)
            onView(isRoot()).captureRoboImage(fileName)
        }
    }

    @Test
    fun sudokuActivity_default() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_default.png")
    }

    @Test
    @Config(qualifiers = "+night")
    fun sudokuActivity_default_dark() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_default_dark.png")
    }

    @Test
    fun sudokuActivity_selected_buttons() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_selected_buttons.png", prepare = ::selectDigitAndNotes)
    }

    @Test
    @Config(qualifiers = "+night")
    fun sudokuActivity_selected_buttons_dark() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_selected_buttons_dark.png", prepare = ::selectDigitAndNotes)
    }

    private fun selectDigitAndNotes(activity: SudokuActivity) {
        activity.tapDigit(SELECTED_DIGIT)
        activity.binding.noteButton.performClick()
    }

    @Test
    fun sudokuActivity_16x16() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_16x16.png", testSudoku(SudokuSize.SIXTEEN, sudokuId = SudokuId("sixteen")))
    }

    @Test
    fun sudokuActivity_filled_notes() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_filled_notes.png") { it.tapFillNotes() }
    }

    @Test
    fun sudokuActivity_16x16_filled_notes() {
        captureSudokuScreenshot(
            "src/test/screenshots/sudoku_16x16_filled_notes.png",
            testSudoku(SudokuSize.SIXTEEN, sudokuId = SudokuId("sixteen")),
        ) { it.tapFillNotes() }
    }

    @Test
    @Config(qualifiers = "+land")
    fun sudokuActivity_landscape() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_landscape.png")
    }

    @Test
    @Config(qualifiers = "+land")
    fun sudokuActivity_landscape_16x16() {
        captureSudokuScreenshot(
            "src/test/screenshots/sudoku_landscape_16x16.png",
            testSudoku(SudokuSize.SIXTEEN, sudokuId = SudokuId("sixteen")),
        )
    }

    @Test
    @Config(qualifiers = "de-w923dp-h411dp-land-420dpi")
    fun sudokuActivity_landscape_de() {
        RuntimeEnvironment.setFontScale(LARGE_FONT_SCALE)
        captureSudokuScreenshot("src/test/screenshots/sudoku_landscape_de.png")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xlarge-land-mdpi")
    fun sudokuActivity_tablet_landscape() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_tablet_landscape.png")
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xlarge-port-mdpi")
    fun sudokuActivity_tablet_portrait() {
        captureSudokuScreenshot("src/test/screenshots/sudoku_tablet_portrait.png")
    }

    companion object {
        private const val LARGE_FONT_SCALE = 1.3f
        private const val SELECTED_DIGIT = 5
        private val SUDOKU_ID = SudokuId("test-sudoku-id")
    }
}
