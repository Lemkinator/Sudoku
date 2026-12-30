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

import de.lemke.sudoku.domain.model.Assist
import de.lemke.sudoku.domain.model.DailyStatistics
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.EffortStatistics
import de.lemke.sudoku.domain.model.GameType
import de.lemke.sudoku.domain.model.PerfectGames
import de.lemke.sudoku.domain.model.Records
import de.lemke.sudoku.domain.model.Share
import de.lemke.sudoku.domain.model.SolveTimes
import de.lemke.sudoku.domain.model.Statistics
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.WinStreak
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

private const val MONTHS_PER_YEAR = 12L

/** One card of the statistics page, without texts. */
sealed interface StatisticsCard {
    data class Difficulties(val solved: Map<Difficulty, Share>) : StatisticsCard

    data class TimeAndWinRate(
        val secondsPlayed: Long,
        val averageSeconds: Int?,
        val firstGame: LocalDate?,
        val wins: Share,
    ) : StatisticsCard

    /**
     * The wins of the [period] that starts at [start], one entry of [bars] per day or month. [previous] is the total of the period
     * before, null if that one ends before the first win.
     */
    data class Activity(
        val period: ActivityPeriod,
        val start: LocalDate,
        val bars: List<ActivityBar>,
        val previous: Int?,
        val isCurrent: Boolean,
        val hasEarlier: Boolean,
    ) : StatisticsCard {
        val total: Int get() = bars.sumOf { it.total }
    }

    data class Times(val size: SudokuSize, val times: Map<Difficulty, SolveTimes>) : StatisticsCard

    data class Daily(
        val daily: DailyStatistics,
        val month: YearMonth,
        val today: LocalDate,
        val firstDayOfWeek: DayOfWeek,
    ) : StatisticsCard {
        val hasEarlier: Boolean get() = daily.first?.let { month > YearMonth.from(it) } == true
        val hasLater: Boolean get() = month < YearMonth.from(today)
    }

    data class PlayTimes(
        val playTime: PlayTime,
        val byHour: List<Int>,
        val byWeekday: Map<DayOfWeek, Int>,
        val firstDayOfWeek: DayOfWeek,
        val is24Hour: Boolean,
    ) : StatisticsCard

    /** [wins] counts all own wins, [values] only those that count for [effort]. */
    data class Efforts(val effort: Effort, val values: EffortStatistics, val wins: Int) : StatisticsCard

    data class PerfectAndStreak(val perfect: PerfectGames, val streak: WinStreak) : StatisticsCard

    data class Assists(val shares: Map<Assist, Share>) : StatisticsCard

    data class Started(
        val byDifficulty: Map<Difficulty, Share>,
        val bySize: Map<SudokuSize, Share>,
        val byType: Map<GameType, Share>,
    ) : StatisticsCard

    data class BestOnes(val records: Records?) : StatisticsCard
}

/** The wins of the day or month that starts at [start]. */
data class ActivityBar(val start: LocalDate, val wins: Map<Difficulty, Int>, val isToday: Boolean) {
    val total: Int get() = wins.values.sum()
}

/** The cards of the page, always all of them and in page order. */
fun Statistics.cards(
    selection: StatisticsSelection,
    firstDayOfWeek: DayOfWeek,
    is24Hour: Boolean,
): List<StatisticsCard> {
    val size = selection.size ?: mostWonSize()
    return listOf(
        StatisticsCard.Difficulties(byDifficulty),
        StatisticsCard.TimeAndWinRate(secondsPlayed, averageSeconds, firstGame, wins),
        activityCard(selection, firstDayOfWeek),
        StatisticsCard.Times(size, times.getValue(size)),
        StatisticsCard.Daily(daily, selection.month ?: YearMonth.from(today), today, firstDayOfWeek),
        StatisticsCard.PlayTimes(selection.playTime, byHour, byWeekday, firstDayOfWeek, is24Hour),
        StatisticsCard.Efforts(selection.effort, efforts.getValue(selection.effort), efforts.getValue(Effort.ERRORS).games),
        StatisticsCard.PerfectAndStreak(perfect, streak),
        StatisticsCard.Assists(assists),
        StatisticsCard.Started(byDifficulty, bySize, byType),
        StatisticsCard.BestOnes(records),
    )
}

private fun Statistics.mostWonSize(): SudokuSize {
    val wonBySize = times.mapValues { (_, byDifficulty) -> byDifficulty.values.sumOf { it.count } }
    val most = wonBySize.values.max()
    return wonBySize.filterValues { it == most }.keys.singleOrNull() ?: SudokuSize.NINE
}

private fun Statistics.activityCard(
    selection: StatisticsSelection,
    firstDayOfWeek: DayOfWeek,
): StatisticsCard.Activity {
    val period = selection.period
    val start = period.start(minOf(selection.activityDate ?: today, today), firstDayOfWeek)
    val end = period.move(start, 1)
    val firstWin = activity.keys.minOrNull()
    val hasEarlier = firstWin != null && start > firstWin
    return StatisticsCard.Activity(
        period = period,
        start = start,
        bars = bars(period, start, end),
        previous = if (hasEarlier) bars(period, period.move(start, -1), start).sumOf { it.total } else null,
        isCurrent = today < end,
        hasEarlier = hasEarlier,
    )
}

private fun Statistics.bars(
    period: ActivityPeriod,
    start: LocalDate,
    end: LocalDate,
): List<ActivityBar> {
    val months = period == ActivityPeriod.YEAR
    val starts =
        if (months) {
            (0 until MONTHS_PER_YEAR).map(start::plusMonths)
        } else {
            generateSequence(start) { it.plusDays(1) }.takeWhile { it < end }.toList()
        }
    return starts.map { barStart ->
        val barEnd = if (months) barStart.plusMonths(1) else barStart.plusDays(1)
        val wins =
            generateSequence(barStart) { it.plusDays(1) }
                .takeWhile { it < barEnd }
                .flatMap { activity[it].orEmpty().entries }
                .groupingBy { it.key }
                .fold(0) { sum, entry -> sum + entry.value }
        ActivityBar(barStart, wins, today >= barStart && today < barEnd)
    }
}
