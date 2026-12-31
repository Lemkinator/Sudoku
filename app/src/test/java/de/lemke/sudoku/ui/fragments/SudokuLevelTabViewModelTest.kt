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

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.GenerateFieldsUseCase
import de.lemke.sudoku.domain.GenerateSudokuLevelUseCase
import de.lemke.sudoku.domain.GetMaxSudokuLevelUseCase
import de.lemke.sudoku.domain.InitSudokuLevelUseCase
import de.lemke.sudoku.domain.ObserveSudokuLevelUseCase
import de.lemke.sudoku.domain.PuzzleGenerator
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.TestPuzzleGenerator
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuListItem.SudokuItem
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testLevelSudoku
import de.lemke.sudoku.testSudoku
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private data class ShownLevels(
    val levels: List<Pair<SudokuId, String>>,
    val isLoading: Boolean,
    val isGeneratingNextLevel: Boolean,
    val hasNextLevelToStart: Boolean,
)

private fun SudokuLevelTabUiState.shown() =
    ShownLevels(
        levels = sudokuLevel.map { item -> (item as SudokuItem).summary.info.id to item.label },
        isLoading = isLoading,
        isGeneratingNextLevel = isGeneratingNextLevel,
        hasNextLevelToStart = hasNextLevelToStart,
    )

private fun Sudoku.withSeconds(seconds: Int): Sudoku = copy(info = info.copy(seconds = seconds))

private val SudokuLevelTabUiState.topLevel: Sudoku get() = checkNotNull(nextLevel)

