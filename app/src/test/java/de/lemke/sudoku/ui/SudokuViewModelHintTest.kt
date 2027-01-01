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
import android.os.Looper
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.FollowUp
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.miniSudoku
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.board.POINTING
import de.lemke.sudoku.ui.board.TWO_SOLUTIONS
import de.lemke.sudoku.ui.game.HintPanel
import de.lemke.sudoku.ui.game.InputTap
import de.lemke.sudoku.ui.game.Selection
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Duration
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class SudokuViewModelHintTest {
    @get:Rule
    val rig = SudokuViewModelRig()

    private val example4 get() = testSudoku(size = POINTING.board.size).copy(board = POINTING.board)
    private val saves get() = rig.repository.saves

    private fun running(sudoku: Sudoku): SudokuViewModel = rig.playing(sudoku).also { it.onResumed() }

    private val SudokuViewModel.playing: SudokuGame.Playing get() = game.value as SudokuGame.Playing
    private val SudokuViewModel.sudoku: Sudoku get() = playing.sudoku

    private fun SudokuViewModel.openHint(): HintPanel? {
        onHint()
        idleMainLooper()
        return hint.value
    }

    private fun SudokuViewModel.openWhy(): HintPanel.Why {
        onHintExplained(openHint().shouldBeInstanceOf<HintPanel.Look>())
        return hint.value.shouldBeInstanceOf<HintPanel.Why>()
    }

    private fun SudokuViewModel.carryOut(): HintPanel? {
        onHintCarriedOut(openWhy())
        idleMainLooper()
        return hint.value
    }

    private fun SudokuViewModel.goToNext(): HintPanel? {
        onNextHint(hint.value.shouldBeInstanceOf<HintPanel.NotesDone>())
        idleMainLooper()
        return hint.value
    }

    private fun Board.solvedExcept(cell: Int): Board =
        cells.indices
            .filter { it != cell && this[it].value == null }
            .fold(this) { board, index -> board.with(index, Cell(board[index].solution, value = board[index].solution)) }

    @Test
    fun `a hint shows where to look, counts once and queues one save`() {
        val viewModel = running(example4)

        val look = viewModel.openHint().shouldBeInstanceOf<HintPanel.Look>()

        look.step.technique shouldBe Technique.POINTING
        viewModel.sudoku.info.hintsUsed shouldBe 1
        viewModel.sudoku.info.notesMade shouldBe 0
        viewModel.sudoku.board shouldBe POINTING.board
        saves shouldBe listOf(viewModel.sudoku)
    }

    @Test
    fun `the reason and the way back change neither the game nor a save`() {
        val viewModel = running(example4)
        val why = viewModel.openWhy()
        val opened = viewModel.sudoku

        viewModel.onHintBack(why)
        viewModel.hint.value shouldBe HintPanel.Look(why.step)
        viewModel.onHintExplained(HintPanel.Look(why.step))
        viewModel.onHintClosed()
        idleMainLooper()

        viewModel.hint.value.shouldBeNull()
        viewModel.sudoku shouldBe opened
        saves shouldBe listOf(opened)
    }

    @Test
    fun `carrying out a removal writes the notes it leaves and saves them`() {
        val viewModel = running(example4)

        val done = viewModel.carryOut().shouldBeInstanceOf<HintPanel.NotesDone>()

        done.step.removes shouldBe POINTING.step.removes
        done.searching shouldBe false

        viewModel.sudoku.board[35].notes shouldBe NoteMask.of(3)
        viewModel.sudoku.board[53].notes shouldBe NoteMask.of(2, 3, 6)
        viewModel.sudoku.info.notesMade shouldBe 4
        saves.last() shouldBe viewModel.sudoku
        saves.size shouldBe 2
    }

    @Test
    fun `the next step and its number belong to the paid hint`() {
        val viewModel = running(example4)
        viewModel.carryOut()

        val look = viewModel.goToNext().shouldBeInstanceOf<HintPanel.Look>()
        saves.size shouldBe 2
        viewModel.onHintExplained(look)
        viewModel.onHintCarriedOut(HintPanel.Why(look.step))
        idleMainLooper()

        viewModel.hint.value shouldBe HintPanel.NumberDone(cell = 33, digit = 8)
        viewModel.sudoku.board[33] shouldBe Cell(8, value = 8, origin = CellOrigin.HINT)
        viewModel.sudoku.info.hintsUsed shouldBe 1
        saves.size shouldBe 3

        viewModel.onHintClosed()
        viewModel.openHint()
        viewModel.sudoku.info.hintsUsed shouldBe 2
    }

    @Test
    fun `the search for the next step shows on the panel`() {
        val viewModel = running(example4)
        val done = viewModel.carryOut().shouldBeInstanceOf<HintPanel.NotesDone>()

        viewModel.onNextHint(done)

        viewModel.hint.value shouldBe HintPanel.NotesDone(done.step, searching = true)
    }

    @Test
    fun `a search shows only when it takes long`() {
        val viewModel = running(example4)

        viewModel.onHint()
        viewModel.hintSearching.value shouldBe false
        idleMainLooper()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

        viewModel.hint.value.shouldBeInstanceOf<HintPanel.Look>()
        viewModel.hintSearching.value shouldBe false
    }

    @Test
    fun `a panel closed during the search for the next step stays closed`() {
        val viewModel = running(example4)
        viewModel.onNextHint(viewModel.carryOut().shouldBeInstanceOf<HintPanel.NotesDone>())

        viewModel.onHintClosed()
        idleMainLooper()

        viewModel.hint.value.shouldBeNull()
    }

    @Test
    fun `opening the hint again on the same board costs nothing, also after a removal`() {
        val viewModel = running(example4)
        viewModel.openHint()
        viewModel.onHintClosed()

        viewModel.carryOut()
        viewModel.onHintClosed()
        viewModel.openHint()

        viewModel.sudoku.info.hintsUsed shouldBe 1
    }

    @Test
    fun `a note of the player makes the next hint a new one until it is taken back`() {
        val viewModel = running(example4)
        viewModel.openHint()
        viewModel.onHintClosed()

        viewModel.onMove(BoardMove.ToggleNote(35, 3))
        viewModel.onMove(BoardMove.ToggleNote(35, 3))
        viewModel.openHint()
        viewModel.sudoku.info.hintsUsed shouldBe 1

        viewModel.onHintClosed()
        viewModel.onMove(BoardMove.ToggleNote(35, 3))
        viewModel.openHint()
        viewModel.sudoku.info.hintsUsed shouldBe 2
    }

    @Test
    fun `the selected cell steers the hint and loses the selection once it is filled`() {
        val viewModel = running(miniSudoku())
        viewModel.onTap(InputTap.Cell(11))

        viewModel.carryOut() shouldBe HintPanel.NumberDone(cell = 11, digit = 2)

        viewModel.input.value.selection
            .shouldBeNull()
    }

    @Test
    fun `a selected digit stays until the hint completes it`() {
        val viewModel = running(miniSudoku())
        viewModel.onTap(InputTap.Digit(1))

        viewModel.carryOut() shouldBe HintPanel.NumberDone(cell = 2, digit = 1)
        viewModel.input.value.selection shouldBe Selection.Digit(1)

        viewModel.onHintClosed()
        listOf(5, 15).forEach { viewModel.onMove(BoardMove.Enter(it, 1)) }
        viewModel.input.value.selection shouldBe Selection.Digit(1)
    }

    @Test
    fun `the hint that completes the selected digit drops the selection`() {
        val board = listOf(5, 15).fold(miniSudoku().board) { board, cell -> board.with(cell, Cell(1, value = 1)) }
        val viewModel = running(miniSudoku().copy(board = board))
        viewModel.onTap(InputTap.Digit(1))

        viewModel.carryOut() shouldBe HintPanel.NumberDone(cell = 2, digit = 1)

        viewModel.input.value.selection
            .shouldBeNull()
    }

    @Test
    fun `the last number wins the game, closes the panel and starts the wrap-up`() {
        val sudoku = miniSudoku()
        val viewModel = running(sudoku.copy(board = sudoku.board.solvedExcept(15)))

        viewModel.onHintCarriedOut(viewModel.openWhy())

        viewModel.hint.value.shouldBeNull()
        viewModel.playing.phase shouldBe Phase.Won
        viewModel.completion.value shouldBe SudokuCompletion.Running
        idleMainLooper()
        viewModel.completion.value.shouldBeInstanceOf<SudokuCompletion.Summary>()
    }

    @Test
    fun `a wrong number costs no hint and its deletion closes the panel`() {
        val viewModel = running(miniSudoku())
        viewModel.onMove(BoardMove.Enter(5, 2))

        val wrong = viewModel.openHint()
        wrong shouldBe HintPanel.WrongNumber(cell = 5)
        viewModel.onWrongNumberDeleted(HintPanel.WrongNumber(cell = 5))
        idleMainLooper()

        viewModel.hint.value.shouldBeNull()
        viewModel.sudoku.board[5] shouldBe Cell(1)
        viewModel.sudoku.info.hintsUsed shouldBe 0
        viewModel.sudoku.info.eraserUsed shouldBe true
    }

    @Test
    fun `without an explanation the selected cell is filled in for the same hint`() {
        val viewModel = running(TWO_SOLUTIONS)
        viewModel.onTap(InputTap.Cell(63))

        viewModel.openHint() shouldBe HintPanel.Unexplained
        viewModel.sudoku.info.hintsUsed shouldBe 1
        viewModel.onHintFilledIn()

        viewModel.hint.value shouldBe HintPanel.NumberDone(cell = 63, digit = 5)
        viewModel.sudoku.board[63].origin shouldBe CellOrigin.HINT
        viewModel.sudoku.info.hintsUsed shouldBe 1
    }

    @Test
    fun `an open hint takes no input`() {
        val viewModel = running(example4)
        val look = viewModel.openHint()
        val before = viewModel.sudoku

        viewModel.onTap(InputTap.Cell(35))
        viewModel.onNotesToggled()
        viewModel.onMove(BoardMove.Enter(35, 3)).shouldBeNull()
        viewModel.onFillNotes() shouldBe 0
        viewModel.openHint() shouldBe look

        viewModel.input.value.selection
            .shouldBeNull()
        viewModel.input.value.notesMode shouldBe false
        viewModel.sudoku shouldBe before
    }

    @Test
    fun `a change of the board drops the search`() {
        val moved = running(example4)
        moved.onHint()
        moved.onMove(BoardMove.ToggleNote(35, 3))
        val filled = running(example4)
        filled.onHint()
        filled.onFillNotes()
        idleMainLooper()

        listOf(moved, filled).forEach {
            it.hint.value.shouldBeNull()
            it.sudoku.info.hintsUsed shouldBe 0
        }
    }

    @Test
    fun `a second tap during the search counts no second hint`() {
        val viewModel = running(example4)
        viewModel.onHint()
        viewModel.onHint()
        idleMainLooper()

        viewModel.sudoku.info.hintsUsed shouldBe 1
        saves.size shouldBe 1
    }

    @Test
    fun `a pause keeps the hint, and a paused game reacts to nothing`() {
        val viewModel = running(example4)
        val why = viewModel.openWhy()

        viewModel.onPaused()
        val paused = viewModel.playing
        viewModel.onHintBack(why)
        viewModel.onHintCarriedOut(why)
        viewModel.onHintFilledIn()
        viewModel.onHintClosed()
        viewModel.onHint()
        viewModel.onNextHint(HintPanel.NotesDone(POINTING.step, searching = false))
        viewModel.onWrongNumberDeleted(HintPanel.WrongNumber(cell = 35))

        viewModel.hint.value shouldBe why
        viewModel.playing shouldBe paused
    }

    @Test
    fun `closing without an open hint changes nothing`() {
        val viewModel = running(example4)
        val before = viewModel.playing

        viewModel.onHintClosed()

        viewModel.hint.value.shouldBeNull()
        viewModel.playing shouldBe before
    }

    @Test
    fun `a button of an older panel does nothing`() {
        val viewModel = running(example4)
        val why = viewModel.openWhy()
        viewModel.onHintBack(why)
        val before = viewModel.sudoku

        viewModel.onHintCarriedOut(why)
        viewModel.onHintFilledIn()
        viewModel.onNextHint(HintPanel.NotesDone(POINTING.step, searching = false))
        viewModel.onWrongNumberDeleted(HintPanel.WrongNumber(cell = 35))

        viewModel.hint.value shouldBe HintPanel.Look(why.step)
        viewModel.sudoku shouldBe before
    }

    @Test
    fun `a daily and a level sudoku open no hint`() {
        listOf(GameMode.Level(3), GameMode.Daily(LocalDate.of(2026, 1, 15))).forEach { mode ->
            val viewModel = running(miniSudoku(mode = mode))

            viewModel.openHint().shouldBeNull()

            viewModel.sudoku.info.hintsUsed shouldBe 0
        }
        saves.shouldBeEmpty()
    }

    @Test
    fun `a restart closes the hint and the first hint of the new round counts`() {
        val viewModel = running(miniSudoku())
        viewModel.openHint()
        viewModel.onHintClosed()
        listOf(2, 3, 4).forEach { viewModel.onMove(BoardMove.Enter(5, it)) }
        viewModel.playing.phase shouldBe Phase.Lost

        viewModel.onRestart()
        idleMainLooper()
        viewModel.onGameStarted(viewModel.game.value.shouldBeInstanceOf<SudokuGame.Ready>())
        viewModel.onResumed()
        viewModel.hint.value.shouldBeNull()
        viewModel.openHint()

        viewModel.sudoku.info.hintsUsed shouldBe 1
    }

    @Test
    fun `the way back from a strategy goes on with the game once`() {
        val viewModel = running(example4)
        val why = viewModel.openWhy()
        viewModel.onStrategyOpened(started = true)
        viewModel.onPaused()

        viewModel.onStrategyClosed() shouldBe true
        viewModel.playing.running shouldBe true
        viewModel.hint.value shouldBe why

        viewModel.onPaused()
        viewModel.onStrategyClosed() shouldBe false
        viewModel.playing.running shouldBe false
    }

    @Test
    fun `a dropped start of a strategy page leaves the game paused`() {
        val viewModel = running(example4)
        viewModel.openWhy()
        viewModel.onStrategyOpened(started = false)
        viewModel.onPaused()

        viewModel.onStrategyClosed() shouldBe false
        viewModel.playing.running shouldBe false
    }

    @Test
    fun `the next game starts without the hint of the won one`() {
        val sudoku = miniSudoku()
        val viewModel = running(sudoku.copy(board = sudoku.board.solvedExcept(15)))
        viewModel.carryOut()

        viewModel.onFollowUp(FollowUp.NEW_GAME)
        idleMainLooper()

        viewModel.game.value.shouldBeInstanceOf<SudokuGame.Ready>()
        viewModel.hint.value.shouldBeNull()
    }
}
