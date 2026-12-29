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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.commonutils.ui.utils.stateInViewModel
import de.lemke.sudoku.domain.ObserveStatisticsUseCase
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.Statistics
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.statistics.ActivityPeriod
import de.lemke.sudoku.ui.statistics.ChartId
import de.lemke.sudoku.ui.statistics.PlayTime
import de.lemke.sudoku.ui.statistics.StatisticsListener
import de.lemke.sudoku.ui.statistics.StatisticsSelection
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

private const val KEY_SELECTION = "selection"
private const val KEY_GROWN_CHARTS = "grownCharts"

data class TabStatisticsUiState(
    val statistics: Statistics? = null,
    val selection: StatisticsSelection = StatisticsSelection(),
)

@HiltViewModel
class TabStatisticsViewModel @Inject constructor(
    observeStatistics: ObserveStatisticsUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel(),
    StatisticsListener {
    private val selection = savedStateHandle.getMutableStateFlow(KEY_SELECTION, StatisticsSelection())

    /** The charts that have grown since the page opened. */
    val grownCharts: MutableSet<ChartId> =
        savedStateHandle.get<HashSet<ChartId>>(KEY_GROWN_CHARTS) ?: HashSet<ChartId>().also { savedStateHandle[KEY_GROWN_CHARTS] = it }

    /** True after a load failed until the screen reports the error shown. */
    val loadFailed: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val state: StateFlow<TabStatisticsUiState> =
        combine(observeStatistics(), selection) { statistics, selected -> TabStatisticsUiState(statistics, selected) }
            .catch {
                currentCoroutineContext().ensureActive()
                loadFailed.value = true
            }.stateInViewModel(viewModelScope, TabStatisticsUiState())

    private val shownToday: LocalDate? get() = state.value.statistics?.today

    override fun onPeriodSelected(period: ActivityPeriod) {
        selection.update { if (it.period == period) it else it.copy(period = period, activityDate = null) }
    }

    override fun onActivityMoved(steps: Int) {
        val today = shownToday ?: return
        val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        selection.update { selected ->
            val period = selected.period
            val date = period.move(selected.activityDate ?: today, steps)
            val earlier = period.start(date, firstDayOfWeek) < period.start(today, firstDayOfWeek)
            selected.copy(activityDate = date.takeIf { earlier })
        }
    }

    override fun onSizeSelected(size: SudokuSize) {
        selection.update { it.copy(size = size) }
    }

    override fun onMonthMoved(steps: Int) {
        val current = YearMonth.from(shownToday ?: return)
        selection.update { selected ->
            val month = (selected.month ?: current).plusMonths(steps.toLong())
            selected.copy(month = month.takeIf { it < current })
        }
    }

    override fun onPlayTimeSelected(playTime: PlayTime) {
        selection.update { it.copy(playTime = playTime) }
    }

    override fun onEffortSelected(effort: Effort) {
        selection.update { it.copy(effort = effort) }
    }

    fun onLoadFailureHandled() {
        loadFailed.value = false
    }
}
