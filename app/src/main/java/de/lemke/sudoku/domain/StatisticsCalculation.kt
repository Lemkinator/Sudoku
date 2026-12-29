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

package de.lemke.sudoku.domain

import de.lemke.sudoku.domain.model.Assist
import de.lemke.sudoku.domain.model.DailyStatistics
import de.lemke.sudoku.domain.model.DayRecord
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.EffortStatistics
import de.lemke.sudoku.domain.model.GameInfo
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.GameSource
import de.lemke.sudoku.domain.model.GameSummary
import de.lemke.sudoku.domain.model.GameType
import de.lemke.sudoku.domain.model.MonthRecord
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
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private const val HOURS_PER_DAY = 24
private const val RECENT_OUTCOMES = 10
private const val TREND_RUNS = 8
private const val MIN_TIME_TREND_WINS = 5
private const val WINS_PER_PERFECT_RUN = 5
private const val MIN_PERFECT_RUNS = 4

/** Every number of the statistics page. Lost normal games are those at [errorLimit]. */
fun List<GameSummary>.statistics(
    today: LocalDate,
    errorLimit: Int,
): Statistics {
    val started = filter { it.isStarted }
    val own = filter { it.info.source == GameSource.OWN }
    val ownStarted = own.filter { it.isStarted }.sortedBy { it.info.updated }
    val wins = ownStarted.filter { it.isOwnWin }.map { it.info }
    return Statistics(
        today = today,
        wins = Share(started.count { it.completed }, started.size),
        secondsPlayed = ownStarted.sumOf { it.info.seconds.toLong() },
        averageSeconds =
            wins
                .takeIf { it.isNotEmpty() }
                ?.map { it.seconds }
                ?.average()
                ?.roundToInt(),
        firstGame = ownStarted.minOfOrNull { it.info.created.toLocalDate() },
        activity = activity(wins),
        times = times(wins),
        daily = daily(own.mapNotNull { it.info.dailyDate }.minOrNull(), wins, today),
        byHour = List(HOURS_PER_DAY) { hour -> wins.count { it.updated.hour == hour } },
        byWeekday = DayOfWeek.entries.associateWith { day -> wins.count { it.updated.dayOfWeek == day } },
        efforts = Effort.entries.associateWith { effort(it, wins) },
        perfect = perfectGames(wins),
        streak = winStreak(ownStarted, errorLimit),
        assists = Assist.entries.associateWith { assist(it, ownStarted.map { game -> game.info }) },
        byDifficulty = started.shares(Difficulty.entries) { it.info.difficulty },
        bySize = started.shares(SudokuSize.entries) { it.info.size },
        byType = started.shares(GameType.entries) { it.info.mode.type },
        records = records(wins),
    )
}

private val GameMode.type: GameType
    get() =
        when (this) {
            GameMode.Normal -> GameType.NORMAL
            is GameMode.Daily -> GameType.DAILY
            is GameMode.Level -> GameType.LEVEL
        }

private fun activity(wins: List<GameInfo>): Map<LocalDate, Map<Difficulty, Int>> =
    wins
        .groupBy { it.updated.toLocalDate() }
        .mapValues { (_, day) -> day.groupingBy { it.difficulty }.eachCount() }

private fun times(wins: List<GameInfo>): Map<SudokuSize, Map<Difficulty, SolveTimes>> =
    SudokuSize.entries.associateWith { size ->
        wins
            .filter { it.size == size }
            .groupBy { it.difficulty }
            .mapValues { (_, games) -> solveTimes(games.map { it.seconds }) }
    }

private fun solveTimes(seconds: List<Int>): SolveTimes =
    SolveTimes(
        count = seconds.size,
        best = seconds.min(),
        average = seconds.average().roundToInt(),
        trend =
            if (seconds.size < MIN_TIME_TREND_WINS) {
                emptyList()
            } else {
                seconds.runs(minOf(TREND_RUNS, seconds.size)).map { it.median() }
            },
    )

/** Splits the list in order into [count] runs whose sizes differ by one at most. */
private fun <T> List<T>.runs(count: Int): List<List<T>> = List(count) { subList(it * size / count, (it + 1) * size / count) }

private fun List<Int>.median(): Int {
    val sorted = sorted()
    return listOf(sorted[(size - 1) / 2], sorted[size / 2]).average().roundToInt()
}

/** [first] is the day of the player's oldest stored daily, solved or not; a solved import is not the player's. */
private fun daily(
    first: LocalDate?,
    wins: List<GameInfo>,
    today: LocalDate,
): DailyStatistics {
    val solved = wins.mapNotNull { it.dailyDate }.filterNot { it.isAfter(today) }.toSet()
    val lastDay = if (today in solved) today else today.minusDays(1)
    return DailyStatistics(
        solved = solved,
        first = first,
        streak = generateSequence(lastDay) { it.minusDays(1) }.takeWhile { it in solved }.count(),
        bestStreak = longestRun(solved),
        thisMonth = thisMonth(first, solved, today),
    )
}

