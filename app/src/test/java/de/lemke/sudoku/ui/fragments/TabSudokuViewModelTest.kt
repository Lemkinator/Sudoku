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

import app.cash.turbine.test
import de.lemke.commonutils.data.FakeSharedPreferences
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
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.UnconfinedTestDispatcher

private const val GENERATE = "generate"
private const val SAVE = "save"

@OptIn(ExperimentalCoroutinesApi::class)
class TabSudokuViewModelTest : ShouldSpec(
    {
        var now = Instant.parse("2026-01-15T12:00:00Z")
        val clock =
            object : Clock() {
                override fun getZone(): ZoneId = ZoneOffset.UTC

                override fun withZone(zone: ZoneId): Clock = this

                override fun instant(): Instant = now
            }
        lateinit var settingsScope: CoroutineScope
        lateinit var userSettings: UserSettings
        lateinit var repository: FakeSudokusRepository
        val events = mutableListOf<String>()
        lateinit var viewModel: TabSudokuViewModel

        fun createViewModel(): TabSudokuViewModel {
            val dispatcher = UnconfinedTestDispatcher()
            val puzzleGenerator =
                PuzzleGenerator { size, difficulty, mode ->
                    events += GENERATE
                    TestPuzzleGenerator().generate(size, difficulty, mode)
                }
            return TabSudokuViewModel(
                userSettings,
                GenerateSudokuUseCase(GenerateFieldsUseCase(dispatcher, puzzleGenerator), clock, dispatcher),
                SaveSudokuUseCase(repository, dispatcher),
                ObserveRecentlyUpdatedNormalSudokuUseCase(repository, dispatcher),
                ObserveDailySudokuCompletedUseCase(repository, dispatcher),
                GameTime(clock, clock, TimeSource.Monotonic),
            )
        }

        beforeEach {
            now = Instant.parse("2026-01-15T12:00:00Z")
            settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
            userSettings = UserSettings(FakeSharedPreferences(), settingsScope)
            repository = FakeSudokusRepository()
            events.clear()
            repository.beforeSave = { events += SAVE }
            viewModel = createViewModel()
        }

        afterEach { settingsScope.cancel() }

        fun savedIds() = repository.saves.map { it.info.id }

        fun generations() = events.count { it == GENERATE }

        should("difficultySliderValue round-trips through the real UserSettings") {
            viewModel.difficultySliderValue = 3
            viewModel.difficultySliderValue shouldBe 3
            userSettings.difficultySliderValue shouldBe 3
        }

        should("newGameSize round-trips through the real UserSettings") {
            viewModel.newGameSize = SudokuSize.SIXTEEN
            viewModel.newGameSize shouldBe SudokuSize.SIXTEEN
            userSettings.newGameSize shouldBe SudokuSize.SIXTEEN
        }

        should("onNewGame generates then saves the sudoku, in order, and reports it created") {
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)

            viewModel.newGame.value shouldBe NewGame.Created(savedIds().single())
            events shouldBe listOf(GENERATE, SAVE)
            val save = repository.saves.single()
            Triple(save.info.size, save.info.difficulty, save.info.mode) shouldBe Triple(SudokuSize.NINE, Difficulty.HARD, GameMode.Normal)
        }

        should("onNewGame reports generating until the sudoku is saved") {
            val saved = CompletableDeferred<Unit>()
            repository.beforeSave = { saved.await() }

            viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

            viewModel.newGame.value shouldBe NewGame.Generating
            repository.saves shouldBe emptyList()
            saved.complete(Unit)
            viewModel.newGame.value shouldBe NewGame.Created(savedIds().single())
        }

        should("a second onNewGame while generating generates once") {
            val saved = CompletableDeferred<Unit>()
            repository.beforeSave = { saved.await() }

            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)
            saved.complete(Unit)

            generations() shouldBe 1
            repository.saves.size shouldBe 1
        }

        should("onNewGame while a created sudoku is not handled yet keeps that sudoku") {
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)

            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)

            viewModel.newGame.value shouldBe NewGame.Created(savedIds().single())
            generations() shouldBe 1
        }

        should("onNewGameHandled opens the game, and the next onNewGame generates again") {
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)
            val first = viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>()

            viewModel.onNewGameHandled(first)

            viewModel.newGame.value shouldBe NewGame.Opened
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)
            val second = savedIds().last()
            second shouldNotBe first.sudokuId
            viewModel.newGame.value shouldBe NewGame.Created(second)
            generations() shouldBe 2
        }

        should("onStartTabStopped returns an opened game to idle") {
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)
            viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())

            viewModel.onStartTabStopped()

            viewModel.newGame.value shouldBe NewGame.Idle
        }

        should("onStartTabStopped keeps a created game that is not opened yet") {
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)

            viewModel.onStartTabStopped()

            viewModel.newGame.value shouldBe NewGame.Created(savedIds().single())
        }

        should("onNewGameHandled for another sudoku keeps the pending one") {
            viewModel.onNewGame(SudokuSize.NINE, Difficulty.HARD)

            viewModel.onNewGameHandled(NewGame.Created(testSudoku().info.id))

            viewModel.newGame.value shouldBe NewGame.Created(savedIds().single())
        }

        should("startTab is Loading until the first load completes") {
            val loadStarted = CompletableDeferred<Unit>()
            repository.observedRecentlyUpdatedNormal = { it.onStart { loadStarted.await() } }
            viewModel = createViewModel()

            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loading
                loadStarted.complete(Unit)
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
            }
        }

        should("startTab offers no continuable sudoku when there is no sudoku") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
            }
        }

        should("startTab offers no continuable sudoku when the recent sudoku is already completed") {
            repository.store(testSudoku(completed = true))

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
            }
        }

        should("startTab offers no continuable sudoku when the recent sudoku's error limit is reached") {
            val fresh = testSudoku()
            val sudoku = fresh.copy(info = fresh.info.copy(errorsMade = userSettings.errorLimit))
            repository.store(sudoku)

            sudoku.info.errorLimitReached(userSettings.errorLimit).shouldBeTrue()
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
            }
        }

        should("startTab offers the sudoku when it is neither completed nor error-limit-reached") {
            val sudoku = testSudoku()
            repository.store(sudoku)

            sudoku.info.errorLimitReached(userSettings.errorLimit).shouldBeFalse()
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = sudoku.summary(), dailyCompleted = false)
            }
        }

        should("startTab withdraws the sudoku when the error limit drops to its errors") {
            val fresh = testSudoku()
            val sudoku = fresh.copy(info = fresh.info.copy(errorsMade = 2))
            userSettings.errorLimit = 3
            repository.store(sudoku)

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = sudoku.summary(), dailyCompleted = false)

                userSettings.errorLimit = 2

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
            }
        }

        should("startTab offers a sudoku that is saved while it is collected") {
            val sudoku = testSudoku()

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)

                repository.saveSudoku(sudoku)

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = sudoku.summary(), dailyCompleted = false)
            }
        }

        should("startTab reports the daily completed when today's daily sudoku is completed") {
            repository.store(testSudoku(mode = GameMode.Daily(LocalDate.now(clock)), created = LocalDateTime.now(clock), completed = true))

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = true)
            }
        }

        should("startTab reports the daily open when only an earlier daily and a normal sudoku are completed") {
            repository.store(
                testSudoku(mode = GameMode.Daily(LocalDate.now(clock)), created = LocalDateTime.now(clock)),
                testSudoku(
                    mode = GameMode.Daily(LocalDate.now(clock).minusDays(1)),
                    created = LocalDateTime.now(clock).minusDays(1),
                    completed = true,
                ),
                testSudoku(completed = true),
            )

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
            }
        }

        should("startTab reports the daily completed once the daily is completed while it is collected") {
            val open = testSudoku(mode = GameMode.Daily(LocalDate.now(clock)), created = LocalDateTime.now(clock))
            repository.store(open)

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)

                repository.saveSudoku(
                    testSudoku(
                        sudokuId = open.info.id,
                        mode = GameMode.Daily(LocalDate.now(clock)),
                        created = LocalDateTime.now(clock),
                        completed = true,
                    ),
                )

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = true)
            }
        }

        should("startTab keeps no continuable sudoku from a new-game tap until the tab stops, then offers the new sudoku") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)

                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())
                expectNoEvents()

                viewModel.onStartTabStopped()

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = repository.saves.single().summary(), dailyCompleted = false)
            }
        }

        should("startTab keeps the continuable sudoku from a new-game tap until the tab stops, then offers the new sudoku") {
            val earlier = testSudoku(created = LocalDateTime.of(2026, 1, 1, 10, 0))
            repository.store(earlier)

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = earlier.summary(), dailyCompleted = false)

                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                expectNoEvents()
                viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())
                expectNoEvents()

                viewModel.onStartTabStopped()

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = repository.saves.single().summary(), dailyCompleted = false)
            }
        }

        should("startTab shows the held state to a collector that joins while the new game is on its way") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
            }

            viewModel.startTab.test {
                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                expectNoEvents()
            }
        }

        should("startTab keeps the state when the tab stops while the created game is not opened yet") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

                viewModel.onStartTabStopped()

                expectNoEvents()
            }
        }

        should("startTab offers the new sudoku when the tab resumes after it paused behind the opened game") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())
                viewModel.onStartTabPaused()
                expectNoEvents()

                viewModel.onStartTabResumed()

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = repository.saves.single().summary(), dailyCompleted = false)
            }
            viewModel.newGame.value shouldBe NewGame.Idle
        }

        should("startTab keeps the state when the tab resumes without having paused behind the opened game") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())

                viewModel.onStartTabResumed()

                expectNoEvents()
            }
            viewModel.newGame.value shouldBe NewGame.Opened
        }

        should("startTab keeps the state when the tab pauses and resumes while the new game generates") {
            val saved = CompletableDeferred<Unit>()
            repository.beforeSave = { saved.await() }
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

                viewModel.onStartTabPaused()
                viewModel.onStartTabResumed()

                viewModel.newGame.value shouldBe NewGame.Generating
                expectNoEvents()

                saved.complete(Unit)

                viewModel.newGame.value shouldBe NewGame.Created(savedIds().single())
                expectNoEvents()
            }
        }

        should("startTab keeps the state when the tab pauses and resumes while the created game is not opened yet") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

                viewModel.onStartTabPaused()
                viewModel.onStartTabResumed()

                viewModel.newGame.value shouldBe NewGame.Created(savedIds().single())
                expectNoEvents()
            }
        }

        should("startTab offers the new sudoku when the tab stops after it paused behind the opened game") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())
                viewModel.onStartTabPaused()

                viewModel.onStartTabStopped()

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = repository.saves.single().summary(), dailyCompleted = false)
            }
        }

        should("startTab keeps the state when the tab shows again while the created game is not opened yet") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)

                viewModel.onStartTabShown()

                expectNoEvents()
            }
        }

        should("startTab keeps the state when the tab shows again while the game is opened") {
            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
                viewModel.onNewGame(SudokuSize.FOUR, Difficulty.EASY)
                viewModel.onNewGameHandled(viewModel.newGame.value.shouldBeInstanceOf<NewGame.Created>())

                viewModel.onStartTabShown()

                expectNoEvents()
            }
        }

        should("startTab reports the daily open once the clock passes midnight and the tab shows again") {
            val yesterday = LocalDate.of(2026, 1, 14)
            repository.store(testSudoku(mode = GameMode.Daily(yesterday), created = yesterday.atStartOfDay(), completed = true))
            now = Instant.parse("2026-01-14T23:59:00Z")
            viewModel.onStartTabShown()

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = true)

                now = Instant.parse("2026-01-15T00:01:00Z")
                viewModel.onStartTabShown()

                awaitItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = false)
            }
        }

        should("startTab changes nothing when the tab shows again on the same day") {
            val today = LocalDate.of(2026, 1, 15)
            repository.store(testSudoku(mode = GameMode.Daily(today), created = today.atStartOfDay(), completed = true))

            viewModel.startTab.test {
                expectMostRecentItem() shouldBe StartTabUiState.Loaded(continuable = null, dailyCompleted = true)

                now = Instant.parse("2026-01-15T23:59:00Z")
                viewModel.onStartTabShown()

                expectNoEvents()
            }
        }
    },
)
