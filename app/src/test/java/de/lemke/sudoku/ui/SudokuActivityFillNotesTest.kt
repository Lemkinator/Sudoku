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
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.miniSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.game.InputTap
import de.lemke.sudoku.ui.game.StackedIconButton
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.LocalDate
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

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SudokuActivityFillNotesTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var userSettings: UserSettings

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Before
    fun setup() {
        hiltRule.inject()
        userSettings.bypassOobe()
        userSettings.animationsEnabled = false
    }

    private fun launch(
        sudoku: Sudoku = miniSudoku(),
        block: (SudokuActivity) -> Unit,
    ) {
        runBlocking { saveSudoku(sudoku) }
        val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
        val intent = Intent(context, SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, sudoku.info.id.value)
        ActivityScenario.launch<SudokuActivity>(intent).use { scenario ->
            idleMainLooper()
            scenario.onActivity(block)
        }
    }

    private fun SudokuActivity.fillNotesState(): CharSequence? = ViewCompat.getStateDescription(binding.fillNotesButton)

    @Test
    fun `a normal game offers to fill the notes`() =
        launch { activity ->
            activity.binding.fillNotesButton.isVisible
                .shouldBeTrue()
            activity.binding.fillNotesButton.isEnabled
                .shouldBeTrue()
            activity.binding.fillNotesButton.text
                .toString() shouldBe "Fill notes"
        }

    @Test
    fun `a level and a daily sudoku do not offer to fill the notes`() {
        listOf(GameMode.Level(1), GameMode.Daily(LocalDate.now())).forEach { mode ->
            launch(miniSudoku(mode = mode)) { activity ->
                activity.binding.fillNotesButton.isVisible
                    .shouldBeFalse()
            }
        }
    }

    @Test
    fun `a tap fills the notes, disables the button and tells TalkBack the number of cells`() =
        launch { activity ->
            activity.fillNotesState().shouldBeNull()

            activity.tapFillNotes()
            idleMainLooper()

            activity.sudoku.board[7].notes shouldBe NoteMask.of(1, 2, 4)
            activity.sudoku.info.notesMade shouldBe 12
            activity.binding.fillNotesButton.isEnabled
                .shouldBeFalse()
            activity.fillNotesState() shouldBe "Notes written in 8 cells"
        }

    @Test
    fun `a selection keeps the message`() =
        launch { activity ->
            activity.tapFillNotes()
            idleMainLooper()

            activity.viewModel.onTap(InputTap.Cell(7))
            idleMainLooper()

            activity.fillNotesState() shouldBe "Notes written in 8 cells"
        }

    @Test
    fun `an emptied cell enables the button again and ends the message`() =
        launch { activity ->
            activity.tapFillNotes()
            idleMainLooper()

            activity.longPressCell(7)
            idleMainLooper()

            activity.binding.fillNotesButton.isEnabled
                .shouldBeTrue()
            activity.fillNotesState().shouldBeNull()
        }

    @Test
    fun `the next number ends the message although no cell lacks notes`() =
        launch { activity ->
            activity.tapFillNotes()
            idleMainLooper()

            activity.viewModel.onMove(BoardMove.Enter(7, 4))
            idleMainLooper()

            activity.binding.fillNotesButton.isEnabled
                .shouldBeFalse()
            activity.fillNotesState().shouldBeNull()
        }

    @Test
    fun `a tap on a paused game tells nothing`() =
        launch { activity ->
            activity.viewModel.onPaused()

            activity.tapFillNotes()
            idleMainLooper()

            activity.sudoku.info.notesMade shouldBe 0
            activity.fillNotesState().shouldBeNull()
        }

    private fun assertLabelsBreakOnlyBetweenWords(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        launch { activity ->
            val binding = activity.binding
            listOf(binding.deleteButton, binding.hintButton, binding.noteButton, binding.fillNotesButton)
                .flatMap { it.brokenWords() } shouldBe emptyList()
        }
    }

    private fun StackedIconButton.brokenWords(): List<String> {
        val label = text.toString()
        val lineEnds = (0 until layout.lineCount - 1).map(layout::getLineEnd)
        val brokenLabel = label.takeIf { lineEnds.any { end -> !label[end - 1].isWhitespace() } }
        val clippedLabel = label.takeIf { layout.height > height - totalPaddingTop - totalPaddingBottom }
        return listOfNotNull(brokenLabel, clippedLabel)
    }

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-xhdpi")
    fun `the four German labels break only between words on a small phone`() = assertLabelsBreakOnlyBetweenWords(fontScale = 1f)

    @Test
    @Config(qualifiers = "de-w320dp-h640dp-xhdpi")
    fun `the four German labels break only between words at the largest font`() = assertLabelsBreakOnlyBetweenWords(fontScale = 2f)

    @Test
    @Config(qualifiers = "es-w320dp-h640dp-xhdpi")
    fun `the four Spanish labels break only between words at the largest font`() = assertLabelsBreakOnlyBetweenWords(fontScale = 2f)

    @Test
    @Config(qualifiers = "de-w360dp-h640dp-xhdpi")
    fun `the four German labels break only between words at a large font`() = assertLabelsBreakOnlyBetweenWords(fontScale = 1.3f)

    @Test
    @Config(qualifiers = "de-w640dp-h320dp-land-xhdpi")
    fun `the four German labels fit beside the board at the largest font`() = assertLabelsBreakOnlyBetweenWords(fontScale = 2f)
}
