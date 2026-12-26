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

import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val CELLS = 16
private const val CLUE_SUBSETS = 1 shl CELLS

class ExhaustiveSolveTest : ShouldSpec() {
    init {
        should("agree with a naive solver on every clue subset of the 4x4 boards that start with 1234") {
            val engine = SudokuEngine()
            val rules = Rules.boxes(2, 2)
            val naive = NaiveSolver(2, 2)
            val boards = naive.solutions(listOf(1, 2, 3, 4) + List(CELLS - 4) { 0 })
            val disagreements = mutableListOf<List<Int>>()
            val uniqueByClues = IntArray(CELLS + 1)
            val needed = mutableMapOf<Technique?, Int>()

            boards.forEach { board ->
                for (subset in 0 until CLUE_SUBSETS) {
                    val puzzle = List(CELLS) { if (subset shr it and 1 == 1) board[it] else 0 }
                    val unique = naive.solutions(puzzle, stopAt = 2).size == 1
                    val expected = if (unique) Solutions.Unique(board) else Solutions.Multiple
                    if (engine.solve(rules, puzzle) != expected) disagreements += puzzle
                    if (unique) {
                        uniqueByClues[subset.countOneBits()]++
                        needed.merge(rate(rules, puzzle)?.hardest, 1, Int::plus)
                    }
                }
            }

            boards.size shouldBe 12
            disagreements.shouldBeEmpty()
            uniqueByClues.sum() shouldBe 565_820
            uniqueByClues.take(4) shouldBe listOf(0, 0, 0, 0)
            uniqueByClues[4] shouldBe 1_072
            needed shouldBe mapOf(Technique.FULL_HOUSE to 294_540, Technique.BOX_SINGLE to 271_280)
        }
    }
}
