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

package de.lemke.sudoku.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

private const val ALL_PERCENT = 100
private const val MOST_SINGLE_COUNT = 4
private const val FEW_NOTES = 10
private const val SOME_NOTES = 20
private const val MANY_NOTES = 40
private const val MOST_NOTES = 80

/** [part] of [whole] games; [percent] is 0 and 100 only for none and all. */
data class Share(val part: Int, val whole: Int) {
    val percent: Int
        get() =
            when (part) {
                0 -> 0
                whole -> ALL_PERCENT
                else -> (part.toDouble() * ALL_PERCENT / whole).roundToInt().coerceIn(1, ALL_PERCENT - 1)
            }
}

enum class GameType { NORMAL, DAILY, LEVEL }

/** What a game counts; [bucketLimits] are the highest counts of all buckets but the last, which is open. */
enum class Effort(val bucketLimits: List<Int>) {
    ERRORS((0..MOST_SINGLE_COUNT).toList()),
    HINTS((0..MOST_SINGLE_COUNT).toList()),
    NOTES(listOf(0, FEW_NOTES, SOME_NOTES, MANY_NOTES, MOST_NOTES)),
}

enum class Assist { HINTS, NOTES, ERASER, HIGHLIGHTING }

data class SolveTimes(val count: Int, val best: Int, val average: Int, val trend: List<Int>)

data class DailyStatistics(
    val solved: Set<LocalDate>,
    val first: LocalDate?,
    val streak: Int,
    val bestStreak: Int,
    val thisMonth: Share,
)

data class EffortStatistics(val games: Int, val without: Int, val average: Double, val most: Int, val buckets: List<Int>)

data class WinStreak(val current: Int, val best: Int, val recent: List<Boolean>)

/** [trend] is the percent of perfect wins in each run of wins, oldest first. */
data class PerfectGames(val share: Share, val trend: List<Int>)

data class DayRecord(val day: LocalDate, val games: Int)

data class MonthRecord(val month: YearMonth, val games: Int)

/** [levels] holds the highest solved level per size, 0 without one. */
data class Records(
    val day: DayRecord,
    val month: MonthRecord,
    val shortest: GameInfo,
    val longest: GameInfo,
    val levels: Map<SudokuSize, Int>,
)

data class Statistics(
    val today: LocalDate,
    val wins: Share,
    val secondsPlayed: Long,
    val averageSeconds: Int?,
    val firstGame: LocalDate?,
    val activity: Map<LocalDate, Map<Difficulty, Int>>,
    val times: Map<SudokuSize, Map<Difficulty, SolveTimes>>,
    val daily: DailyStatistics,
    val byHour: List<Int>,
    val byWeekday: Map<DayOfWeek, Int>,
    val efforts: Map<Effort, EffortStatistics>,
    val perfect: PerfectGames,
    val streak: WinStreak,
    val assists: Map<Assist, Share>,
    val byDifficulty: Map<Difficulty, Share>,
    val bySize: Map<SudokuSize, Share>,
    val byType: Map<GameType, Share>,
    val records: Records?,
)
