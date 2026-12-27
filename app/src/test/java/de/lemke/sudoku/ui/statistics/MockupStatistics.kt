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
import de.lemke.sudoku.domain.model.DayRecord
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Difficulty.EASY
import de.lemke.sudoku.domain.model.Difficulty.EXPERT
import de.lemke.sudoku.domain.model.Difficulty.HARD
import de.lemke.sudoku.domain.model.Difficulty.MEDIUM
import de.lemke.sudoku.domain.model.Difficulty.VERY_EASY
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.EffortStatistics
import de.lemke.sudoku.domain.model.GameInfo
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.GameType
import de.lemke.sudoku.domain.model.MonthRecord
import de.lemke.sudoku.domain.model.PerfectGames
import de.lemke.sudoku.domain.model.Records
import de.lemke.sudoku.domain.model.Share
import de.lemke.sudoku.domain.model.SolveTimes
import de.lemke.sudoku.domain.model.Statistics
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.WinStreak
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private fun december(day: Int): LocalDate = LocalDate.of(2026, 12, day)

private fun percentOf(percent: Int) = Share(percent, 100)

private fun times(
    count: Int,
    best: Int,
    average: Int,
    vararg minutes: Double,
) = SolveTimes(count, best, average, minutes.map { (it * 60).toInt() })

private val HOURS = listOf(2, 1, 0, 0, 0, 1, 4, 9, 11, 8, 6, 7, 12, 14, 10, 9, 11, 14, 18, 25, 31, 28, 18, 9)

private val SHORTEST =
    GameInfo(
        id = SudokuId("shortest"),
        size = SudokuSize.FOUR,
        difficulty = VERY_EASY,
        mode = GameMode.Normal,
        created = LocalDateTime.of(2026, 2, 8, 10, 0),
        updated = LocalDateTime.of(2026, 2, 8, 10, 1),
        seconds = 21,
    )

private val LONGEST =
    GameInfo(
        id = SudokuId("longest"),
        size = SudokuSize.SIXTEEN,
        difficulty = EXPERT,
        mode = GameMode.Normal,
        created = LocalDateTime.of(2026, 5, 3, 10, 0),
        updated = LocalDateTime.of(2026, 5, 3, 12, 0),
        seconds = 6_728,
    )

/** The example numbers of the design. */
internal val mockupStatistics =
    Statistics(
        today = december(26),
        wins = Share(248, 270),
        secondsPlayed = 183_600,
        averageSeconds = 667,
        firstGame = LocalDate.of(2024, 3, 1),
        activity =
            mapOf(
                december(14) to mapOf(EASY to 4, MEDIUM to 5),
                december(21) to mapOf(EASY to 1, MEDIUM to 1),
                december(22) to mapOf(MEDIUM to 1),
                december(23) to mapOf(MEDIUM to 1),
                december(24) to mapOf(VERY_EASY to 1, MEDIUM to 1, HARD to 1),
                december(25) to mapOf(EASY to 1, MEDIUM to 2, EXPERT to 1),
                december(26) to mapOf(MEDIUM to 1, HARD to 1),
            ),
        times =
            mapOf(
                SudokuSize.FOUR to emptyMap(),
                SudokuSize.NINE to
                    mapOf(
                        VERY_EASY to times(14, 151, 250, 6.0, 5.0, 5.5, 4.6, 4.8, 4.1, 4.3, 3.6),
                        EASY to times(38, 242, 405, 9.0, 8.2, 8.6, 7.4, 7.7, 6.6, 6.9, 6.1),
                        MEDIUM to times(71, 438, 680, 15.0, 14.0, 14.6, 12.4, 13.0, 11.2, 11.8, 10.4),
                        HARD to times(29, 764, 1_145, 24.0, 25.0, 22.0, 23.0, 20.0, 21.0, 18.4, 17.6),
                        EXPERT to times(8, 1_449, 2_070, 41.0, 38.0, 40.0, 36.0, 37.0, 33.0, 35.0, 31.0),
                    ),
                SudokuSize.SIXTEEN to emptyMap(),
            ),
        daily =
            DailyStatistics(
                solved = (1..26).filterNot { it in setOf(6, 13, 19, 20) }.map(::december).toSet(),
                first = LocalDate.of(2025, 1, 1),
                streak = 6,
                bestStreak = 21,
                thisMonth = Share(22, 26),
            ),
        byHour = HOURS,
        byWeekday = DayOfWeek.entries.associateWith { 20 + it.value },
        efforts =
            mapOf(
                Effort.ERRORS to EffortStatistics(248, 178, 0.6, 9, listOf(178, 38, 17, 8, 4, 3)),
                Effort.HINTS to EffortStatistics(93, 60, 0.8, 8, listOf(60, 15, 9, 5, 3, 1)),
                Effort.NOTES to EffortStatistics(248, 50, 17.3, 120, listOf(50, 90, 60, 30, 12, 6)),
            ),
        perfect = PerfectGames(Share(151, 248), listOf(42, 45, 44, 50, 55, 53, 58, 64)),
        streak = WinStreak(current = 17, best = 43, recent = List(10) { true }),
        assists =
            mapOf(
                Assist.HINTS to percentOf(38),
                Assist.NOTES to percentOf(81),
                Assist.ERASER to percentOf(24),
                Assist.HIGHLIGHTING to percentOf(92),
            ),
        byDifficulty =
            mapOf(
                VERY_EASY to Share(40, 42),
                EASY to Share(66, 70),
                MEDIUM to Share(97, 108),
                HARD to Share(35, 39),
                EXPERT to Share(10, 11),
            ),
        bySize =
            mapOf(SudokuSize.FOUR to Share(62, 70), SudokuSize.NINE to Share(160, 168), SudokuSize.SIXTEEN to Share(26, 32)),
        byType = mapOf(GameType.NORMAL to Share(93, 108), GameType.DAILY to Share(64, 69), GameType.LEVEL to Share(91, 93)),
        records =
            Records(
                day = DayRecord(LocalDate.of(2026, 11, 14), 9),
                month = MonthRecord(YearMonth.of(2026, 11), 41),
                shortest = SHORTEST,
                longest = LONGEST,
                levels = mapOf(SudokuSize.FOUR to 35, SudokuSize.NINE to 52, SudokuSize.SIXTEEN to 4),
            ),
    )

