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

private const val NO_CELL = -1

/**
 * Depth-first search over candidate sets, one bit per digit that a cell can still take. It holds no state between runs, so one
 * instance can serve several threads if its [arrange] can. A branch tries the digits of its cell in the order that [arrange]
 * leaves them, handed over from the lowest up.
 */
internal class Search(
    rules: Rules,
    private val arrange: (IntArray) -> Unit = {},
) {
    private val peers = rules.peers
    private val fullUnits = rules.units.filter { it.size == rules.digits }.map { it.toIntArray() }
    private val allDigits = rules.allDigits

    /** Looks for up to [stopAt] completions of [candidates] in at most [nodeLimit] search states. */
    fun run(
        candidates: IntArray,
        stopAt: Int,
        nodeLimit: Int,
        checkCancelled: () -> Unit,
    ): Outcome {
        val run = Run(stopAt, nodeLimit, checkCancelled)
        run.visit(Grid(candidates.copyOf(), BooleanArray(candidates.size)))
        return Outcome(run.solutions, run.firstBoard, run.nodes, run.limitHit)
    }

    private inner class Run(
        private val stopAt: Int,
        private val nodeLimit: Int,
        private val checkCancelled: () -> Unit,
    ) {
        var solutions = 0
        var firstBoard: IntArray? = null
        var nodes = 0
        var limitHit = false

        fun visit(grid: Grid) {
            if (nodes >= nodeLimit) {
                limitHit = true
                return
            }
            checkCancelled()
            nodes++
            if (propagate(grid)) branch(grid)
        }

        private fun branch(grid: Grid) {
            val cell = grid.cellWithFewestCandidates()
            if (cell == NO_CELL) {
                solutions++
                if (firstBoard == null) firstBoard = grid.digits()
            } else {
                val digits = grid.candidates[cell].oneBits()
                arrange(digits)
                var next = 0
                while (next < digits.size && solutions < stopAt && !limitHit) {
                    val digit = digits[next++]
                    visit(grid.copy().also { it.candidates[cell] = digit })
                }
            }
        }
    }

    private fun Int.oneBits(): IntArray {
        var rest = this
        return IntArray(countOneBits()) { rest.takeLowestOneBit().also { digit -> rest -= digit } }
    }

    /** [settled] marks the cells whose only digit has left their peers. */
    private class Grid(
        val candidates: IntArray,
        val settled: BooleanArray,
    ) {
        fun copy() = Grid(candidates.copyOf(), settled.copyOf())

        fun cellWithFewestCandidates(): Int {
            var best = NO_CELL
            var fewest = Int.MAX_VALUE
            for (cell in candidates.indices) {
                val count = candidates[cell].countOneBits()
                if (count in 2..<fewest) {
                    best = cell
                    fewest = count
                }
            }
            return best
        }

        fun digits() = IntArray(candidates.size) { candidates[it].countTrailingZeroBits() + 1 }
    }

    private enum class Step { CHANGED, UNCHANGED, CONTRADICTION }

    private fun propagate(grid: Grid): Boolean {
        var step = Step.CHANGED
        while (step == Step.CHANGED) {
            step = settleSingles(grid)
            if (step == Step.UNCHANGED) step = placeHiddenSingles(grid.candidates)
        }
        return step == Step.UNCHANGED
    }

    private fun settleSingles(grid: Grid): Step {
        var step = Step.UNCHANGED
        for (cell in grid.candidates.indices) {
            val mask = grid.candidates[cell]
            if (mask == 0) return Step.CONTRADICTION
            if (!grid.settled[cell] && mask == mask.takeLowestOneBit()) {
                grid.settled[cell] = true
                step = Step.CHANGED
                for (peer in peers[cell]) grid.candidates[peer] = grid.candidates[peer] and mask.inv()
            }
        }
        return step
    }

    private fun placeHiddenSingles(candidates: IntArray): Step {
        var step = Step.UNCHANGED
        for (unit in fullUnits) {
            var once = 0
            var twice = 0
            for (cell in unit) {
                twice = twice or (once and candidates[cell])
                once = once or candidates[cell]
            }
            if (once != allDigits) return Step.CONTRADICTION
            val onePlace = once and twice.inv()
            for (cell in unit) {
                val hidden = candidates[cell] and onePlace
                if (hidden != 0 && hidden != candidates[cell]) {
                    // A second digit with no other place loses its only one here, so the next pass finds the contradiction.
                    candidates[cell] = hidden.takeLowestOneBit()
                    step = Step.CHANGED
                }
            }
        }
        return step
    }

    /** [board] is the first completion found, as digits. */
    class Outcome(
        val solutions: Int,
        val board: IntArray?,
        val nodes: Int,
        val limitHit: Boolean,
    )
}
