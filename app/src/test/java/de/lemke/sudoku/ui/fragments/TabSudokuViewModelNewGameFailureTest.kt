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
import app.cash.turbine.test
import de.lemke.commonutils.freshTestPreferences
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.GenerateFieldsUseCase
import de.lemke.sudoku.domain.GenerateSudokuUseCase
import de.lemke.sudoku.domain.ObserveDailySudokuCompletedUseCase
import de.lemke.sudoku.domain.ObserveRecentlyUpdatedNormalSudokuUseCase
import de.lemke.sudoku.domain.PatternSolvedBoardGenerator
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import java.time.Clock
import kotlin.time.TimeSource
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
        viewModel =
            TabSudokuViewModel(
                UserSettings(freshTestPreferences(), settingsScope),
                GenerateSudokuUseCase(GenerateFieldsUseCase(dispatcher, PatternSolvedBoardGenerator()), dispatcher),
                SaveSudokuUseCase(repository, dispatcher),
                ObserveRecentlyUpdatedNormalSudokuUseCase(repository, dispatcher),
                ObserveDailySudokuCompletedUseCase(repository, dispatcher),
                GameTime(Clock.systemUTC(), TimeSource.Monotonic),
            )
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `a failed generation returns to idle and the start tab shows the data that changed meanwhile`() {
        val other = testSudoku()
        val failure =
            shouldThrow<IllegalStateException> {
                runTest {
                    val saved = CompletableDeferred<Unit>()
                    repository.beforeSave = { saved.await() }
                    viewModel.startTab.test {
                        expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                        viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                        repository.store(other)
                        expectNoEvents()

                        saved.completeExceptionally(IllegalStateException("disk full"))

                        awaitItem() shouldBe StartTabUiState.Loaded(continuable = other.summary(), dailyCompleted = false)
                    }
                    viewModel.newGame.value shouldBe NewGame.Idle
                }
            }
        failure.message shouldBe "disk full"
    }
}
