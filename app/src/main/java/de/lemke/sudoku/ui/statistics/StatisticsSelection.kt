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

package de.lemke.sudoku.ui.statistics

import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.SudokuSize
import java.io.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters.previousOrSame

/** The span of the activity card. */
enum class ActivityPeriod {
    WEEK,
    MONTH,
    YEAR,
    ;

    /** The first day of the period that holds [date]. */
    fun start(
        date: LocalDate,
        firstDayOfWeek: DayOfWeek,
    ): LocalDate =
        when (this) {
            WEEK -> date.with(previousOrSame(firstDayOfWeek))
            MONTH -> date.withDayOfMonth(1)
            YEAR -> date.withDayOfYear(1)
        }

    /** [date] moved by [steps] periods. */
    fun move(
        date: LocalDate,
        steps: Int,
    ): LocalDate =
        when (this) {
            WEEK -> date.plusWeeks(steps.toLong())
            MONTH -> date.plusMonths(steps.toLong())
            YEAR -> date.plusYears(steps.toLong())
        }
}

enum class PlayTime { HOUR, WEEKDAY }

/**
 * The switches of the statistics page. A null [activityDate] or [month] is the current one; a null [size] is the one with the most
 * wins.
 */
data class StatisticsSelection(
    val period: ActivityPeriod = ActivityPeriod.WEEK,
    val activityDate: LocalDate? = null,
    val size: SudokuSize? = null,
    val month: YearMonth? = null,
    val playTime: PlayTime = PlayTime.HOUR,
    val effort: Effort = Effort.ERRORS,
) : Serializable {
    companion object {
        private const val serialVersionUID = 1L
    }
}
