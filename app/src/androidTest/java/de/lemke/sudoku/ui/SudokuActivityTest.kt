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

import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import dagger.hilt.android.testing.HiltAndroidTest
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.data.SettingsRepository
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.tutorialSudoku
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_SUDOKU_ID
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@LargeTest
@RunWith(AndroidJUnit4::class)
class SudokuActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var saveSudoku: SaveSudokuUseCase

    @Before
    fun setUp() {
        hiltRule.inject()
        settings.bypassOobe()
        runBlocking { saveSudoku(tutorialSudoku(sudokuId = SUDOKU_ID)) }
    }

    @Test
    fun activityLaunchesWithoutCrash() {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), SudokuActivity::class.java)
                .putExtra(KEY_SUDOKU_ID, SUDOKU_ID.value)
        ActivityScenario.launch<SudokuActivity>(intent).use { scenario ->
            scenario.state shouldBe Lifecycle.State.RESUMED
        }
    }

    @Test
    fun activityRecreatesWithoutCrash() {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), SudokuActivity::class.java)
                .putExtra(KEY_SUDOKU_ID, SUDOKU_ID.value)
        ActivityScenario.launch<SudokuActivity>(intent).use { scenario ->
            scenario.recreate()

            scenario.state shouldBe Lifecycle.State.RESUMED
        }
    }

    @Test
    fun pinchZoomsA16x16Board() {
        val sudoku = testSudoku(SudokuSize.SIXTEEN)
        runBlocking { saveSudoku(sudoku) }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, SudokuActivity::class.java).putExtra(KEY_SUDOKU_ID, sudoku.info.id.value)
        ActivityScenario.launch<SudokuActivity>(intent).use { scenario ->
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            device
                .wait(Until.findObject(By.res(context.packageName, "board")), TIMEOUT_MILLIS)
                .shouldNotBeNull()
                .pinchOpen(PINCH_PERCENT, PINCH_PIXELS_PER_SECOND)

            scenario.onActivity { it.binding.board.zoom.scale shouldBeGreaterThan 1f }
        }
    }

    companion object {
        private const val TIMEOUT_MILLIS = 10_000L
        private const val PINCH_PERCENT = 0.8f
        private const val PINCH_PIXELS_PER_SECOND = 500
        private val SUDOKU_ID = SudokuId("instrumented-test-sudoku-id")
    }
}
