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

package de.lemke.sudoku.ui.learn

import androidx.annotation.StringRes
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameInfo
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuId
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.apply
import de.lemke.sudoku.ui.game.BoardInput
import de.lemke.sudoku.ui.game.InputTap
import de.lemke.sudoku.ui.game.reduceInput
import java.io.Serializable
import java.time.LocalDateTime

private const val PUZZLE = "42.3" + "3..." + "143." + "..4."
private const val SOLUTION = "4213" + "3124" + "1432" + "2341"

private const val ROW_GAP = 2
private const val COLUMN_GAP = 6
private const val BLOCK_GAP = 7
private const val ALL_GAP = 13
private const val CORNER_GAP = 15
private const val ABOVE_CORNER_GAP = 11
private const val FREE_BLOCK_GAP = 5
private const val FREE_ROW_GAP = 12

private val TASK_NOTES = NoteMask.of(1, 2)

internal val lessonSudoku =
    Sudoku(
        info =
            GameInfo(
                id = SudokuId("lesson"),
                size = SudokuSize.FOUR,
                difficulty = Difficulty.VERY_EASY,
                mode = GameMode.Normal,
                created = LocalDateTime.MIN,
                updated = LocalDateTime.MIN,
            ),
        board = Board.of(SudokuSize.FOUR, SOLUTION.map { it.digitToInt() }, PUZZLE.indices.filter { PUZZLE[it] != '.' }.toSet()),
    )

/** A part of the board that holds each digit once. */
enum class Region {
    ROW,
    COLUMN,
    BLOCK,
    ;

    fun cells(
        board: Board,
        index: Int,
    ): List<Int> =
        when (this) {
            ROW -> board.rowOf(index)
            COLUMN -> board.columnOf(index)
            BLOCK -> board.blockOf(index)
        }
}

/**
 * One step of the lesson. The player can only change its [cells]. [regions] show the digit of the task, the one it
 * teaches first.
 */
enum class LessonTask(
    @param:StringRes val text: Int,
    val cells: Set<Int>,
    val regions: List<Region> = emptyList(),
) {
    ROW(R.string.lesson_row, setOf(ROW_GAP), listOf(Region.ROW)),
    COLUMN(R.string.lesson_column, setOf(COLUMN_GAP), listOf(Region.COLUMN)),
    BLOCK(R.string.lesson_block, setOf(BLOCK_GAP), listOf(Region.BLOCK)),
    ALL(R.string.lesson_all, setOf(ALL_GAP), Region.entries),
    NOTES(R.string.lesson_notes, setOf(CORNER_GAP)),
    CLEANUP(R.string.lesson_cleanup, setOf(ABOVE_CORNER_GAP)),
    FREE(R.string.lesson_free, setOf(FREE_BLOCK_GAP, FREE_ROW_GAP, CORNER_GAP)),
    ;

    fun isDone(board: Board): Boolean =
        when (this) {
            NOTES -> cells.all { board[it].notes == TASK_NOTES }
            ROW, COLUMN, BLOCK, ALL, CLEANUP, FREE -> cells.all { board[it].correct }
        }
}

/** The answer to the last tap; it stands in for the text of the task until the next tap. */
sealed interface LessonReply : Serializable {
    data class Elsewhere(val index: Int) : LessonReply

    data class AlreadyIn(
        val region: Region,
        val digit: Int,
    ) : LessonReply

    data object SecondNote : LessonReply

    data object OnlyOneAndTwo : LessonReply

    data object NotesOff : LessonReply

    data object NotesOn : LessonReply
}

enum class LessonEnd { SOLVED, SKIPPED }

data class LessonState(
    val task: LessonTask = LessonTask.entries.first(),
    val input: BoardInput = BoardInput(),
    private val digits: List<Int?> = lessonSudoku.board.cells.map { it.value },
    private val notes: List<Int> = lessonSudoku.board.cells.map { it.notes.bits },
    val reply: LessonReply? = null,
    val replyCount: Int = 0,
    val end: LessonEnd? = null,
) : Serializable {
    val board: Board
        get() =
            Board(
                SudokuSize.FOUR,
                lessonSudoku.board.cells.mapIndexed { index, cell -> cell.copy(value = digits[index], notes = NoteMask(notes[index])) },
            )

    /** The cells the text of the task talks about. */
    val marked: Set<Int>
        get() =
            when {
                task.regions.isNotEmpty() -> task.regions.flatMap { region -> task.cells.flatMap { region.cells(board, it) } }.toSet()
                task == LessonTask.FREE -> emptySet()
                else -> task.cells
            }

    fun tap(tap: InputTap): LessonState =
        when {
            end != null -> this
            tap is InputTap.Cell && tap.index !in task.cells -> elsewhere()
            else -> step(tap)
        }

    fun erase(index: Int): LessonState = if (end == null && index in task.cells) play(BoardMove.Erase(index)) else this

    fun toggleNotes(): LessonState = if (end == null) copy(input = input.copy(notesMode = !input.notesMode), reply = null) else this

    fun skip(): LessonState = if (end == null) copy(end = LessonEnd.SKIPPED) else this

    private fun step(tap: InputTap): LessonState {
        val step = reduceInput(input, tap, lessonSudoku.copy(board = board))
        val refusal = step.move?.let(::refusalOf)
        return when {
            step.move == null -> copy(input = step.input, reply = null)
            refusal != null -> replied(refusal)
            else -> copy(input = step.input).play(step.move)
        }
    }

    private fun refusalOf(move: BoardMove): LessonReply? =
        when {
            task == LessonTask.NOTES && move is BoardMove.Enter -> LessonReply.NotesOff
            task == LessonTask.NOTES && move is BoardMove.ToggleNote && move.digit !in TASK_NOTES -> LessonReply.OnlyOneAndTwo
            task == LessonTask.CLEANUP && move is BoardMove.ToggleNote -> LessonReply.NotesOn
            else -> null
        }

    private fun elsewhere(): LessonState {
        val cell = task.cells.singleOrNull() ?: return copy(reply = null)
        return replied(LessonReply.Elsewhere(cell))
    }

    /** Counts each reply, so that the same one twice is still a new state. */
    private fun replied(reply: LessonReply): LessonState = copy(reply = reply, replyCount = replyCount + 1)

    private fun play(move: BoardMove): LessonState {
        val result = board.apply(move)
        val next = if (result == null) board else result.board
        val cell = next[move.index]
        val played = copy(digits = next.cells.map { it.value }, notes = next.cells.map { it.notes.bits }, reply = null)
        return when {
            task.isDone(next) -> {
                played.advance()
            }

            move is BoardMove.Enter && cell.error -> {
                played.replied(LessonReply.AlreadyIn(regionWith(move.digit, move.index), move.digit))
            }

            task == LessonTask.NOTES && move is BoardMove.ToggleNote && move.digit in cell.notes -> {
                played.copy(input = input.copy(selection = null)).replied(LessonReply.SecondNote)
            }

            else -> {
                played
            }
        }
    }

    private fun advance(): LessonState =
        if (task == LessonTask.entries.last()) {
            copy(end = LessonEnd.SOLVED)
        } else {
            copy(task = LessonTask.entries[task.ordinal + 1], input = input.copy(selection = null))
        }

    private fun regionWith(
        digit: Int,
        index: Int,
    ): Region =
        (task.regions + Region.entries).first { region ->
            region.cells(board, index).any { board[it].correct && board[it].solution == digit }
        }

    private companion object {
        private const val serialVersionUID: Long = 1
    }
}
