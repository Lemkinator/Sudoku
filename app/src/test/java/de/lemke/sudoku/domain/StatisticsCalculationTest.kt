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
import de.lemke.sudoku.domain.model.Difficulty.EASY
import de.lemke.sudoku.domain.model.Difficulty.HARD
import de.lemke.sudoku.domain.model.Difficulty.MEDIUM
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.GameInfo
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.GameSource
import de.lemke.sudoku.domain.model.GameSummary
import de.lemke.sudoku.domain.model.GameType
import de.lemke.sudoku.domain.model.Share
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize.FOUR
import de.lemke.sudoku.domain.model.SudokuSize.NINE
import de.lemke.sudoku.domain.model.SudokuSize.SIXTEEN
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private val TODAY = LocalDate.of(2026, 12, 26)
private val START = LocalDateTime.of(2026, 12, 1, 8, 0)

private fun december(day: Int): LocalDate = LocalDate.of(2026, 12, day)

/** An easy 9x9 normal game of a minute, changed by [info]. */
private fun game(
    completed: Boolean,
    info: GameInfo.() -> GameInfo = { this },
): GameSummary =
    GameSummary(
        info =
            GameInfo(
                id = SudokuId.generate(),
                size = NINE,
                difficulty = EASY,
                mode = GameMode.Normal,
                created = START,
                updated = START,
                seconds = 60,
            ).info(),
        completed = completed,
        progress = if (completed) 100 else 0,
    )

private fun win(info: GameInfo.() -> GameInfo = { this }) = game(completed = true, info)

private fun paused(info: GameInfo.() -> GameInfo = { this }) = game(completed = false, info)

private fun unopened(mode: GameMode) = paused { copy(mode = mode, seconds = 0) }

private fun won(seconds: Int) = win { copy(seconds = seconds) }

private fun wonAt(updated: LocalDateTime) = win { copy(updated = updated) }

private fun level(
    number: Int,
    completed: Boolean = true,
) = game(completed) { copy(mode = GameMode.Level(number)) }

private fun daily(
    day: Int,
    completed: Boolean = true,
    updated: LocalDateTime = december(day).atTime(12, 0),
) = game(completed) { copy(mode = GameMode.Daily(december(day)), updated = updated, seconds = if (completed) 60 else 0) }

/** Games updated one minute after each other, in the order given. */
private fun inOrder(vararg games: GameSummary): List<GameSummary> = games.toList().inOrder()

private fun List<GameSummary>.inOrder(): List<GameSummary> =
    mapIndexed { index, game -> game.copy(info = game.info.copy(updated = START.plusMinutes(index.toLong()))) }

private fun List<GameSummary>.statistics() = statistics(TODAY, errorLimit = 3)

private fun List<GameSummary>.easyTimes() = statistics().times.getValue(NINE).getValue(EASY)

