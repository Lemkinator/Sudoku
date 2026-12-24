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

private const val SOLUTIONS_TO_TELL_APART = 2

class SudokuEngine internal constructor(
    private val limits: Limits,
) {
    constructor() : this(Limits())

    /**
     * Makes a puzzle with one solution. It aims for [givens] clues and can end with more. The same [seed] gives the same puzzle on every
     * device. [checkCancelled] runs at every search state and before every clue removal; what it throws leaves this call.
     */
    fun generate(
        rules: Rules,
        givens: Int,
        seed: Long,
        checkCancelled: () -> Unit = {},
    ): Generated {
        require(givens in 0..rules.cellCount) { "A board of ${rules.cellCount} cells cannot have $givens givens" }
        val random = SplitMix64(seed)
        val board = BoardFactory(limits).create(rules, random, checkCancelled)
        val removal = ClueRemoval(rules, limits).remove(board, givens, random, checkCancelled)
        return Generated(board.toList(), removal.givens)
    }

    /**
     * Tells how many ways [puzzle] can be completed. It holds one digit per cell, 0 for an empty cell. [checkCancelled] runs at every
     * search state; what it throws leaves this call.
     */
    fun solve(
        rules: Rules,
        puzzle: List<Int>,
        checkCancelled: () -> Unit = {},
    ): Solutions {
        require(puzzle.size == rules.cellCount) { "The puzzle has ${puzzle.size} cells, the board ${rules.cellCount}" }
        require(puzzle.all { it in 0..rules.digits }) { "The puzzle holds a digit outside 0..${rules.digits}" }
        val candidates = IntArray(puzzle.size) { if (puzzle[it] == 0) rules.allDigits else 1 shl puzzle[it].dec() }
        val outcome = Search(rules).run(candidates, SOLUTIONS_TO_TELL_APART, limits.solveNodes, checkCancelled)
        return when {
            outcome.solutions >= SOLUTIONS_TO_TELL_APART -> Solutions.Multiple
            outcome.limitHit -> Solutions.Undecided
            else -> outcome.board?.let { Solutions.Unique(it.toList()) } ?: Solutions.None
        }
    }
}
