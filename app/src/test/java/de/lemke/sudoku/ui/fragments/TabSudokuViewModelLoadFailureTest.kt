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

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Log
import app.cash.turbine.test
import de.lemke.commonutils.freshTestPreferences
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.GenerateFieldsUseCase
import de.lemke.sudoku.domain.GenerateSudokuUseCase
import de.lemke.sudoku.domain.ObserveDailySudokuCompletedUseCase
import de.lemke.sudoku.domain.ObserveRecentlyUpdatedNormalSudokuUseCase
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.TestPuzzleGenerator
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Clock
import java.time.LocalDateTime
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class TabSudokuViewModelLoadFailureTest {
    private val repository = FakeSudokusRepository()
    private val dispatcher = UnconfinedTestDispatcher()
    private val settingsScope = CoroutineScope(Job() + dispatcher)
    private lateinit var viewModel: TabSudokuViewModel

    private fun createViewModel() =
        TabSudokuViewModel(
            UserSettings(freshTestPreferences(), settingsScope),
            GenerateSudokuUseCase(GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator()), Clock.systemUTC(), dispatcher),
            SaveSudokuUseCase(repository, dispatcher),
            ObserveRecentlyUpdatedNormalSudokuUseCase(repository, dispatcher),
            ObserveDailySudokuCompletedUseCase(repository, dispatcher),
            GameTime(Clock.systemUTC(), Clock.systemUTC(), TimeSource.Monotonic),
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `a failing first load is LoadFailed and logs the error`() =
        runTest {
            repository.observedRecentlyUpdatedNormal = { it.onStart { throw SQLiteException("no such table: game") } }
            viewModel = createViewModel()

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.LoadFailed
            }

            ShadowLog.getLogsForTag("TabSudokuViewModel").map { it.type to it.msg } shouldBe
                listOf(Log.ERROR to "Failed to load the sudoku tab")
        }

    @Test
    fun `a failing later load keeps the last good state and logs the error`() =
        runTest {
            val first = testSudoku(created = LocalDateTime.of(2026, 1, 1, 10, 0))
            val second = testSudoku(created = LocalDateTime.of(2026, 1, 2, 10, 0))
            repository.store(first)
            repository.observedRecentlyUpdatedNormal =
                { flow -> flow.onEach { if (it?.info?.id == second.info.id) throw SQLiteException("disk I/O error") } }
            viewModel = createViewModel()

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = first.summary(), dailyCompleted = false)

                repository.saveSudoku(second)

                expectNoEvents()
            }

            viewModel.startTab.value shouldBe StartTabUiState.Loaded(continuable = first.summary(), dailyCompleted = false)
            ShadowLog.getLogsForTag("TabSudokuViewModel").map { it.type to it.msg } shouldBe
                listOf(Log.ERROR to "Failed to load the sudoku tab")
        }

    @Test
    fun `LoadFailed stays through a new-game tap and the tab stopping`() =
        runTest {
            repository.observedRecentlyUpdatedNormal = { it.onStart { throw SQLiteException("no such table: game") } }
            viewModel = createViewModel()

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.LoadFailed

                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())
                viewModel.onStartTabStopped()

                expectNoEvents()
            }
        }
}
