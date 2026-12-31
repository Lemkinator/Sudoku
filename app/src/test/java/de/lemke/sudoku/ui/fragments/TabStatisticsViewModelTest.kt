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
import app.cash.turbine.test
import de.lemke.commonutils.data.FakeSharedPreferences
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.GameTime
import de.lemke.sudoku.domain.ObserveStatisticsUseCase
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.Share
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.statistics.ActivityPeriod
import de.lemke.sudoku.ui.statistics.ChartId
import de.lemke.sudoku.ui.statistics.PlayTime
import de.lemke.sudoku.ui.statistics.StatisticsSelection
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Locale
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val NEW_YEAR_NOON = LocalDateTime.of(2026, 1, 1, 12, 0)

/** Saturday. */
private val TODAY = LocalDate.of(2026, 12, 26)

private fun wonSudoku(): Sudoku = testSudoku(sudokuId = SudokuId("won"), created = NEW_YEAR_NOON, completed = true)

private fun startedSudoku(): Sudoku =
    testSudoku(sudokuId = SudokuId("started"), created = NEW_YEAR_NOON.plusDays(1)).let { it.copy(info = it.info.copy(seconds = 30)) }

@OptIn(ExperimentalCoroutinesApi::class)
class TabStatisticsViewModelTest : ShouldSpec(
    {
        lateinit var settingsScope: CoroutineScope
        lateinit var userSettings: UserSettings
        lateinit var repository: FakeSudokusRepository
        lateinit var savedState: SavedStateHandle
        val locale = Locale.getDefault()

        beforeEach {
            Locale.setDefault(Locale.GERMANY)
            settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
            userSettings = UserSettings(FakeSharedPreferences(), settingsScope)
            repository = FakeSudokusRepository()
            savedState = SavedStateHandle()
        }

        afterEach {
            Locale.setDefault(locale)
            settingsScope.cancel()
        }

        fun newViewModel(
            dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(),
            now: String = "2026-12-26T12:00:00Z",
        ): TabStatisticsViewModel {
            val clock = Clock.fixed(Instant.parse(now), ZoneOffset.UTC)
            val gameTime = GameTime(clock, clock, TimeSource.Monotonic)
            return TabStatisticsViewModel(ObserveStatisticsUseCase(repository, userSettings, gameTime, dispatcher), savedState)
        }

        /** A view model whose statistics are on screen, so the arrows know the day they page from. */
        fun shownViewModel(now: String = "2026-12-26T12:00:00Z"): TabStatisticsViewModel {
            val viewModel = newViewModel(now = now)
            settingsScope.launch { viewModel.state.collect {} }
            return viewModel
        }

        suspend fun TabStatisticsViewModel.selection(): StatisticsSelection {
            lateinit var selection: StatisticsSelection
            state.test { selection = expectMostRecentItem().selection }
            return selection
        }

        should("observe the games only while state is collected") {
            repository.store(wonSudoku())

            val viewModel = newViewModel()

            repository.activeObservers shouldBe 0
            viewModel.state.value shouldBe TabStatisticsUiState()
            viewModel.state.test {
                expectMostRecentItem().statistics?.wins shouldBe Share(1, 1)
                repository.activeObservers shouldBe 1
            }
        }

        should("show no statistics until the first ones, then keep them shown while recomputing") {
            val calculation = StandardTestDispatcher(TestCoroutineScheduler())

            val viewModel = newViewModel(calculation)

            viewModel.state.test {
                awaitItem() shouldBe TabStatisticsUiState()

                calculation.scheduler.runCurrent()
                awaitItem().statistics?.wins shouldBe Share(0, 0)

                repository.store(wonSudoku())
                expectNoEvents()

                calculation.scheduler.runCurrent()
                awaitItem().statistics?.wins shouldBe Share(1, 1)

                cancelAndIgnoreRemainingEvents()
            }
        }

        should("recompute the shown statistics when collected again after the stop timeout") {
            runTest {
                val calculation = StandardTestDispatcher(TestCoroutineScheduler())
                repository.store(wonSudoku())
                val viewModel = newViewModel(calculation)
                viewModel.state.test {
                    runCurrent()
                    calculation.scheduler.runCurrent()
                    runCurrent()
                    expectMostRecentItem().statistics?.wins shouldBe Share(1, 1)
                }
                advanceTimeBy(5_001)
                runCurrent()
                calculation.scheduler.runCurrent()
                repository.activeObservers shouldBe 0
                repository.store(startedSudoku())

                viewModel.state.test {
                    awaitItem().statistics?.wins shouldBe Share(1, 1)
                    runCurrent()
                    calculation.scheduler.runCurrent()
                    runCurrent()
                    awaitItem().statistics?.wins shouldBe Share(1, 2)
                }
            }
        }

        should("keep no statistics and report a failed load") {
            repository.observed = { flow { throw IllegalStateException("observe failed") } }

            val viewModel = newViewModel()

            viewModel.state.test { expectMostRecentItem() shouldBe TabStatisticsUiState() }
            viewModel.loadFailed.value shouldBe true
            viewModel.onLoadFailureHandled()
            viewModel.loadFailed.value shouldBe false
        }

        should("report a CancellationException that does not cancel the collector as a load failure") {
            repository.observed = { flow { throw CancellationException("timed out") } }

            val viewModel = newViewModel()

            viewModel.state.test { expectMostRecentItem() shouldBe TabStatisticsUiState() }
            viewModel.loadFailed.value shouldBe true
        }

        should("change only the field of each switch") {
            val viewModel = newViewModel()

            viewModel.onSizeSelected(SudokuSize.SIXTEEN)
            viewModel.selection() shouldBe StatisticsSelection(size = SudokuSize.SIXTEEN)
            viewModel.onPlayTimeSelected(PlayTime.WEEKDAY)
            viewModel.selection() shouldBe StatisticsSelection(size = SudokuSize.SIXTEEN, playTime = PlayTime.WEEKDAY)
            viewModel.onEffortSelected(Effort.NOTES)
            viewModel.selection() shouldBe
                StatisticsSelection(size = SudokuSize.SIXTEEN, playTime = PlayTime.WEEKDAY, effort = Effort.NOTES)
        }

        should("move the activity by one period per step and drop the date of the current one") {
            val viewModel = shownViewModel()

            viewModel.onActivityMoved(-1)
            viewModel.onActivityMoved(-1)
            viewModel.selection() shouldBe StatisticsSelection(activityDate = TODAY.minusWeeks(2))
            viewModel.onActivityMoved(1)
            viewModel.selection() shouldBe StatisticsSelection(activityDate = TODAY.minusWeeks(1))
            viewModel.onActivityMoved(1)
            viewModel.selection() shouldBe StatisticsSelection()
        }

        should("start again at the current period after a change of the period") {
            val viewModel = shownViewModel()
            viewModel.onActivityMoved(-1)

            viewModel.onPeriodSelected(ActivityPeriod.WEEK)
            viewModel.selection() shouldBe StatisticsSelection(activityDate = TODAY.minusWeeks(1))
            viewModel.onPeriodSelected(ActivityPeriod.MONTH)
            viewModel.selection() shouldBe StatisticsSelection(period = ActivityPeriod.MONTH)
            viewModel.onActivityMoved(-1)
            viewModel.selection().activityDate shouldBe LocalDate.of(2026, 11, 26)
        }

        should("move the calendar by months and drop the current one") {
            val viewModel = shownViewModel()

            viewModel.onMonthMoved(-1)
            viewModel.onMonthMoved(-1)
            viewModel.selection() shouldBe StatisticsSelection(month = YearMonth.of(2026, 10))
            viewModel.onMonthMoved(1)
            viewModel.onMonthMoved(1)
            viewModel.selection() shouldBe StatisticsSelection()
        }

        should("page the calendar from January back into December and forth again") {
            val viewModel = shownViewModel(now = "2027-01-01T12:00:00Z")

            viewModel.onMonthMoved(-1)
            viewModel.selection() shouldBe StatisticsSelection(month = YearMonth.of(2026, 12))
            viewModel.onMonthMoved(1)
            viewModel.selection() shouldBe StatisticsSelection()
        }

        should("keep the current period for an arrow before the first statistics") {
            val viewModel = newViewModel()

            viewModel.onActivityMoved(-1)
            viewModel.onMonthMoved(-1)

            viewModel.selection() shouldBe StatisticsSelection()
        }

        should("restore the switches from the saved state") {
            val first = newViewModel()
            first.onPeriodSelected(ActivityPeriod.YEAR)
            first.onEffortSelected(Effort.HINTS)

            val second = newViewModel()

            second.selection() shouldBe StatisticsSelection(period = ActivityPeriod.YEAR, effort = Effort.HINTS)
        }

        should("keep the grown charts for the view model of a recreated screen") {
            newViewModel().grownCharts += ChartId(card = 2, index = 0)

            newViewModel().grownCharts shouldBe setOf(ChartId(card = 2, index = 0))
        }
    },
)