class StatisticsCalculationTest : ShouldSpec(
    {
        should("report nothing without a game") {
            val statistics = emptyList<GameSummary>().statistics()

            statistics.today shouldBe TODAY
            statistics.wins shouldBe Share(0, 0)
            statistics.wins.percent shouldBe 0
            statistics.records shouldBe null
            statistics.averageSeconds shouldBe null
            statistics.firstGame shouldBe null
            statistics.secondsPlayed shouldBe 0L
            statistics.streak.current shouldBe 0
            statistics.streak.best shouldBe 0
            statistics.activity shouldBe emptyMap()
            statistics.times shouldBe mapOf(FOUR to emptyMap(), NINE to emptyMap(), SIXTEEN to emptyMap())
            statistics.efforts.getValue(Effort.ERRORS).average shouldBe 0.0
            statistics.efforts.getValue(Effort.ERRORS).most shouldBe 0
            statistics.daily.thisMonth shouldBe Share(0, 0)
            statistics.daily.first shouldBe null
        }

        should("date the first game by the oldest creation, not by the oldest change") {
            val games = listOf(win { copy(updated = START) }, win { copy(updated = START.plusDays(1), created = START.minusMonths(1)) })

            games.statistics().firstGame shouldBe LocalDate.of(2026, 11, 1)
        }

        should("keep a later, longer run of dailies as the best") {
            val games = listOf(1, 3, 4, 5).map { daily(it) }

            games.statistics().daily.bestStreak shouldBe 3
        }

        should("not count unopened daily and level puzzles as started") {
            val games =
                listOf(daily(20, completed = false), unopened(GameMode.Level(1)), win())

            games.statistics().wins shouldBe Share(1, 1)
        }

        should("round percents but keep 0 and 100 for none and all") {
            listOf(Share(248, 270), Share(269, 270), Share(1, 300), Share(3, 3), Share(0, 5)).map { it.percent } shouldBe
                listOf(92, 99, 1, 100, 0)
        }

        should("count an imported win in the totals only") {
            val games =
                listOf(
                    win { copy(seconds = 5, difficulty = HARD, source = GameSource.IMPORTED, created = START.minusYears(1)) },
                    won(90),
                )

            val statistics = games.statistics()

            statistics.byDifficulty.getValue(HARD).part shouldBe 1
            statistics.wins shouldBe Share(2, 2)
            statistics.secondsPlayed shouldBe 90L
            statistics.firstGame shouldBe december(1)
            statistics.times.getValue(NINE).keys shouldBe setOf(EASY)
            statistics.records?.longest?.seconds shouldBe 90
            statistics.records?.shortest?.seconds shouldBe 90
            statistics.averageSeconds shouldBe 90
            statistics.activity shouldBe mapOf(december(1) to mapOf(EASY to 1))
            statistics.streak.current shouldBe 1
        }

        should("report count, best and average time, without a trend under five wins") {
            val times = listOf(won(100), won(200), won(301)).easyTimes()

            times.count shouldBe 3
            times.best shouldBe 100
            times.average shouldBe 200
            times.trend shouldBe emptyList()
        }

        should("average the time over all own wins and keep the shortest and the longest") {
            val statistics = listOf(won(100), won(200), won(301)).statistics()

            statistics.averageSeconds shouldBe 200
            statistics.records?.shortest?.seconds shouldBe 100
            statistics.records?.longest?.seconds shouldBe 301
        }

        should("draw one trend point per win for five wins") {
            val games = listOf(100, 90, 80, 70, 60).map { won(it) }.inOrder()

            games.easyTimes().trend shouldBe listOf(100, 90, 80, 70, 60)
        }

        should("take the median of each of eight runs as trend point, oldest first whatever the order given") {
            val games = listOf(10, 20, 30, 40, 60, 70, 80, 90, 100, 200).map { won(it) }.inOrder().reversed()

            games.easyTimes().trend shouldBe listOf(10, 20, 30, 50, 70, 80, 90, 150)
        }

        should("round a median between two seconds up") {
            val games = listOf(10, 20, 30, 40, 61, 70, 80, 90, 100, 200).map { won(it) }.inOrder()

            games.easyTimes().trend shouldBe listOf(10, 20, 30, 51, 70, 80, 90, 150)
        }

        should("round an average to the nearest second") {
            listOf(won(100), won(200), won(302)).easyTimes().average shouldBe 201
        }

        should("take the middle time of a run of three, whatever its order") {
            val games = listOf(500, 10, 20).plus(List(21) { 30 }).map { won(it) }.inOrder()

            games.easyTimes().trend.first() shouldBe 20
        }

        should("skip paused games and reset the win streak on a lost game") {
            val lost = paused { copy(errorsMade = 3) }

            val streak = inOrder(win(), win(), lost, win(), paused(), win()).reversed().statistics().streak

            streak.current shouldBe 2
            streak.best shouldBe 2
        }

        should("keep the streak of seventeen wins behind a paused game") {
            val games = List(17) { win() }.plus(paused()).inOrder()

            val streak = games.statistics().streak

            streak.current shouldBe 17
            streak.best shouldBe 17
        }

        should("lose a normal game at the error limit, but never without one") {
            val games = inOrder(win(), paused { copy(errorsMade = 3) })

            games.statistics(TODAY, errorLimit = 3).streak.current shouldBe 0
            games.statistics(TODAY, errorLimit = 0).streak.current shouldBe 1
        }

        should("lose a level or daily game at three errors, whatever the error limit") {
            val lost =
                listOf(
                    paused { copy(mode = GameMode.Level(1), errorsMade = 3) },
                    paused { copy(mode = GameMode.Daily(december(1)), errorsMade = 3) },
                )

            lost.map { inOrder(win(), it).statistics(TODAY, errorLimit = 0).streak.current } shouldBe listOf(0, 0)
        }

        should("lose a 16x16 level at five errors") {
            val streaks =
                listOf(4, 5).map { errors ->
                    val level = paused { copy(size = SIXTEEN, mode = GameMode.Level(1), errorsMade = errors) }
                    inOrder(win(), level).statistics().streak.current
                }

            streaks shouldBe listOf(1, 0)
        }

        should("count the days in a row from yesterday while today is open") {
            val games = (21..25).map { daily(it) } + daily(26, completed = false)

            games.statistics().daily.streak shouldBe 5
        }

        should("count today once it is solved, and end a run at a missed day") {
            val games = (21..26).map { daily(it) }

            games.statistics().daily.streak shouldBe 6

            val gap = games.filterNot { it.info.dailyDate == december(24) }.statistics().daily
            gap.streak shouldBe 2
            gap.bestStreak shouldBe 3
        }

        should("ignore solved days after today") {
            val daily = listOf(daily(26), daily(27), daily(28)).statistics().daily

            daily.solved shouldBe setOf(december(26))
            daily.bestStreak shouldBe 1
        }

        should("count this month from the first stored daily") {
            val games = listOf(daily(20), daily(21), daily(25))

            val daily = games.statistics().daily

            daily.first shouldBe december(20)
            daily.thisMonth shouldBe Share(3, 7)
        }

        should("count this month from its first day when the first daily is older") {
            val november = unopened(GameMode.Daily(LocalDate.of(2026, 11, 30)))

            val daily = listOf(november, daily(1)).statistics().daily

            daily.thisMonth shouldBe Share(1, 26)
        }

        should("leave the first daily day to the player's own dailies, not to a solved import") {
            val own = daily(20)
            val imported = daily(1).let { it.copy(info = it.info.copy(source = GameSource.IMPORTED)) }

            listOf(own).statistics().daily.thisMonth shouldBe Share(1, 7)
            listOf(own, imported).statistics().daily.thisMonth shouldBe Share(1, 7)
            listOf(own, imported, daily(10, completed = false)).statistics().daily.thisMonth shouldBe Share(1, 17)
        }

        should("count no day of this month when the only daily lies ahead") {
            val daily = listOf(daily(28, completed = false)).statistics().daily

            daily.thisMonth shouldBe Share(0, 0)
        }

        should("count a late daily for its day in the calendar and for the solve day in the activity") {
            val statistics = listOf(daily(25, updated = december(26).atTime(0, 10))).statistics()

            statistics.daily.solved shouldBe setOf(december(25))
            statistics.activity shouldBe mapOf(december(26) to mapOf(EASY to 1))
        }

        should("summarize the errors of the wins") {
            val games = listOf(0, 0, 1, 6).map { errors -> win { copy(errorsMade = errors) } }

            val errors = games.statistics().efforts.getValue(Effort.ERRORS)

            errors.games shouldBe 4
            errors.without shouldBe 2
            errors.average shouldBe 1.75
            errors.most shouldBe 6
            errors.buckets shouldBe listOf(2, 1, 0, 0, 0, 1)
        }

        should("put four errors into their own bucket and five into the open one") {
            val games = listOf(4, 5).map { errors -> win { copy(errorsMade = errors) } }

            games
                .statistics()
                .efforts
                .getValue(Effort.ERRORS)
                .buckets shouldBe listOf(0, 0, 0, 0, 1, 1)
        }

        should("end the note buckets at 20 and 40") {
            val games = listOf(20, 21, 40, 41).map { notes -> win { copy(notesMade = notes) } }

            games
                .statistics()
                .efforts
                .getValue(Effort.NOTES)
                .buckets shouldBe listOf(0, 0, 1, 2, 1, 0)
        }

        should("put notes into growing buckets") {
            val games = listOf(0, 1, 10, 11, 80, 81).map { notes -> win { copy(notesMade = notes) } }

            games
                .statistics()
                .efforts
                .getValue(Effort.NOTES)
                .buckets shouldBe listOf(1, 2, 1, 0, 1, 1)
        }

        should("count hints in normal games only") {
            val games = listOf(win { copy(mode = GameMode.Daily(december(1))) }, win { copy(hintsUsed = 2) })

            val statistics = games.statistics()
            val hints = statistics.efforts.getValue(Effort.HINTS)

            hints.games shouldBe 1
            hints.without shouldBe 0
            hints.average shouldBe 2.0
            statistics.assists.getValue(Assist.HINTS) shouldBe Share(1, 1)
        }

        should("show the share of perfect wins per run of five") {
            val flawed = List(15) { win { copy(errorsMade = 1) } }
            val games = (flawed + List(5) { win() }).inOrder()

            val perfect = games.statistics().perfect

            perfect.share shouldBe Share(5, 20)
            perfect.trend shouldBe listOf(0, 0, 0, 100)
        }

        should("draw no perfect trend under twenty wins, and not call a hinted win perfect") {
            val games = List(18) { win() } + win { copy(hintsUsed = 1) }

            val perfect = games.statistics().perfect

            perfect.share shouldBe Share(18, 19)
            perfect.trend shouldBe emptyList()
        }

        should("count every kind of help in the own started games") {
            val games =
                listOf(
                    paused { copy(regionalHighlightingUsed = true) },
                )

            val assists = games.statistics().assists

            assists.getValue(Assist.HIGHLIGHTING) shouldBe Share(1, 1)
            assists.getValue(Assist.NOTES) shouldBe Share(0, 1)
            assists.getValue(Assist.ERASER) shouldBe Share(0, 1)
        }

        should("count number highlighting, notes and the eraser") {
            val games =
                listOf(win { copy(numberHighlightingUsed = true, notesMade = 2, eraserUsed = true) }, win())

            val assists = games.statistics().assists

            assists.getValue(Assist.HIGHLIGHTING) shouldBe Share(1, 2)
            assists.getValue(Assist.NOTES) shouldBe Share(1, 2)
            assists.getValue(Assist.ERASER) shouldBe Share(1, 2)
        }

        should("group started and solved games by difficulty, size and type") {
            val games =
                listOf(
                    win { copy(difficulty = HARD) },
                    win { copy(difficulty = HARD, mode = GameMode.Daily(december(1))) },
                    paused { copy(difficulty = HARD) },
                    paused { copy(difficulty = HARD, mode = GameMode.Level(1), seconds = 0) },
                )

            val statistics = games.statistics()

            statistics.byDifficulty.getValue(HARD) shouldBe Share(2, 3)
            statistics.byDifficulty.getValue(EASY) shouldBe Share(0, 0)
            statistics.byDifficulty.getValue(MEDIUM) shouldBe Share(0, 0)
            statistics.bySize shouldBe mapOf(FOUR to Share(0, 0), NINE to Share(2, 3), SIXTEEN to Share(0, 0))
            statistics.byType shouldBe
                mapOf(GameType.NORMAL to Share(1, 2), GameType.DAILY to Share(1, 1), GameType.LEVEL to Share(0, 0))
        }

        should("take the later of two equally good days and months as record") {
            val games =
                listOf(
                    LocalDateTime.of(2026, 10, 3, 9, 0),
                    LocalDateTime.of(2026, 10, 3, 10, 0),
                    LocalDateTime.of(2026, 11, 5, 9, 0),
                    LocalDateTime.of(2026, 11, 5, 10, 0),
                ).map { wonAt(it) }

            val records = checkNotNull(games.statistics().records)

            records.day.day shouldBe LocalDate.of(2026, 11, 5)
            records.day.games shouldBe 2
            records.month.month shouldBe YearMonth.of(2026, 11)
            records.month.games shouldBe 2
        }

        should("record the highest solved level per size, not the prepared one") {
            val games =
                listOf(
                    level(2),
                    level(7),
                    level(3),
                    unopened(GameMode.Level(8)),
                    win { copy(size = FOUR) },
                    level(9, completed = false),
                )

            games.statistics().records?.levels shouldBe mapOf(FOUR to 0, NINE to 7, SIXTEEN to 0)
        }

        should("count the wins per hour and weekday") {
            val games =
                listOf(wonAt(december(26).atTime(20, 0)), wonAt(december(26).atTime(20, 59)))

            val statistics = games.statistics()

            statistics.byHour shouldBe List(24) { if (it == 20) 2 else 0 }
            statistics.byWeekday shouldBe DayOfWeek.entries.associateWith { if (it == DayOfWeek.SATURDAY) 2 else 0 }
        }
    },
)
