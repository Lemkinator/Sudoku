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
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import de.lemke.commonutils.freshTestPreferences
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.GenerateFieldsUseCase
import de.lemke.sudoku.domain.GenerateSudokuUseCase
import de.lemke.sudoku.domain.ObserveDailySudokuCompletedUseCase
import de.lemke.sudoku.domain.ObserveRecentlyUpdatedNormalSudokuUseCase
import de.lemke.sudoku.domain.PuzzleGenerator
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.TestPuzzleGenerator
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.time.Clock
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class TabSudokuViewModelNewGameFailureTest {
    private val repository = FakeSudokusRepository()
    private val dispatcher = UnconfinedTestDispatcher()
    private val settingsScope = CoroutineScope(Job() + dispatcher)
    private lateinit var viewModel: TabSudokuViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = newViewModel(TestPuzzleGenerator())
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        Dispatchers.resetMain()
    }

    private fun newViewModel(puzzleGenerator: PuzzleGenerator) =
        TabSudokuViewModel(
            UserSettings(freshTestPreferences(), settingsScope),
            GenerateSudokuUseCase(GenerateFieldsUseCase(dispatcher, puzzleGenerator), Clock.systemUTC(), dispatcher),
            SaveSudokuUseCase(repository, dispatcher),
            ObserveRecentlyUpdatedNormalSudokuUseCase(repository, dispatcher),
            ObserveDailySudokuCompletedUseCase(repository, dispatcher),
            GameTime(Clock.systemUTC(), Clock.systemUTC(), TimeSource.Monotonic),
        )

    @Test
    fun `a failed save ends the new game as failed, and handling it returns to idle with the data that changed meanwhile`() =
        runTest {
            val other = testSudoku()
            val saved = CompletableDeferred<Unit>()
            repository.beforeSave = { saved.await() }
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                repository.store(other)
                expectNoEvents()

                saved.completeExceptionally(IllegalStateException("disk full"))
                viewModel.newGame.value shouldBe NewGame.Failed
                expectNoEvents()

                viewModel.onNewGameHandled(NewGame.Failed)
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = other.summary(), dailyCompleted = false)
            }
            viewModel.newGame.value shouldBe NewGame.Idle
        }

    @Test
    fun `a failed generation ends the new game as failed without a save, and the next tap generates again`() {
        var failing = true
        val failingViewModel =
            newViewModel(
                PuzzleGenerator { size, difficulty, mode ->
                    if (failing) error("no board") else TestPuzzleGenerator().generate(size, difficulty, mode)
                },
            )

        failingViewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

        failingViewModel.newGame.value shouldBe NewGame.Failed
        repository.saves shouldBe emptyList()
        failingViewModel.onNewGameHandled(NewGame.Failed)
        failingViewModel.newGame.value shouldBe NewGame.Idle

        failing = false
        failingViewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

        failingViewModel.newGame.value shouldBe
            NewGame.Created(
                repository.saves
                    .single()
                    .info.id,
            )
    }

    @Test
    fun `a CancellationException that does not cancel the view model scope is a failed new game`() {
        repository.saveFailure = CancellationException("timed out")

        viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

        viewModel.newGame.value shouldBe NewGame.Failed
    }

    @Test
    fun `cancelling the view model scope while generating is no failed new game`() {
        repository.beforeSave = { CompletableDeferred<Unit>().await() }
        viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

        viewModel.viewModelScope.cancel()

        viewModel.newGame.value shouldNotBe NewGame.Failed
    }
}
