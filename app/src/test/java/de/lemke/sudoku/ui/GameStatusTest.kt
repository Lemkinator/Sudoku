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
import android.widget.TextView
import androidx.core.view.descendants
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import de.lemke.sudoku.ui.game.gameStatusOf
import de.lemke.sudoku.ui.game.showStatus
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36], qualifiers = "w360dp-h640dp-port-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GameStatusTest {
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
    }

    private fun launch(
        sudoku: Sudoku = testSudoku(),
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

    /** What a screen reader gets for each view that shows [text]. */
    private fun SudokuActivity.readFor(text: String): List<String> =
        viewsWith(text).map { it.createAccessibilityNodeInfo().contentDescription.toString() }

    private fun SudokuActivity.viewsWith(text: String): List<TextView> =
        binding.sudokuToolbarLayout.descendants
            .filterIsInstance<TextView>()
            .filter { it.isShown && it.text.toString() == text }
            .toList()
            .also { it.shouldNotBeEmpty() }

    @Test
    fun `a screen reader says the words behind the signs, also after the next update`() =
        launch { activity ->
            activity.readFor("00:00 · 0% · ✕ 0/3 · ? 0").distinct() shouldBe listOf("00:00, 0%, Errors: 0/3, Hints: 0")

            activity.binding.sudokuToolbarLayout.showStatus(activity.resources.gameStatusOf("00:07", 4, 1, 0, null))

            activity.readFor("00:07 · 4% · ✕ 1").distinct() shouldBe listOf("00:07, 4%, Errors: 1")
        }

    private fun shouldFit(words: String) =
        launch { activity ->
            val status = activity.resources.gameStatusOf("01:05:22", 100, 3, 3, 12)
            status.signs shouldBe "01:05:22 · 100% · ✕ 3/3 · ? 12"
            activity.binding.sudokuToolbarLayout.showStatus(status)
            idleMainLooper()

            activity.readFor(status.signs).distinct() shouldBe listOf(words)
            activity.viewsWith(status.signs).forEach { view ->
                withClue("${view.width} px for ${view.paint.measureText(status.signs)} px") { view.layout.getEllipsisCount(0) shouldBe 0 }
            }
        }

    @Test
    fun `the whole line fits on a small phone in English`() = shouldFit("01:05:22, 100%, Errors: 3/3, Hints: 12")

    @Test
    @Config(qualifiers = "+de")
    fun `the whole line fits on a small phone in German`() = shouldFit("01:05:22, 100%, Fehler: 3/3, Hinweise: 12")

    @Test
    @Config(qualifiers = "+es")
    fun `the whole line fits on a small phone in Spanish`() = shouldFit("01:05:22, 100%, Errores: 3/3, Pistas: 12")
}