private fun longestRun(days: Set<LocalDate>): Int =
    days
        .filterNot { it.minusDays(1) in days }
        .maxOfOrNull { start -> generateSequence(start) { it.plusDays(1) }.takeWhile { it in days }.count() } ?: 0

private fun thisMonth(
    first: LocalDate?,
    solved: Set<LocalDate>,
    today: LocalDate,
): Share {
    if (first == null) return Share(0, 0)
    val start = maxOf(today.withDayOfMonth(1), first)
    val days =
        ChronoUnit.DAYS
            .between(start, today.plusDays(1))
            .toInt()
            .coerceAtLeast(0)
    return Share(solved.count { YearMonth.from(it) == YearMonth.from(today) }, days)
}

private fun effort(
    effort: Effort,
    wins: List<GameInfo>,
): EffortStatistics {
    val counts =
        when (effort) {
            Effort.ERRORS -> wins.map { it.errorsMade }
            Effort.HINTS -> wins.filter { it.mode == GameMode.Normal }.map { it.hintsUsed }
            Effort.NOTES -> wins.map { it.notesMade }
        }
    val perBucket = counts.groupingBy { count -> effort.bucketLimits.count { count > it } }.eachCount()
    return EffortStatistics(
        games = counts.size,
        without = counts.count { it == 0 },
        average = if (counts.isEmpty()) 0.0 else counts.average(),
        most = counts.maxOrNull() ?: 0,
        buckets = List(effort.bucketLimits.size + 1) { perBucket[it] ?: 0 },
    )
}

private val GameInfo.isPerfect: Boolean get() = errorsMade == 0 && hintsUsed == 0

private fun perfectGames(wins: List<GameInfo>): PerfectGames {
    val runs = minOf(TREND_RUNS, wins.size / WINS_PER_PERFECT_RUN)
    return PerfectGames(
        share = Share(wins.count { it.isPerfect }, wins.size),
        trend =
            if (runs < MIN_PERFECT_RUNS) {
                emptyList()
            } else {
                wins.runs(runs).map { run -> Share(run.count { it.isPerfect }, run.size).percent }
            },
    )
}

/** [ownStarted] is ordered by the last change; games that are neither won nor lost leave the streak as it is. */
private fun winStreak(
    ownStarted: List<GameSummary>,
    errorLimit: Int,
): WinStreak {
    val outcomes =
        ownStarted.mapNotNull { game ->
            when {
                game.completed -> true
                game.info.errorLimitReached(game.info.mode.errorLimit(errorLimit)) -> false
                else -> null
            }
        }
    return WinStreak(
        current = outcomes.takeLastWhile { it }.size,
        best = outcomes.runningFold(0) { run, won -> if (won) run + 1 else 0 }.max(),
        recent = outcomes.takeLast(RECENT_OUTCOMES),
    )
}

private fun assist(
    assist: Assist,
    ownStarted: List<GameInfo>,
): Share {
    val games =
        when (assist) {
            Assist.HINTS -> ownStarted.filter { it.mode == GameMode.Normal }
            Assist.NOTES, Assist.ERASER, Assist.HIGHLIGHTING -> ownStarted
        }
    val used =
        games.count {
            when (assist) {
                Assist.HINTS -> it.hintsUsed > 0
                Assist.NOTES -> it.notesMade > 0
                Assist.ERASER -> it.eraserUsed
                Assist.HIGHLIGHTING -> it.regionalHighlightingUsed || it.numberHighlightingUsed
            }
        }
    return Share(used, games.size)
}

private fun <K> List<GameSummary>.shares(
    keys: List<K>,
    key: (GameSummary) -> K,
): Map<K, Share> {
    val groups = groupBy(key)
    return keys.associateWith { group ->
        val games = groups[group].orEmpty()
        Share(games.count { it.completed }, games.size)
    }
}

private fun records(wins: List<GameInfo>): Records? {
    if (wins.isEmpty()) return null
    val (day, dayGames) = wins.mostFrequent { it.updated.toLocalDate() }
    val (month, monthGames) = wins.mostFrequent { YearMonth.from(it.updated) }
    return Records(
        day = DayRecord(day, dayGames),
        month = MonthRecord(month, monthGames),
        shortest = wins.minBy { it.seconds },
        longest = wins.maxBy { it.seconds },
        levels =
            SudokuSize.entries.associateWith { size ->
                wins.filter { it.size == size }.maxOfOrNull { (it.mode as? GameMode.Level)?.number ?: 0 } ?: 0
            },
    )
}

/** The most frequent key and its count; on a tie the greatest key. */
private fun <K : Comparable<K>> List<GameInfo>.mostFrequent(key: (GameInfo) -> K): Pair<K, Int> =
    groupingBy(key)
        .eachCount()
        .toList()
        .maxWith(compareBy<Pair<K, Int>> { it.second }.thenBy { it.first })
