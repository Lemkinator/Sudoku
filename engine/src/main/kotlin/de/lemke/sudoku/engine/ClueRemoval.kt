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

private const val SOLUTIONS_TO_KEEP_A_CLUE = 1

internal class ClueRemoval(
    private val rules: Rules,
    private val limits: Limits,
) {
    private val search = Search(rules)

    /**
     * Clears cells of the full [board] in random order until [givens] are left. A clue only goes if a finished search proves that no other
     * digit fits its cell, so the puzzle keeps its one solution. One pass: it can end with more givens than wanted.
     */
    fun remove(
        board: IntArray,
        givens: Int,
        random: SplitMix64,
        checkCancelled: () -> Unit,
    ): Removal {
        val order = IntArray(board.size) { it }.also(random::shuffle)
        val candidates = IntArray(board.size) { 1 shl board[it].dec() }
        val left = board.indices.toMutableSet()
        var nodes = 0
        var spentChecks = 0
        var highestCheck = 0
        for (cell in order) {
            if (left.size <= givens || nodes >= limits.puzzleNodes) break
            checkCancelled()
            val clue = candidates[cell]
            candidates[cell] = rules.allDigits and clue.inv()
            val nodeLimit = minOf(limits.checkNodes, limits.puzzleNodes - nodes)
            val outcome = search.run(candidates, SOLUTIONS_TO_KEEP_A_CLUE, nodeLimit, checkCancelled)
            nodes += outcome.nodes
            highestCheck = maxOf(highestCheck, outcome.nodes)
            if (outcome.limitHit) spentChecks++
            if (outcome.solutions == 0 && !outcome.limitHit) {
                candidates[cell] = rules.allDigits
                left -= cell
            } else {
                candidates[cell] = clue
            }
        }
        return Removal(left, nodes, spentChecks, highestCheck)
    }

    class Removal(
        val givens: Set<Int>,
        val nodes: Int,
        val spentChecks: Int,
        val highestCheck: Int,
    )
}
