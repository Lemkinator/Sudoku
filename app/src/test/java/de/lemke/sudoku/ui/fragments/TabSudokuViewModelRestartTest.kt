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
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class TabSudokuViewModelRestartTest {
    private val repository = FakeSudokusRepository()
    private val dispatcher = StandardTestDispatcher()
    private val settingsScope = CoroutineScope(Job() + dispatcher)
    private var failNextRead = false
    private lateinit var viewModel: TabSudokuViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository.observedRecentlyUpdatedNormal = { flow -> flow.onStart { if (failNextRead) throw SQLiteException("disk I/O error") } }
        viewModel =
            TabSudokuViewModel(
                UserSettings(freshTestPreferences(), settingsScope),
                GenerateSudokuUseCase(GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator()), Clock.systemUTC(), dispatcher),
                SaveSudokuUseCase(repository, dispatcher),
                ObserveRecentlyUpdatedNormalSudokuUseCase(repository, dispatcher),
                ObserveDailySudokuCompletedUseCase(repository, dispatcher),
                GameTime(Clock.systemUTC(), Clock.systemUTC(), TimeSource.Monotonic),
            )
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `startTab drops back to Loading after 5 s without a collector, so a new collector never sees the stale state`() =
        runTest {
            val unfinished = testSudoku()
            repository.store(unfinished)
            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = unfinished.summary(), dailyCompleted = false)
            }
            advanceTimeBy(5_001)
            runCurrent()
            repository.saveSudoku(testSudoku(sudokuId = unfinished.info.id, created = unfinished.info.created, completed = true))

            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                expectNoEvents()
            }
        }

    @Test
    fun `startTab keeps the loaded state for a return within 5 s`() =
        runTest {
            val unfinished = testSudoku()
            repository.store(unfinished)
            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = unfinished.summary(), dailyCompleted = false)
            }
            advanceTimeBy(4_999)
            runCurrent()

            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = unfinished.summary(), dailyCompleted = false)
                expectNoEvents()
            }
        }

    @Test
    fun `startTab shows LoadFailed when the first read after a restart fails`() =
        runTest {
            repository.store(testSudoku())
            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem().shouldBeInstanceOf<StartTabUiState.Loaded>()
            }
            advanceTimeBy(5_001)
            runCurrent()
            failNextRead = true

            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.LoadFailed
                expectNoEvents()
            }
        }

    @Test
    fun `startTab retries after 5 s when the first load failed`() =
        runTest {
            failNextRead = true
            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.LoadFailed
            }
            advanceTimeBy(5_001)
            runCurrent()
            failNextRead = false

            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                expectNoEvents()
            }
        }

    @Test
    fun `startTab shows the current data after 5 s without a collector even though a created game is not opened yet`() =
        runTest {
            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                runCurrent()
                expectNoEvents()
            }
            advanceTimeBy(5_001)
            runCurrent()

            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = repository.saves.single().summary(), dailyCompleted = false)
                expectNoEvents()
            }
        }
}