private val DIFFICULTIES_WITHOUT_WIN = Difficulty.entries.associateWith { Share(0, 0) }

/** One own win and one imported win, both today. */
internal val littleStatistics: Statistics
    get() {
        val win =
            LONGEST.copy(
                id = SudokuId("own"),
                size = SudokuSize.NINE,
                difficulty = EASY,
                created = december(26).atTime(9, 0),
                updated = december(26).atTime(9, 5),
                seconds = 300,
            )
        return mockupStatistics.copy(
            wins = Share(2, 2),
            secondsPlayed = 300,
            averageSeconds = 300,
            firstGame = december(26),
            activity = mapOf(december(26) to mapOf(EASY to 1)),
            times = mockupStatistics.times + (SudokuSize.NINE to mapOf(EASY to SolveTimes(1, 300, 300, emptyList()))),
            daily = DailyStatistics(emptySet(), null, 0, 0, Share(0, 0)),
            byHour = List(24) { if (it == 9) 1 else 0 },
            byWeekday = DayOfWeek.entries.associateWith { if (it == DayOfWeek.SATURDAY) 1 else 0 },
            efforts =
                Effort.entries.associateWith { EffortStatistics(1, 1, 0.0, 0, listOf(1, 0, 0, 0, 0, 0)) },
            perfect = PerfectGames(Share(1, 1), emptyList()),
            streak = WinStreak(current = 1, best = 1, recent = listOf(true)),
            assists = Assist.entries.associateWith { Share(0, 1) },
            byDifficulty = DIFFICULTIES_WITHOUT_WIN + (EASY to Share(1, 1)) + (HARD to Share(1, 1)),
            bySize = mapOf(SudokuSize.FOUR to Share(0, 0), SudokuSize.NINE to Share(2, 2), SudokuSize.SIXTEEN to Share(0, 0)),
            byType = mapOf(GameType.NORMAL to Share(2, 2), GameType.DAILY to Share(0, 0), GameType.LEVEL to Share(0, 0)),
            records =
                Records(
                    day = DayRecord(december(26), 1),
                    month = MonthRecord(YearMonth.of(2026, 12), 1),
                    shortest = win,
                    longest = win,
                    levels = SudokuSize.entries.associateWith { 0 },
                ),
        )
    }
