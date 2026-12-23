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

package de.lemke.sudoku.engine

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs

private class OwnPuzzle(
    val name: String,
    val rules: Rules,
    val puzzle: String,
    val solution: String,
    val clearedCell: Int,
)

private val OWN_PUZZLES =
    listOf(
        OwnPuzzle("4x4", Rules.boxes(2, 2), "0000003100020100", "1324423134122143", clearedCell = 6),
        OwnPuzzle("6x6", Rules.boxes(2, 3), "005020002000010200000103400060001000", "135624642315314256256143423561561432", 2),
        OwnPuzzle(
            "9x9",
            Rules.boxes(3, 3),
            "000000000376009020000540000402030081600000000000004709000900000940000030800000916",
            "254367198376189425189542673492736581617895342538214769763921854941658237825473916",
            clearedCell = 9,
        ),
    )

private fun String.cells() = map { it.digitToInt() }

class SolveTest : ShouldSpec() {
    private val engine = SudokuEngine()

    init {
        OWN_PUZZLES.forEach { own ->
            should("find the one solution of a ${own.name} puzzle and keep the puzzle as it was") {
                val puzzle = own.puzzle.cells().toMutableList()

                engine.solve(own.rules, puzzle) shouldBe Solutions.Unique(own.solution.cells())

                puzzle shouldBe own.puzzle.cells()
            }

            should("find several solutions once a ${own.name} puzzle loses a needed clue") {
                val puzzle = own.puzzle.cells().toMutableList()
                puzzle[own.clearedCell] shouldBe own.solution.cells()[own.clearedCell]

                puzzle[own.clearedCell] = 0

                engine.solve(own.rules, puzzle) shouldBe Solutions.Multiple
            }
        }

        should("find no solution for a digit that repeats in a row") {
            engine.solve(Rules.boxes(2, 2), "1100000000000000".cells()) shouldBe Solutions.None
        }

        should("find no solution for a cell without a digit left") {
            engine.solve(Rules.boxes(2, 2), "1230000400000000".cells()) shouldBe Solutions.None
        }

        should("find no solution without a guess for a digit that has no place left in a row") {
            val puzzle = MutableList(81) { 0 }
            puzzle[6] = 2
            puzzle[7] = 3
            puzzle[8] = 4
            puzzle[9] = 1
            puzzle[21] = 1

            SudokuEngine(Limits(solveNodes = 1)).solve(Rules.boxes(3, 3), puzzle) shouldBe Solutions.None
        }

        should("only forbid repeats in a unit that is smaller than the number of digits") {
            val rules = Rules(3, 2, listOf(listOf(0, 1)))

            engine.solve(rules, listOf(1, 1)) shouldBe Solutions.None
            engine.solve(rules, listOf(1, 0)) shouldBe Solutions.Multiple
            engine.solve(rules, listOf(1, 3)) shouldBe Solutions.Unique(listOf(1, 3))
        }

        should("stay undecided with one solution found and the limit spent, and tell two apart with one node more") {
            val rules = Rules(3, 2, listOf(listOf(0, 1)))

            SudokuEngine(Limits(solveNodes = 2)).solve(rules, listOf(1, 0)) shouldBe Solutions.Undecided
            SudokuEngine(Limits(solveNodes = 3)).solve(rules, listOf(1, 0)) shouldBe Solutions.Multiple
        }

        should("fill the digits 10 to 16 of a 16x16 puzzle") {
            val solution = List(256) { (it / 16 * 4 + it / 64 + it % 16) % 16 + 1 }
            val puzzle = solution.toMutableList()
            (9..15).forEach { puzzle[it] = 0 }

            engine.solve(Rules.boxes(4, 4), puzzle) shouldBe Solutions.Unique(solution)
        }

        should("accept a full right board as its own solution") {
            val board = "1324423134122143".cells()

            engine.solve(Rules.boxes(2, 2), board) shouldBe Solutions.Unique(board)
        }

        should("find several solutions for an empty board") {
            engine.solve(Rules.boxes(2, 2), List(16) { 0 }) shouldBe Solutions.Multiple
        }

        should("reject a puzzle of the wrong size or with a digit the board does not have") {
            val rules = Rules.boxes(2, 2)

            shouldThrow<IllegalArgumentException> { engine.solve(rules, List(15) { 0 }) }
            shouldThrow<IllegalArgumentException> { engine.solve(rules, List(16) { if (it == 0) 5 else 0 }) }
            shouldThrow<IllegalArgumentException> { engine.solve(rules, List(16) { if (it == 0) -1 else 0 }) }
        }

        should("stay undecided when the work limit runs out") {
            SudokuEngine(Limits(solveNodes = 1)).solve(Rules.boxes(3, 3), List(81) { 0 }) shouldBe Solutions.Undecided
        }

        should("prove nothing with a limit of no node, and solve a puzzle without a guess in one") {
            val rules = Rules.boxes(3, 3)
            val own = OWN_PUZZLES.last()

            SudokuEngine(Limits(solveNodes = 0)).solve(rules, own.puzzle.cells()) shouldBe Solutions.Undecided
            SudokuEngine(Limits(solveNodes = 1)).solve(rules, own.puzzle.cells()) shouldBe Solutions.Unique(own.solution.cells())
        }

        should("pass on what the cancel check throws and search no further") {
            val cancellation = IllegalStateException("cancelled")
            var calls = 0

            val thrown =
                shouldThrow<IllegalStateException> {
                    engine.solve(Rules.boxes(4, 4), List(256) { 0 }) { if (++calls == 3) throw cancellation }
                }

            thrown shouldBeSameInstanceAs cancellation
            calls shouldBe 3
        }
    }
}
