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

package de.lemke.sudoku.ui

import android.app.Application
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.shouldBe
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class SudokuViewModelPhaseTest {
    @get:Rule
    val rig = SudokuViewModelRig()
    private val clock = rig.clock
    private val userSettings = rig.userSettings
    private val today = LocalDateTime.of(2026, 1, 15, 0, 0)

    private fun playing(sudoku: Sudoku) = rig.playing(sudoku)

    private fun daily(created: LocalDateTime) = testSudoku(mode = GameMode.Daily(created.toLocalDate()), created = created)

    private fun dismissals() = rig.dailyNotifications.dismissals

    private fun almostSolved(sudoku: Sudoku) = sudoku.copy(board = sudoku.board.with(1, sudoku.board[1].copy(value = null)))

    private fun SudokuViewModel.solve(sudoku: Sudoku) = checkNotNull(onMove(BoardMove.Enter(1, sudoku.board[1].solution)))

    private fun Sudoku.withErrors(errors: Int) = copy(info = info.copy(errorsMade = errors))

    @Test
    fun `a normal sudoku in progress is playing with the limit of the settings`() {
        userSettings.errorLimit = 5

        playing(testSudoku()).game.value.shouldBePlaying(SudokuKind.Normal, 5, Phase.Playing)
    }

    @Test
    fun `a normal sudoku at the limit of the settings is lost`() {
        userSettings.errorLimit = 2
        val sudoku = testSudoku().withErrors(2)

        playing(sudoku).game.value.shouldBePlaying(SudokuKind.Normal, 2, Phase.Lost)
    }

    @Test
    fun `a normal sudoku without an error limit is never lost`() {
        userSettings.errorLimit = 0
        val sudoku = testSudoku().withErrors(99)

        playing(sudoku).game.value.shouldBePlaying(SudokuKind.Normal, 0, Phase.Playing)
    }

    @Test
    fun `a completed sudoku is won`() {
        playing(testSudoku(completed = true)).game.value.shouldBePlaying(SudokuKind.Normal, 3, Phase.Won)
    }

    @Test
    fun `a level sudoku has its level and the level error limit`() {
        val sudoku = testSudoku(mode = GameMode.Level(4)).withErrors(3)

        playing(sudoku).game.value.shouldBePlaying(SudokuKind.Level, 3, Phase.Lost)
    }

    @Test
    fun `a 16x16 level with four errors is playing and with five errors is lost`() {
        val level = testSudoku(size = SudokuSize.SIXTEEN, mode = GameMode.Level(4))

        playing(level.withErrors(4)).game.value.shouldBePlaying(SudokuKind.Level, 5, Phase.Playing)
        playing(level.withErrors(5)).game.value.shouldBePlaying(SudokuKind.Level, 5, Phase.Lost)
    }

    @Test
    fun `a daily sudoku of the clock's date is playing with its date`() {
        playing(daily(today)).game.value.shouldBePlaying(SudokuKind.Daily(LocalDate.of(2026, 1, 15)), 3, Phase.Playing)
    }

    @Test
    fun `a daily sudoku of an earlier date is expired even after it reached its error limit`() {
        val sudoku = daily(today.minusDays(1)).withErrors(3)

        playing(sudoku).game.value.shouldBePlaying(SudokuKind.Daily(LocalDate.of(2026, 1, 14)), 3, Phase.Expired)
    }

    @Test
    fun `a daily sudoku made for today stays playable when its creation stamp reads as the day before`() {
        val sudoku = testSudoku(mode = GameMode.Daily(LocalDate.of(2026, 1, 15)), created = today.minusHours(1))

        playing(sudoku).game.value.shouldBePlaying(SudokuKind.Daily(LocalDate.of(2026, 1, 15)), 3, Phase.Playing)
    }

    @Test
    fun `a daily sudoku of an earlier date is expired although its creation stamp reads as today`() {
        val sudoku = testSudoku(mode = GameMode.Daily(LocalDate.of(2026, 1, 14)), created = today.plusHours(1))

        playing(sudoku).game.value.shouldBePlaying(SudokuKind.Daily(LocalDate.of(2026, 1, 14)), 3, Phase.Expired)
    }

    @Test
    fun `a completed daily sudoku of an earlier date is won`() {
        val sudoku = testSudoku(mode = GameMode.Daily(LocalDate.of(2026, 1, 14)), created = today.minusDays(1), completed = true)

        playing(sudoku).game.value.shouldBePlaying(SudokuKind.Daily(LocalDate.of(2026, 1, 14)), 3, Phase.Won)
    }

    @Test
    fun `a wrong digit that reaches the limit moves a sudoku to lost`() {
        val viewModel = playing(testSudoku().withErrors(2))
        viewModel.onResumed()

        viewModel.onMove(BoardMove.Enter(1, 4))

        viewModel.game.value.shouldBePlaying(SudokuKind.Normal, 3, Phase.Lost)
    }

    @Test
    fun `a wrong digit that reaches the limit saves the sudoku with the error that ended it`() {
        val viewModel = playing(testSudoku().withErrors(2))
        viewModel.onResumed()

        viewModel.onMove(BoardMove.Enter(1, 4))
        idleMainLooper()

        rig.repository.saves.map { it.info.errorsMade } shouldBe listOf(3)
    }

    @Test
    fun `today's daily sudoku stays playing with a running timer after the clock passes midnight`() {
        val viewModel = playing(daily(today))
        clock.advanceTo(Instant.parse("2026-01-16T00:00:01Z"))

        viewModel.onResumed()
        viewModel.onMove(BoardMove.Enter(1, 4))

        viewModel.game.value.shouldBePlaying(SudokuKind.Daily(LocalDate.of(2026, 1, 15)), 3, Phase.Playing)
        (viewModel.game.value as SudokuGame.Playing).running shouldBe true
        viewModel.onPaused()
    }

    @Test
    fun `onResumed before the sudoku plays starts no timer`() {
        val sudoku = testSudoku()
        val viewModel = rig.ready(sudoku)

        viewModel.onResumed()

        viewModel.game.value shouldBe SudokuGame.Ready(sudoku)
    }

    @Test
    fun `a sudoku completed after the start stays won`() {
        val solved = testSudoku(completed = true)
        val viewModel = playing(solved.copy(board = solved.board.with(1, solved.board[1].copy(value = null))))
        viewModel.onResumed()
        viewModel.onMove(BoardMove.Enter(1, 2))

        viewModel.game.value.shouldBePlaying(SudokuKind.Normal, 3, Phase.Won)
    }

    private fun SudokuGame.shouldBePlaying(
        kind: SudokuKind,
        errorLimit: Int,
        phase: Phase,
    ) {
        val playing = this as SudokuGame.Playing
        Triple(playing.kind, playing.errorLimit, playing.phase) shouldBe Triple(kind, errorLimit, phase)
    }

    @Test
    fun `opening today's daily dismisses the reminder`() {
        playing(daily(today)).onResumed()

        dismissals() shouldBe 1
    }

    @Test
    fun `opening a normal game, a level or yesterday's daily keeps the reminder`() {
        listOf(testSudoku(), testSudoku(mode = GameMode.Level(1)), daily(today.minusDays(1))).forEach { playing(it).onResumed() }

        dismissals() shouldBe 0
    }

    @Test
    fun `solving today's daily dismisses the reminder again`() {
        val sudoku = testSudoku(mode = GameMode.Daily(today.toLocalDate()), created = today, completed = true)
        val viewModel = playing(almostSolved(sudoku))
        viewModel.onResumed()

        viewModel.solve(sudoku)

        dismissals() shouldBe 2
    }

    @Test
    fun `solving yesterday's daily after midnight keeps the new day's reminder`() {
        val sudoku = testSudoku(mode = GameMode.Daily(today.toLocalDate()), created = today, completed = true)
        val viewModel = playing(almostSolved(sudoku))
        viewModel.onResumed()
        clock.advanceTo(Instant.parse("2026-01-16T00:10:00Z"))

        viewModel.solve(sudoku)

        dismissals() shouldBe 1
    }
}
