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

import de.lemke.sudoku.domain.model.Difficulty.EASY
import de.lemke.sudoku.domain.model.Difficulty.HARD
import de.lemke.sudoku.domain.model.Effort
import de.lemke.sudoku.domain.model.GameInfo
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.GameSummary
import de.lemke.sudoku.domain.model.Share
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.statistics
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private val TODAY = LocalDate.of(2026, 12, 26)

private fun december(day: Int): LocalDate = LocalDate.of(2026, 12, day)

private fun win(
    day: LocalDate = december(21),
    size: SudokuSize = SudokuSize.NINE,
    info: GameInfo.() -> GameInfo = { this },
): GameSummary {
    val updated: LocalDateTime = day.atTime(12, 0)
    return GameSummary(
        info =
            GameInfo(
                id = SudokuId.generate(),
                size = size,
                difficulty = EASY,
                mode = GameMode.Normal,
                created = updated,
                updated = updated,
                seconds = 60,
            ).info(),
        completed = true,
        progress = 100,
    )
}

private fun cards(
    games: List<GameSummary>,
    selection: StatisticsSelection = StatisticsSelection(),
    firstDayOfWeek: DayOfWeek = MONDAY,
) = games.statistics(TODAY, errorLimit = 3).cards(selection, firstDayOfWeek)

private inline fun <reified T : StatisticsCard> List<StatisticsCard>.card(): T = filterIsInstance<T>().single()

private fun activity(
    games: List<GameSummary>,
    selection: StatisticsSelection = StatisticsSelection(),
    firstDayOfWeek: DayOfWeek = MONDAY,
) = cards(games, selection, firstDayOfWeek).card<StatisticsCard.Activity>()

private val twoWeeks = List(9) { win(december(14)) } + List(13) { win(december(21)) }

