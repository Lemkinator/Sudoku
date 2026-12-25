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

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe

/**
 * Three changes that keep the rules of a box board: other names for the digits, two swapped rows of one band and mirrored columns.
 */
private class Symmetry(
    private val rules: Rules,
    boxRows: Int,
    random: SplitMix64,
) {
    private val side = rules.digits
    private val names = IntArray(side) { it + 1 }.also(random::shuffle)
    private val rows = IntArray(side) { it }

    init {
        val firstOfBand = random.below(side / boxRows) * boxRows
        rows[firstOfBand] = firstOfBand + 1
        rows[firstOfBand + 1] = firstOfBand
    }

    fun apply(board: List<Int>): List<Int> =
        List(rules.cellCount) { cell ->
            val digit = board[rows[cell / side] * side + (side - 1 - cell % side)]
            if (digit == 0) 0 else names[digit - 1]
        }
}

private fun transposed(board: List<Int>): List<Int> = List(board.size) { board[it % 9 * 9 + it / 9] }

private const val PUZZLES = 200

class SymmetryTest : ShouldSpec() {
    private val engine = SudokuEngine()

    init {
        should("rate a 9x9 puzzle the same with relabelled, swapped, mirrored and transposed cells") {
            val rules = Rules.boxes(3, 3)

            (0L until PUZZLES).forEach { seed ->
                val generated = engine.generate(rules, 24, seed)
                val puzzle = generated.solution.mapIndexed { cell, digit -> if (cell in generated.givens) digit else 0 }
                val moved = transposed(Symmetry(rules, 3, SplitMix64(seed)).apply(puzzle))

                withClue("seed $seed") {
                    val before = rate(rules, puzzle)
                    val after = rate(rules, moved)
                    after?.hardest shouldBe before?.hardest
                    (after?.effort ?: 0.0) shouldBe ((before?.effort ?: 0.0) plusOrMinus 0.000001)
                }
            }
        }

        listOf(Triple(2, 3, 12), Triple(3, 3, 30)).forEach { (boxRows, boxColumns, givens) ->
            val side = boxRows * boxColumns
            should("move the solution of a ${side}x$side puzzle along with its relabelled, swapped and mirrored cells") {
                val rules = Rules.boxes(boxRows, boxColumns)

                (0L until PUZZLES).forEach { seed ->
                    val generated = engine.generate(rules, givens, seed)
                    val symmetry = Symmetry(rules, boxRows, SplitMix64(seed))
                    val puzzle = generated.solution.mapIndexed { cell, digit -> if (cell in generated.givens) digit else 0 }
                    val cleared = puzzle.toMutableList().also { it[generated.givens.first()] = 0 }

                    withClue("seed $seed") {
                        engine.solve(rules, symmetry.apply(puzzle)) shouldBe Solutions.Unique(symmetry.apply(generated.solution))
                        val before = engine.solve(rules, cleared)
                        val after = engine.solve(rules, symmetry.apply(cleared))
                        after::class shouldBe before::class
                    }
                }
            }
        }
    }
}
