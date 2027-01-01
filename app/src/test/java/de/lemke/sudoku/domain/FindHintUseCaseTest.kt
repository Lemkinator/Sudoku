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

import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.BoardMove
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Candidate
import de.lemke.sudoku.engine.Solutions
import de.lemke.sudoku.engine.SudokuEngine
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.miniSudoku
import de.lemke.sudoku.testSudoku
import de.lemke.sudoku.ui.board.POINTING
import de.lemke.sudoku.ui.board.SEVERAL_SOLUTIONS
import de.lemke.sudoku.ui.board.TWO_SOLUTIONS
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** Line 7 of `own-hard-9x9.txt` in the engine tests: the strategies stop after 12 steps. */
private const val BEYOND_THE_STRATEGIES = "000400000300950000001000004900000000060070001040000030090001003000080072520300040"

private fun gameOn(board: Board): Sudoku = testSudoku(size = board.size).copy(board = board)

private fun Sudoku.played(move: BoardMove): Sudoku = play(move).shouldNotBeNull().sudoku

private suspend fun FindHintUseCase.stepOf(
    sudoku: Sudoku,
    near: Int? = null,
) = invoke(sudoku, near).shouldBeInstanceOf<Hint.Explained>().step

@OptIn(ExperimentalCoroutinesApi::class)
class FindHintUseCaseTest : ShouldSpec(
    {
        val findHint = FindHintUseCase(UnconfinedTestDispatcher())

        should("explain the easiest step") {
            val step = findHint.stepOf(gameOn(POINTING.board))

            step.technique shouldBe Technique.POINTING
            step.removes shouldBe setOf(Candidate(35, 8), Candidate(53, 8))
        }

        should("go on with the number once the notes of the step are gone") {
            val sudoku = gameOn(POINTING.board)

            val next = findHint.stepOf(sudoku.withNotesRuledOut(findHint.stepOf(sudoku)))

            next.places shouldBe Candidate(33, 8)
        }

        should("repeat the step when the player's notes of a cell lack the right number") {
            val sudoku = gameOn(POINTING.board).played(BoardMove.ToggleNote(35, 8))

            val step = findHint.stepOf(sudoku)

            step.removes shouldBe setOf(Candidate(35, 8), Candidate(53, 8))
            sudoku.withNotesRuledOut(step).board[35].notes shouldBe NoteMask.of(3)
        }

        should("prefer a step for the cell near which the player looks") {
            findHint.stepOf(miniSudoku(), near = 2).places shouldBe Candidate(2, 1)
            findHint.stepOf(miniSudoku(), near = 11).places shouldBe Candidate(11, 2)
        }

        should("report the first wrong number instead of a step") {
            val sudoku = miniSudoku().played(BoardMove.Enter(11, 1)).played(BoardMove.Enter(5, 2))

            findHint(sudoku, near = 2) shouldBe Hint.WrongNumber(5)
        }

        should("count the correct numbers of the player") {
            val board = miniSudoku().board
            val sudoku =
                listOf(2, 5, 6, 7, 11, 12, 13).fold(miniSudoku()) { game, cell ->
                    game.played(BoardMove.Enter(cell, board[cell].solution))
                }

            findHint.stepOf(sudoku).places shouldBe Candidate(15, 1)
        }

        should("explain nothing where the strategies end") {
            val digits = BEYOND_THE_STRATEGIES.map(Char::digitToInt)
            val solution = SudokuEngine().solve(SudokuSize.NINE.rules, digits).shouldBeInstanceOf<Solutions.Unique>().board
            var sudoku = gameOn(Board.of(SudokuSize.NINE, solution, digits.indices.filter { digits[it] != 0 }.toSet()))
            repeat(12) {
                val step = findHint.stepOf(sudoku)
                val place = step.places
                sudoku =
                    if (place == null) {
                        sudoku.withNotesRuledOut(step)
                    } else {
                        sudoku.copy(board = sudoku.board.with(place.cell, Cell(place.digit, value = place.digit)))
                    }
            }

            findHint(sudoku, near = null) shouldBe Hint.Unexplained
        }

        should("explain no step that assumes a single solution where the givens have two") {
            findHint(TWO_SOLUTIONS, near = null) shouldBe Hint.Unexplained
        }

        should("explain a harder step where only the easiest one assumes a single solution") {
            val step = findHint.stepOf(SEVERAL_SOLUTIONS)

            step.technique shouldBe Technique.FINNED_FISH
            step.removes shouldBe setOf(Candidate(8, 6))
        }

        should("find nothing in a daily or level sudoku") {
            findHint(miniSudoku(mode = GameMode.Level(3)), near = null).shouldBeNull()
            findHint(miniSudoku(mode = GameMode.Daily(LocalDate.of(2026, 12, 31))), near = null).shouldBeNull()
        }

        should("search on the passed dispatcher") {
            coroutineScope {
                val dispatcher = StandardTestDispatcher()
                val hint = async(start = CoroutineStart.UNDISPATCHED) { FindHintUseCase(dispatcher)(miniSudoku(), near = 2) }

                hint.isCompleted shouldBe false
                dispatcher.scheduler.advanceUntilIdle()

                hint.await().shouldBeInstanceOf<Hint.Explained>()
            }
        }
    },
)