class StatisticsCardsTest : ShouldSpec(
    {
        should("always have all eleven cards in page order") {
            val cards = cards(emptyList())

            cards shouldHaveSize 11
            cards.map { it::class } shouldBe
                listOf(
                    StatisticsCard.Difficulties::class,
                    StatisticsCard.TimeAndWinRate::class,
                    StatisticsCard.Activity::class,
                    StatisticsCard.Times::class,
                    StatisticsCard.Daily::class,
                    StatisticsCard.PlayTimes::class,
                    StatisticsCard.Efforts::class,
                    StatisticsCard.PerfectAndStreak::class,
                    StatisticsCard.Assists::class,
                    StatisticsCard.Started::class,
                    StatisticsCard.BestOnes::class,
                )
        }

        should("start the week at the first day of the week") {
            val monday = activity(emptyList())
            val sunday = activity(emptyList(), firstDayOfWeek = SUNDAY)

            monday.bars.map { it.start } shouldBe (21..27).map(::december)
            sunday.bars.map { it.start } shouldBe (20..26).map(::december)
            monday.bars.map { it.isToday } shouldBe listOf(false, false, false, false, false, true, false)
        }

        should("have one bar per day of a month and per month of a year") {
            val month = activity(emptyList(), StatisticsSelection(period = ActivityPeriod.MONTH))
            val year = activity(emptyList(), StatisticsSelection(period = ActivityPeriod.YEAR))

            month.bars shouldHaveSize 31
            year.bars shouldHaveSize 12
            year.start shouldBe LocalDate.of(2026, 1, 1)
            year.bars.last().isToday shouldBe true
        }

        should("add the wins of a month up in the bar of the year") {
            val year = activity(twoWeeks, StatisticsSelection(period = ActivityPeriod.YEAR))

            year.bars.last().wins shouldBe mapOf(EASY to 22)
            year.previous shouldBe null
        }

        should("compare the current week with the one before") {
            val card = activity(twoWeeks)

            card.total shouldBe 13
            card.previous shouldBe 9
            card.isCurrent shouldBe true
            card.hasEarlier shouldBe true
        }

        should("end at the week of the first win") {
            val card = activity(twoWeeks, StatisticsSelection(activityDate = december(19)))

            card.total shouldBe 9
            card.previous shouldBe null
            card.isCurrent shouldBe false
            card.hasEarlier shouldBe false
        }

        should("show the current period for a date after today") {
            val card = activity(twoWeeks, StatisticsSelection(activityDate = december(31).plusWeeks(3)))

            card.start shouldBe december(21)
            card.isCurrent shouldBe true
        }

        should("show the times of the size with the most wins") {
            val games = List(3) { win(size = SudokuSize.FOUR) } + win(size = SudokuSize.NINE)

            val card = cards(games).card<StatisticsCard.Times>()

            card.size shouldBe SudokuSize.FOUR
            card.times.getValue(EASY).count shouldBe 3
        }

        should("show the times of 9x9 without a win or on a tie") {
            val tie = listOf(win(size = SudokuSize.FOUR), win(size = SudokuSize.SIXTEEN))

            cards(emptyList()).card<StatisticsCard.Times>().size shouldBe SudokuSize.NINE
            cards(tie).card<StatisticsCard.Times>().size shouldBe SudokuSize.NINE
        }

        should("show the times of the chosen size") {
            val card = cards(listOf(win()), StatisticsSelection(size = SudokuSize.SIXTEEN)).card<StatisticsCard.Times>()

            card.size shouldBe SudokuSize.SIXTEEN
            card.times shouldBe emptyMap()
        }

        should("page the calendar between the month of the first daily and the current one") {
            val games = listOf(win { copy(mode = GameMode.Daily(LocalDate.of(2026, 11, 30))) })

            val current = cards(games).card<StatisticsCard.Daily>()
            val first = cards(games, StatisticsSelection(month = YearMonth.of(2026, 11))).card<StatisticsCard.Daily>()

            current.month shouldBe YearMonth.of(2026, 12)
            current.hasEarlier shouldBe true
            current.hasLater shouldBe false
            first.hasEarlier shouldBe false
            first.hasLater shouldBe true
        }

        should("page no calendar without a daily") {
            val card = cards(emptyList()).card<StatisticsCard.Daily>()

            card.hasEarlier shouldBe false
            card.hasLater shouldBe false
        }

        should("count all own wins beside the chosen effort") {
            val games = listOf(win { copy(mode = GameMode.Level(1), difficulty = HARD) })

            val card = cards(games, StatisticsSelection(effort = Effort.HINTS)).card<StatisticsCard.Efforts>()

            card.wins shouldBe 1
            card.values.games shouldBe 0
        }

        should("carry the chosen play time and the shares of the started games") {
            val cards = cards(listOf(win()), StatisticsSelection(playTime = PlayTime.WEEKDAY))

            cards.card<StatisticsCard.PlayTimes>().playTime shouldBe PlayTime.WEEKDAY
            cards.card<StatisticsCard.Started>().bySize.getValue(SudokuSize.NINE) shouldBe Share(1, 1)
            cards
                .card<StatisticsCard.BestOnes>()
                .records
                ?.day
                ?.games shouldBe 1
        }

        should("keep one week over New Year together") {
            val today = LocalDate.of(2027, 1, 1)
            val games = listOf(win(LocalDate.of(2026, 12, 31)), win(today))

            val card = games.statistics(today, errorLimit = 3).cards(StatisticsSelection(), MONDAY).card<StatisticsCard.Activity>()

            card.start shouldBe LocalDate.of(2026, 12, 28)
            card.bars.map { it.total } shouldBe listOf(0, 0, 0, 1, 1, 0, 0)
        }

        should("show 29 February in a leap year") {
            val today = LocalDate.of(2028, 2, 29)
            val selection = StatisticsSelection(period = ActivityPeriod.MONTH)

            val card = listOf(win(today)).statistics(today, errorLimit = 3).cards(selection, MONDAY).card<StatisticsCard.Activity>()

            card.bars shouldHaveSize 29
            card.bars.last().start shouldBe today
            card.bars.last().total shouldBe 1
        }

        should("end a month of 28 days on the 28th") {
            val today = LocalDate.of(2027, 2, 28)
            val selection = StatisticsSelection(period = ActivityPeriod.MONTH)

            val card =
                listOf(win(today), win(LocalDate.of(2027, 3, 1)))
                    .statistics(today, errorLimit = 3)
                    .cards(selection, MONDAY)
                    .card<StatisticsCard.Activity>()

            card.bars shouldHaveSize 28
            card.total shouldBe 1
            card.isCurrent shouldBe true
        }
    },
)
