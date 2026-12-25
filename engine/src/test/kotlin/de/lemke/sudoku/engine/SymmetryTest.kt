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

/** The lines of a side in a new order that keeps each block of [block] lines together. */
private fun shuffledLines(
    side: Int,
    block: Int,
    random: SplitMix64,
): List<Int> =
    IntArray(side / block) { it }.also(random::shuffle).flatMap { first ->
        IntArray(block) { first * block + it }.also(random::shuffle).asList()
    }

private fun moved(
    board: List<Int>,
    box: Int,
    random: SplitMix64,
    transpose: Boolean,
): List<Int> {
    val side = box * box
    val rows = shuffledLines(side, box, random)
    val columns = shuffledLines(side, box, random)
    val names = IntArray(side) { it + 1 }.also(random::shuffle)
    return List(board.size) { cell ->
        val at = if (transpose) cell % side * side + cell / side else cell
        val digit = board[rows[at / side] * side + columns[at % side]]
        if (digit == 0) 0 else names[digit - 1]
    }
}

private class ChainPuzzle(
    val box: Int,
    val givens: Int,
    val seed: Long,
)

/** Puzzles with several chains of the same length to one cell. */
private val CHAIN_PUZZLES =
    listOf(1332L, 3886L, 4094L, 4520L).map { ChainPuzzle(box = 3, givens = 23, seed = it) } + ChainPuzzle(box = 4, givens = 116, seed = 471)

private const val PUZZLES = 200
private const val MOVES = 20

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

        CHAIN_PUZZLES.forEach { chain ->
            val side = chain.box * chain.box
            should("rate the ${side}x$side puzzle of seed ${chain.seed} the same however its lines and digits are moved") {
                val rules = Rules.boxes(chain.box, chain.box)
                val generated = engine.generate(rules, chain.givens, chain.seed)
                val puzzle = generated.solution.mapIndexed { cell, digit -> if (cell in generated.givens) digit else 0 }
                val before = rate(rules, puzzle)

                (0L until MOVES).forEach { move ->
                    withClue("move $move") {
                        val after = rate(rules, moved(puzzle, chain.box, SplitMix64(move), transpose = move % 2 == 1L))
                        after?.hardest shouldBe before?.hardest
                        (after?.effort ?: 0.0) shouldBe ((before?.effort ?: 0.0) plusOrMinus 0.000001)
                    }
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