@OptIn(ExperimentalCoroutinesApi::class)
class SudokuLevelTabViewModelTest : ShouldSpec(
    {
        lateinit var repository: FakeSudokusRepository

        beforeEach {
            repository = FakeSudokusRepository()
        }

        fun newViewModel(
            savedStateHandle: SavedStateHandle = SavedStateHandle(mapOf(SudokuLevelTab.KEY_SIZE to 4)),
            puzzleGenerator: PuzzleGenerator = TestPuzzleGenerator(),
            generateDispatcher: CoroutineDispatcher? = null,
        ): SudokuLevelTabViewModel {
            val dispatcher = UnconfinedTestDispatcher()
            val generateSudokuLevel =
                GenerateSudokuLevelUseCase(
                    GenerateFieldsUseCase(dispatcher, puzzleGenerator),
                    Clock.systemUTC(),
                    generateDispatcher ?: dispatcher,
                )
            val getMaxSudokuLevel = GetMaxSudokuLevelUseCase(repository, dispatcher)
            return SudokuLevelTabViewModel(
                InitSudokuLevelUseCase(repository, generateSudokuLevel, getMaxSudokuLevel, dispatcher),
                ObserveSudokuLevelUseCase(repository, dispatcher),
                getMaxSudokuLevel,
                generateSudokuLevel,
                SaveSudokuUseCase(repository, dispatcher),
                savedStateHandle,
            )
        }

        should("fail fast when the saved state handle has no size entry") {
            repository.store(testSudoku(mode = GameMode.Level(2)))

            val error = shouldThrow<IllegalStateException> { newViewModel(SavedStateHandle()) }
            error.message shouldBe "Missing size argument"
            repository.saves shouldBe emptyList()
        }

        should("size is read from the saved state handle when present") {
            repository.store(testLevelSudoku(SudokuSize.NINE, level = 2))

            newViewModel(SavedStateHandle(mapOf(SudokuLevelTab.KEY_SIZE to 9))).state.test { cancelAndIgnoreRemainingEvents() }

            repository.saves.map { it.info.size.value to it.info.mode } shouldBe listOf(9 to GameMode.Level(1))
        }

        should("observe the level only while state is collected") {
            val level = testSudoku(mode = GameMode.Level(1))

            val viewModel = newViewModel()
            repository.store(level)

            repository.activeObservers shouldBe 0
            viewModel.state.value shouldBe SudokuLevelTabUiState()
            viewModel.state.test {
                expectMostRecentItem().shown() shouldBe
                    ShownLevels(
                        levels = listOf(level.info.id to "1"),
                        isLoading = false,
                        isGeneratingNextLevel = false,
                        hasNextLevelToStart = false,
                    )
                repository.activeObservers shouldBe 1
            }
        }

        should("a completed top level emitted twice generates the next level once and reveals it once") {
            runTest {
                val completedLevel = testSudoku(mode = GameMode.Level(1), completed = true)
                repository.store(completedLevel)
                val viewModel = newViewModel()

                viewModel.state.test {
                    advanceUntilIdle()
                    val nextLevel = viewModel.state.value.topLevel
                    nextLevel.info.mode shouldBe GameMode.Level(2)
                    viewModel.reveal.value shouldBe nextLevel.info.id
                    viewModel.onRevealHandled(nextLevel.info.id)
                    repository.store(completedLevel.withSeconds(30))
                    advanceUntilIdle()

                    val shown = expectMostRecentItem()
                    shown.shown() shouldBe
                        ShownLevels(
                            levels = listOf(nextLevel.info.id to "2", completedLevel.info.id to "1"),
                            isLoading = false,
                            isGeneratingNextLevel = false,
                            hasNextLevelToStart = true,
                        )
                    (shown.sudokuLevel[1] as SudokuItem).summary.info.seconds shouldBe 30
                }
                viewModel.reveal.value shouldBe null
            }
        }

        should("a re-emission right after the next level shows reveals it once") {
            runTest {
                val completedLevel = testSudoku(mode = GameMode.Level(1), completed = true)
                repository.store(completedLevel)
                val viewModel = newViewModel()

                viewModel.state.test {
                    runCurrent()
                    val nextLevel = viewModel.state.value.topLevel
                    viewModel.reveal.value shouldBe nextLevel.info.id
                    viewModel.onRevealHandled(nextLevel.info.id)
                    repository.store(completedLevel.withSeconds(30))
                    advanceUntilIdle()
                    cancelAndIgnoreRemainingEvents()
                }

                viewModel.reveal.value shouldBe null
            }
        }

        should("collecting state again after the stop timeout shows the same next level without generating another") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
                val viewModel = newViewModel()
                lateinit var nextLevel: Sudoku
                viewModel.state.test {
                    advanceUntilIdle()
                    nextLevel = expectMostRecentItem().topLevel
                }
                advanceTimeBy(5_001)
                runCurrent()
                repository.activeObservers shouldBe 0

                viewModel.state.test {
                    advanceUntilIdle()
                    repository.activeObservers shouldBe 1
                    expectMostRecentItem().topLevel shouldBeSameInstanceAs nextLevel
                }
                nextLevel.info.mode shouldBe GameMode.Level(2)
            }
        }

        should("returning after the stop timeout with the next level cached never shows the generating state") {
            runTest {
                val completedLevel = testSudoku(mode = GameMode.Level(1), completed = true)
                repository.store(completedLevel)
                val viewModel = newViewModel()
                lateinit var nextLevel: Sudoku
                viewModel.state.test {
                    advanceUntilIdle()
                    nextLevel = expectMostRecentItem().topLevel
                }
                advanceTimeBy(5_001)
                runCurrent()
                val maxLevel = CompletableDeferred<Unit>()
                repository.beforeGetMaxSudokuLevel = { maxLevel.await() }
                val levelWithNext =
                    ShownLevels(
                        levels = listOf(nextLevel.info.id to "2", completedLevel.info.id to "1"),
                        isLoading = false,
                        isGeneratingNextLevel = false,
                        hasNextLevelToStart = true,
                    )

                viewModel.state.test {
                    runCurrent()
                    repository.activeObservers shouldBe 1
                    viewModel.state.value.shown() shouldBe levelWithNext
                    maxLevel.complete(Unit)
                    advanceUntilIdle()
                    expectMostRecentItem().shown() shouldBe levelWithNext
                    expectNoEvents()
                }
            }
        }

        should("a missing next level shows the generating state only while it is generated") {
            runTest {
                val maxLevel = CompletableDeferred<Unit>()
                repository.beforeGetMaxSudokuLevel = { maxLevel.await() }
                val viewModel = newViewModel(generateDispatcher = StandardTestDispatcher(testScheduler))

                viewModel.state.test {
                    runCurrent()
                    viewModel.state.value shouldBe SudokuLevelTabUiState()
                    maxLevel.complete(Unit)
                    viewModel.state.value shouldBe SudokuLevelTabUiState(isGeneratingNextLevel = true)
                    advanceUntilIdle()
                    val shown = expectMostRecentItem()
                    shown.shown() shouldBe
                        ShownLevels(
                            levels = listOf(shown.topLevel.info.id to "1"),
                            isLoading = false,
                            isGeneratingNextLevel = false,
                            hasNextLevelToStart = true,
                        )
                }
            }
        }

        should("a top level completed while state is not collected shows a new next level once collected again") {
            runTest {
                val level = testSudoku(mode = GameMode.Level(1))
                repository.store(level)
                val viewModel = newViewModel()
                viewModel.state.test {
                    advanceUntilIdle()
                    cancelAndIgnoreRemainingEvents()
                }
                advanceTimeBy(5_001)
                runCurrent()

                repository.store(testSudoku(mode = GameMode.Level(1), completed = true, sudokuId = level.info.id))
                viewModel.state.value.hasNextLevelToStart shouldBe false
                viewModel.reveal.value shouldBe null

                lateinit var nextLevel: Sudoku
                viewModel.state.test {
                    advanceUntilIdle()
                    val shown = expectMostRecentItem()
                    nextLevel = shown.topLevel
                    shown.shown() shouldBe
                        ShownLevels(
                            levels = listOf(nextLevel.info.id to "2", level.info.id to "1"),
                            isLoading = false,
                            isGeneratingNextLevel = false,
                            hasNextLevelToStart = true,
                        )
                }
                viewModel.reveal.value shouldBe nextLevel.info.id
            }
        }

        should("init sets isLoading false and reports loadFailed when initSudokuLevel throws") {
            repository.store(testSudoku(mode = GameMode.Level(2)))
            repository.saveFailure = RuntimeException("init failed")

            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false)
            }
            viewModel.loadFailed.value shouldBe true
        }

        should("a failed initSudokuLevel is retried when the state is collected again after the stop timeout") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(2)))
                repository.saveFailure = RuntimeException("init failed")
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false)
                    cancelAndIgnoreRemainingEvents()
                }
                viewModel.loadFailed.value shouldBe true
                viewModel.onLoadFailureHandled()
                advanceTimeBy(5_001)
                runCurrent()
                repository.saveFailure = null

                viewModel.state.test {
                    runCurrent()
                    val shown = expectMostRecentItem().shown()
                    shown.isLoading shouldBe false
                    shown.levels.map { it.second } shouldBe listOf("2", "1")
                    cancelAndIgnoreRemainingEvents()
                }

                viewModel.loadFailed.value shouldBe false
            }
        }

        should("a failed initSudokuLevel raises the load failure again for each failed attempt") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(2)))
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

        should("a successful initSudokuLevel is not repeated when the state is collected again after the stop timeout") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(2)))
                var initCalls = 0
                repository.beforeGetMaxSudokuLevel = { initCalls++ }
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }
                advanceTimeBy(5_001)
                runCurrent()

                viewModel.state.test {
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }

                initCalls shouldBe 1
            }
        }

        should("onLoadFailureHandled clears a reported load failure") {
            repository.store(testSudoku(mode = GameMode.Level(2)))
            repository.saveFailure = RuntimeException("init failed")
            val viewModel = newViewModel()
            viewModel.state.test { expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false) }
            viewModel.loadFailed.value shouldBe true

            viewModel.onLoadFailureHandled()

            viewModel.loadFailed.value shouldBe false
        }

        should("a CancellationException that does not cancel initSudokuLevel is a load failure that stops loading") {
            repository.store(testSudoku(mode = GameMode.Level(2)))
            repository.saveFailure = CancellationException("timed out")

            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false)
            }
            viewModel.loadFailed.value shouldBe true
        }

        should("cancelling the view model scope during initSudokuLevel is no load failure") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(2)))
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

        should("a retry after a failed initSudokuLevel shows Loading until the init succeeds") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(2)))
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
                val initGate = CompletableDeferred<Unit>()
                repository.beforeGetMaxSudokuLevel = { initGate.await() }

                viewModel.state.test {
                    runCurrent()
                    expectMostRecentItem() shouldBe SudokuLevelTabUiState()
                    viewModel.loadFailed.value shouldBe false
                    initGate.complete(Unit)
                    runCurrent()
                    val shown = expectMostRecentItem().shown()
                    shown.isLoading shouldBe false
                    shown.levels.map { it.second } shouldBe listOf("2", "1")
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

        should("an initSudokuLevel cut off by the stop timeout is no load failure and runs again on the next return") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(2)))
                var initCalls = 0
                val initGate = CompletableDeferred<Unit>()
                repository.beforeGetMaxSudokuLevel = {
                    initCalls++
                    initGate.await()
                }
                val viewModel = newViewModel()
                viewModel.state.test {
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }
                advanceTimeBy(5_001)
                runCurrent()
                viewModel.loadFailed.value shouldBe false
                repository.beforeGetMaxSudokuLevel = { initCalls++ }

                viewModel.state.test {
                    runCurrent()
                    val shown = expectMostRecentItem().shown()
                    shown.isLoading shouldBe false
                    shown.levels.map { it.second } shouldBe listOf("2", "1")
                    cancelAndIgnoreRemainingEvents()
                }

                initCalls shouldBe 2
            }
        }

        should("a non-empty, non-completed emission sets state directly without a reveal") {
            val level = testSudoku(mode = GameMode.Level(1))
            repository.store(level)

            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem().shown() shouldBe
                    ShownLevels(
                        levels = listOf(level.info.id to "1"),
                        isLoading = false,
                        isGeneratingNextLevel = false,
                        hasNextLevelToStart = false,
                    )
            }
            viewModel.reveal.value shouldBe null
        }

        should("an empty emission generates the next level and reveals it with the same dispatch") {
            runTest {
                val viewModel = newViewModel()

                viewModel.state.test {
                    val nextLevel = viewModel.state.value.topLevel
                    viewModel.reveal.value shouldBe nextLevel.info.id
                    testScheduler.currentTime shouldBe 0
                    expectMostRecentItem().shown() shouldBe
                        ShownLevels(
                            levels = listOf(nextLevel.info.id to "1"),
                            isLoading = false,
                            isGeneratingNextLevel = false,
                            hasNextLevelToStart = true,
                        )
                }
            }
        }

        should("a completed first item generates the next level and reveals it with the same dispatch") {
            runTest {
                val completedLevel = testSudoku(mode = GameMode.Level(1), completed = true)
                repository.store(completedLevel)

                val viewModel = newViewModel()

                viewModel.state.test {
                    val nextLevel = viewModel.state.value.topLevel
                    viewModel.reveal.value shouldBe nextLevel.info.id
                    testScheduler.currentTime shouldBe 0
                    expectMostRecentItem().shown() shouldBe
                        ShownLevels(
                            levels = listOf(nextLevel.info.id to "2", completedLevel.info.id to "1"),
                            isLoading = false,
                            isGeneratingNextLevel = false,
                            hasNextLevelToStart = true,
                        )
                }
            }
        }

        should("a generateSudokuLevel failure on the first emission stops loading and generating and reports loadFailed") {
            val viewModel = newViewModel(puzzleGenerator = PuzzleGenerator { _, _, _ -> throw IllegalStateException("generate failed") })

            viewModel.state.test {
                expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false, isGeneratingNextLevel = false)
            }
            viewModel.loadFailed.value shouldBe true
        }

        should("an observeSudokuLevel failure stops loading and reports loadFailed again for a collection after the stop timeout") {
            runTest {
                repository.observed = { flow { throw IllegalStateException("observe failed") } }
                val viewModel = newViewModel()

                viewModel.state.test { expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false) }
                viewModel.loadFailed.value shouldBe true
                viewModel.onLoadFailureHandled()
                advanceTimeBy(5_001)
                runCurrent()
                viewModel.state.test { expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false) }

                repository.observeCalls shouldBe 2
                viewModel.loadFailed.value shouldBe true
            }
        }

        should("a CancellationException from generateSudokuLevel that does not cancel the collector is a load failure") {
            val viewModel = newViewModel(puzzleGenerator = PuzzleGenerator { _, _, _ -> throw CancellationException("timed out") })

            viewModel.state.test {
                expectMostRecentItem() shouldBe SudokuLevelTabUiState(isLoading = false, isGeneratingNextLevel = false)
            }
            viewModel.loadFailed.value shouldBe true
        }

        should("a newer next level replaces the pending reveal, a stale handled id keeps it and its own id clears it") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
                val viewModel = newViewModel()

                viewModel.state.test {
                    advanceUntilIdle()
                    val levelTwo = viewModel.state.value.topLevel
                    levelTwo.info.mode shouldBe GameMode.Level(2)
                    viewModel.reveal.value shouldBe levelTwo.info.id
                    repository.store(testSudoku(mode = GameMode.Level(2), completed = true))
                    advanceUntilIdle()
                    val levelThree = viewModel.state.value.topLevel
                    levelThree.info.mode shouldBe GameMode.Level(3)
                    viewModel.reveal.value shouldBe levelThree.info.id

                    viewModel.onRevealHandled(levelTwo.info.id)
                    viewModel.reveal.value shouldBe levelThree.info.id

                    viewModel.onRevealHandled(levelThree.info.id)
                    viewModel.reveal.value shouldBe null
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

        should("confirming an id that is neither the offered next level nor a saved level is refused and reloads the list") {
            repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
            val viewModel = newViewModel()
            val staleNextLevel = testSudoku(mode = GameMode.Level(2))

            viewModel.state.test {
                expectMostRecentItem().hasNextLevelToStart shouldBe true

                viewModel.confirmSudokuStart(staleNextLevel.info.id)
                cancelAndIgnoreRemainingEvents()
            }

            viewModel.levelStart.value shouldBe LevelStart.Idle
            repository.saves shouldBe emptyList()
            repository.observeCalls shouldBe 2
        }

        should("confirming the top row without a next level to start opens it without saving") {
            val level = testSudoku(mode = GameMode.Level(1))
            repository.store(level)
            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem().hasNextLevelToStart shouldBe false

                viewModel.confirmSudokuStart(level.info.id)
            }

            viewModel.levelStart.value shouldBe LevelStart.Open(level.info.id)
            repository.saves shouldBe emptyList()
        }

        should("confirming a row other than the offered next level opens that row without saving it or the next level") {
            val completed = testSudoku(mode = GameMode.Level(1), completed = true)
            repository.store(completed)
            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem().hasNextLevelToStart shouldBe true

                viewModel.confirmSudokuStart(completed.info.id)
                cancelAndIgnoreRemainingEvents()
            }

            viewModel.levelStart.value shouldBe LevelStart.Open(completed.info.id)
            repository.saves shouldBe emptyList()
        }

        should("confirming the next level saves it and then opens it when its level is above the saved max level") {
            repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
            val viewModel = newViewModel()
            lateinit var nextLevel: Sudoku

            viewModel.state.test {
                val shown = expectMostRecentItem()
                shown.hasNextLevelToStart shouldBe true
                nextLevel = shown.topLevel

                viewModel.confirmSudokuStart(nextLevel.info.id)
                cancelAndIgnoreRemainingEvents()
            }

            viewModel.levelStart.value shouldBe LevelStart.Open(nextLevel.info.id)
            repository.saves.map { it.info.id } shouldBe listOf(nextLevel.info.id)
        }

        should("confirming the next level returns to idle without saving it when its level is already saved") {
            repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
            repository.observed = { it.take(1) }
            val viewModel = newViewModel()
            lateinit var nextLevel: Sudoku

            viewModel.state.test {
                val shown = expectMostRecentItem()
                shown.hasNextLevelToStart shouldBe true
                nextLevel = shown.topLevel
                repository.store(nextLevel)
                repository.observed = { it }

                viewModel.confirmSudokuStart(nextLevel.info.id)

                expectMostRecentItem().hasNextLevelToStart shouldBe false
            }

            viewModel.levelStart.value shouldBe LevelStart.Idle
            repository.saves shouldBe emptyList()
            viewModel.reveal.value shouldBe nextLevel.info.id
            viewModel.loadFailed.value shouldBe false
            repository.observeCalls shouldBe 2
        }

        should("a next-level start refused after the level list failed reloads the list, which then shows the saved level") {
            runTest {
                val completedLevel = testSudoku(mode = GameMode.Level(1), completed = true)
                repository.store(completedLevel)
                val listFailure = CompletableDeferred<Unit>()
                repository.observed = { upstream ->
                    flow {
                        emit(upstream.first())
                        listFailure.await()
                        error("observe failed")
                    }
                }
                val viewModel = newViewModel()

                viewModel.state.test {
                    advanceUntilIdle()
                    val shown = expectMostRecentItem()
                    shown.hasNextLevelToStart shouldBe true
                    val nextLevel = shown.topLevel
                    repository.store(nextLevel)
                    repository.observed = { it }
                    listFailure.complete(Unit)
                    advanceUntilIdle()
                    viewModel.loadFailed.value shouldBe true
                    viewModel.onLoadFailureHandled()

                    viewModel.confirmSudokuStart(nextLevel.info.id)
                    advanceUntilIdle()

                    expectMostRecentItem().shown() shouldBe
                        ShownLevels(
                            levels = listOf(nextLevel.info.id to "2", completedLevel.info.id to "1"),
                            isLoading = false,
                            isGeneratingNextLevel = false,
                            hasNextLevelToStart = false,
                        )
                }
                viewModel.levelStart.value shouldBe LevelStart.Idle
                viewModel.loadFailed.value shouldBe false
                repository.saves shouldBe emptyList()
            }
        }

        should("a next-level start refused after the level list failed reloads the list, which reports the load failure again") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
                val listFailure = CompletableDeferred<Unit>()
                repository.observed = { upstream ->
                    flow {
                        emit(upstream.first())
                        listFailure.await()
                        error("observe failed")
                    }
                }
                val viewModel = newViewModel()

                viewModel.state.test {
                    advanceUntilIdle()
                    val shown = expectMostRecentItem()
                    shown.hasNextLevelToStart shouldBe true
                    val nextLevel = shown.topLevel
                    repository.store(nextLevel)
                    repository.observed = { flow { throw IllegalStateException("observe failed again") } }
                    listFailure.complete(Unit)
                    advanceUntilIdle()
                    viewModel.loadFailed.value shouldBe true
                    viewModel.onLoadFailureHandled()

                    viewModel.confirmSudokuStart(nextLevel.info.id)
                    advanceUntilIdle()

                    viewModel.loadFailed.value shouldBe true
                    cancelAndIgnoreRemainingEvents()
                }
                viewModel.levelStart.value shouldBe LevelStart.Idle
                repository.saves shouldBe emptyList()
                repository.observeCalls shouldBe 2
            }
        }

        should("a failed next-level save ends the start as failed and keeps the next level reveal pending") {
            repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
            repository.saveFailure = IllegalStateException("insert failed")
            val viewModel = newViewModel()
            lateinit var nextLevel: Sudoku

            viewModel.state.test {
                val shown = expectMostRecentItem()
                shown.hasNextLevelToStart shouldBe true
                nextLevel = shown.topLevel

                viewModel.confirmSudokuStart(nextLevel.info.id)
            }

            viewModel.levelStart.value shouldBe LevelStart.Failed
            viewModel.reveal.value shouldBe nextLevel.info.id
        }

        should("a next-level save that a CancellationException ends without cancelling the view model scope is a failed start") {
            repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
            val saveAttempts = mutableListOf<SudokuId>()
            repository.beforeSave = { saveAttempts += it.info.id }
            repository.saveFailure = CancellationException("timed out")
            val viewModel = newViewModel()
            lateinit var nextLevel: Sudoku

            viewModel.state.test {
                val shown = expectMostRecentItem()
                shown.hasNextLevelToStart shouldBe true
                nextLevel = shown.topLevel

                viewModel.confirmSudokuStart(nextLevel.info.id)
            }

            viewModel.levelStart.value shouldBe LevelStart.Failed
            saveAttempts shouldBe listOf(nextLevel.info.id)
        }

        should("cancelling the view model scope during the next-level save is no failed start") {
            repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
            val viewModel = newViewModel()

            viewModel.state.test {
                val nextLevel = expectMostRecentItem().topLevel
                repository.beforeSave = { CompletableDeferred<Unit>().await() }

                viewModel.confirmSudokuStart(nextLevel.info.id)
                viewModel.viewModelScope.cancel()
                cancelAndIgnoreRemainingEvents()
            }

            viewModel.levelStart.value shouldNotBe LevelStart.Failed
        }

        should("handling another id keeps the pending reveal and handling its own id clears it") {
            repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
            val viewModel = newViewModel()
            viewModel.state.test { expectMostRecentItem().hasNextLevelToStart shouldBe true }
            val nextLevel = viewModel.state.value.topLevel
            viewModel.reveal.value shouldBe nextLevel.info.id

            viewModel.onRevealHandled(testSudoku(mode = GameMode.Level(1)).info.id)
            viewModel.reveal.value shouldBe nextLevel.info.id

            viewModel.onRevealHandled(nextLevel.info.id)
            viewModel.reveal.value shouldBe null
        }

        should("a second confirm while the next level saves is refused and saves it once") {
            runTest {
                repository.store(testSudoku(mode = GameMode.Level(1), completed = true))
                val saveGate = CompletableDeferred<Unit>()
                repository.beforeSave = { saveGate.await() }
                val viewModel = newViewModel()
                lateinit var nextLevel: Sudoku

                viewModel.state.test {
                    val shown = expectMostRecentItem()
                    shown.hasNextLevelToStart shouldBe true
                    nextLevel = shown.topLevel

                    viewModel.confirmSudokuStart(nextLevel.info.id)
                    runCurrent()
                    viewModel.levelStart.value shouldBe LevelStart.Running
                    viewModel.confirmSudokuStart(nextLevel.info.id)
                    viewModel.confirmSudokuStart(testSudoku(mode = GameMode.Level(1), completed = true).info.id)
                    viewModel.levelStart.value shouldBe LevelStart.Running
                    saveGate.complete(Unit)
                    runCurrent()
                    cancelAndIgnoreRemainingEvents()
                }

                viewModel.levelStart.value shouldBe LevelStart.Open(nextLevel.info.id)
                repository.saves.map { it.info.id } shouldBe listOf(nextLevel.info.id)
            }
        }

        should("handling the current result returns to idle and a repeated start opens the level again") {
            val level = testSudoku(mode = GameMode.Level(1))
            repository.store(level)
            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem()
                viewModel.confirmSudokuStart(level.info.id)

                viewModel.onLevelStartHandled(LevelStart.Open(level.info.id))

                viewModel.levelStart.value shouldBe LevelStart.Idle
                viewModel.confirmSudokuStart(level.info.id)
                viewModel.levelStart.value shouldBe LevelStart.Open(level.info.id)
                cancelAndIgnoreRemainingEvents()
            }
        }

        should("handling a stale result keeps the current result") {
            val level = testSudoku(mode = GameMode.Level(1))
            val otherLevel = testSudoku(mode = GameMode.Level(1))
            repository.store(level)
            val viewModel = newViewModel()

            viewModel.state.test {
                expectMostRecentItem()
                viewModel.confirmSudokuStart(level.info.id)

                viewModel.onLevelStartHandled(LevelStart.Open(otherLevel.info.id))
                viewModel.onLevelStartHandled(LevelStart.Failed)

                viewModel.levelStart.value shouldBe LevelStart.Open(level.info.id)
                cancelAndIgnoreRemainingEvents()
            }
        }
    },
)
