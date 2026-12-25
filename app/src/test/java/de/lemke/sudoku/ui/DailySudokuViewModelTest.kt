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

import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import de.lemke.commonutils.data.FakeSharedPreferences
import de.lemke.sudoku.AdjustableClock
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.GenerateDailySudokuUseCase
import de.lemke.sudoku.domain.GenerateFieldsUseCase
import de.lemke.sudoku.domain.InitDailySudokusUseCase
import de.lemke.sudoku.domain.ObserveDailySudokusUseCase
import de.lemke.sudoku.domain.QueueSudokuSaveUseCase
import de.lemke.sudoku.domain.TestPuzzleGenerator
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.testSudoku
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.shouldBe
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private data class ShownDailies(
    val sudokus: List<String>,
    val isLoading: Boolean,
)

private fun DailySudokuUiState.shown() =
    ShownDailies(
        sudokus = sudokus.map { item -> if (item is SudokuItem) item.summary.info.id.value else "separator" },
        isLoading = isLoading,
    )

@OptIn(ExperimentalCoroutinesApi::class)
class DailySudokuViewModelTest : ShouldSpec(
    {
        lateinit var settingsScope: CoroutineScope
        lateinit var userSettings: UserSettings
        lateinit var repository: FakeSudokusRepository
        lateinit var clock: AdjustableClock

        beforeEach {
            clock = AdjustableClock(Instant.parse("2026-01-15T12:00:00Z"))
            settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
            userSettings = UserSettings(FakeSharedPreferences(), settingsScope)
            repository = FakeSudokusRepository()
        }

        afterEach { settingsScope.cancel() }

        fun newViewModel(): DailySudokuViewModel {
            val dispatcher = UnconfinedTestDispatcher()
            val generateDailySudoku =
                GenerateDailySudokuUseCase(GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator()), clock, dispatcher)
            return DailySudokuViewModel(
                userSettings,
                InitDailySudokusUseCase(
                    repository,
                    QueueSudokuSaveUseCase(repository, CoroutineScope(dispatcher), dispatcher),
                    generateDailySudoku,
                    clock,
                    dispatcher,
                ),
                ObserveDailySudokusUseCase(repository, userSettings, clock, dispatcher),
                clock,
            )
        }

        fun dailySudoku(
            created: LocalDateTime,
            completed: Boolean = false,
        ) = testSudoku(mode = GameMode.Daily(created.toLocalDate()), created = created, completed = completed)

        should("observe today's daily sudokus only while state is collected and map them to the UI state") {
            val today = dailySudoku(created = LocalDateTime.of(2026, 1, 15, 9, 0))
            repository.store(today)

            val viewModel = newViewModel()

            repository.activeObservers shouldBe 0
            viewModel.state.value shouldBe DailySudokuUiState()
            viewModel.state.test {
                expectMostRecentItem().shown() shouldBe ShownDailies(sudokus = listOf("separator", today.info.id.value), isLoading = false)
                repository.activeObservers shouldBe 1
            }
        }

        should("initialize today's daily sudoku once, also when state is collected again after the stop timeout") {
            runTest {
                val viewModel = newViewModel()

                viewModel.state.test { cancelAndIgnoreRemainingEvents() }
                advanceTimeBy(5_001)
                runCurrent()
                repository.activeObservers shouldBe 0
                repository.deleteSudokus(
                    listOf(
                        repository
                            .observeDailySummaries()
                            .first()
                            .single()
                            .info.id,
                    ),
                )
                viewModel.state.test {
                    runCurrent()
                    repository.activeObservers shouldBe 1
                    cancelAndIgnoreRemainingEvents()
                }

                repository.saves.map { it.info.mode to it.info.created } shouldBe
                    listOf(GameMode.Daily(LocalDate.of(2026, 1, 15)) to LocalDateTime.of(2026, 1, 15, 12, 0))
            }
        }

        should("init loads sudokus from observeDailySudokus and sets isLoading false on success") {
            val today = dailySudoku(created = LocalDateTime.of(2026, 1, 15, 9, 0))
            val lastMonth = dailySudoku(created = LocalDateTime.of(2025, 12, 10, 9, 0), completed = true)
            repository.store(lastMonth, today)

            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem().shown() shouldBe
                    ShownDailies(
                        sudokus = listOf("separator", today.info.id.value, "separator", lastMonth.info.id.value),
                        isLoading = false,
                    )
            }
            viewModel.loadFailed.value shouldBe false
        }

        should("init sets isLoading false and reports loadFailed when initDailySudokus throws") {
            repository.saveFailure = RuntimeException("init failed")

            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem() shouldBe DailySudokuUiState(isLoading = false)
            }
            viewModel.loadFailed.value shouldBe true
        }

        should("init sets isLoading false and reports loadFailed when observeDailySudokus throws") {
            repository.observed = { flow { throw IllegalStateException("observe failed") } }

            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem() shouldBe DailySudokuUiState(isLoading = false)
            }
            viewModel.loadFailed.value shouldBe true
        }

        should("onLoadFailureHandled clears a reported load failure") {
            repository.saveFailure = RuntimeException("init failed")
            val viewModel = newViewModel()
            viewModel.state.test { expectMostRecentItem() shouldBe DailySudokuUiState(isLoading = false) }
            viewModel.loadFailed.value shouldBe true

            viewModel.onLoadFailureHandled()

            viewModel.loadFailed.value shouldBe false
        }

        should("a CancellationException that does not cancel the init is a load failure that stops loading") {
            repository.saveFailure = CancellationException("timed out")

            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem() shouldBe DailySudokuUiState(isLoading = false)
            }
            viewModel.loadFailed.value shouldBe true
        }

        should("cancelling the view model scope during the init is no load failure") {
            runTest {
                val saveEntered = CompletableDeferred<Unit>()
                val saveGate = CompletableDeferred<Unit>()
                repository.beforeSave = {
                    saveEntered.complete(Unit)
                    saveGate.await()
                }

                val viewModel = newViewModel()
                viewModel.state.test {
                    saveEntered.await()
                    viewModel.viewModelScope.cancel()
                    cancelAndIgnoreRemainingEvents()
                }

                viewModel.loadFailed.value shouldBe false
            }
        }

        should("a retry after a failed init shows Loading until the init succeeds") {
            runTest {
                repository.saveFailure = RuntimeException("init failed")
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }
                viewModel.onLoadFailureHandled()
                advanceTimeBy(5_001)
                runCurrent()
                repository.saveFailure = null
                val saveGate = CompletableDeferred<Unit>()
                repository.beforeSave = { saveGate.await() }

                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem() shouldBe DailySudokuUiState()
                    viewModel.loadFailed.value shouldBe false
                    saveGate.complete(Unit)
                    runCurrent()
                    expectMostRecentItem().shown() shouldBe
                        ShownDailies(
                            sudokus =
                                listOf(
                                    "separator",
                                    repository.saves
                                        .single()
                                        .info.id.value,
                                ),
                            isLoading = false,
                        )
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

        should("an init cut off by the stop timeout is no load failure and runs again on the next return") {
            runTest {
                var saveCalls = 0
                val saveGate = CompletableDeferred<Unit>()
                repository.beforeSave = {
                    saveCalls++
                    saveGate.await()
                }
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }
                advanceTimeBy(5_001)
                runCurrent()
                viewModel.loadFailed.value shouldBe false
                repository.beforeSave = { saveCalls++ }

                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem().shown() shouldBe
                        ShownDailies(
                            sudokus =
                                listOf(
                                    "separator",
                                    repository.saves
                                        .single()
                                        .info.id.value,
                                ),
                            isLoading = false,
                        )
                    cancelAndIgnoreRemainingEvents()
                }

                saveCalls shouldBe 2
            }
        }

        should("a failed init is retried when the state is collected again after the stop timeout") {
            runTest {
                repository.saveFailure = RuntimeException("init failed")
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem() shouldBe DailySudokuUiState(isLoading = false)
                    cancelAndIgnoreRemainingEvents()
                }
                viewModel.loadFailed.value shouldBe true
                viewModel.onLoadFailureHandled()
                advanceTimeBy(5_001)
                runCurrent()
                repository.saveFailure = null

                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem().shown() shouldBe
                        ShownDailies(
                            sudokus =
                                listOf(
                                    "separator",
                                    repository.saves
                                        .single()
                                        .info.id.value,
                                ),
                            isLoading = false,
                        )
                    cancelAndIgnoreRemainingEvents()
                }

                viewModel.loadFailed.value shouldBe false
            }
        }

        should("a failed init raises the load failure again for each failed attempt") {
            runTest {
                repository.saveFailure = RuntimeException("init failed")
                val viewModel = newViewModel()

                viewModel.loadFailed.test {
                    awaitItem() shouldBe false
                    viewModel.state.test {
                        runCurrent()
                        cancelAndIgnoreRemainingEvents()
                    }
                    awaitItem() shouldBe true
                    viewModel.onLoadFailureHandled()
                    awaitItem() shouldBe false
                    advanceTimeBy(5_001)
                    runCurrent()
                    viewModel.state.test {
                        runCurrent()
                        cancelAndIgnoreRemainingEvents()
                    }
                    awaitItem() shouldBe true
                    expectNoEvents()
                }
            }
        }

        should("a retry after midnight initializes and observes the new day") {
            runTest {
                userSettings.dailyShowUncompleted = false
                repository.saveFailure = RuntimeException("init failed")
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }
                viewModel.loadFailed.value shouldBe true
                viewModel.onLoadFailureHandled()
                advanceTimeBy(5_001)
                runCurrent()
                repository.saveFailure = null
                clock.advanceTo(Instant.parse("2026-01-16T00:30:00Z"))

                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem().shown() shouldBe
                        ShownDailies(
                            sudokus =
                                listOf(
                                    "separator",
                                    repository.saves
                                        .single()
                                        .info.id.value,
                                ),
                            isLoading = false,
                        )
                    cancelAndIgnoreRemainingEvents()
                }

                repository.saves.map { it.info.mode } shouldBe listOf(GameMode.Daily(LocalDate.of(2026, 1, 16)))
            }
        }

        should("a state restart after midnight initializes the new day") {
            runTest {
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }
                advanceTimeBy(5_001)
                runCurrent()
                clock.advanceTo(Instant.parse("2026-01-16T00:30:00Z"))

                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem().shown() shouldBe
                        ShownDailies(
                            sudokus =
                                listOf(
                                    "separator",
                                    repository.saves
                                        .last()
                                        .info.id.value,
                                    repository.saves
                                        .first()
                                        .info.id.value,
                                ),
                            isLoading = false,
                        )
                    cancelAndIgnoreRemainingEvents()
                }

                repository.saves.map { it.info.mode } shouldBe
                    listOf(GameMode.Daily(LocalDate.of(2026, 1, 15)), GameMode.Daily(LocalDate.of(2026, 1, 16)))
            }
        }

        should("dailyShowUncompleted round-trips through the real UserSettings") {
            val viewModel = newViewModel()

            viewModel.dailyShowUncompleted = false

            viewModel.dailyShowUncompleted.shouldBeFalse()
            userSettings.dailyShowUncompleted.shouldBeFalse()
        }
    },
)
