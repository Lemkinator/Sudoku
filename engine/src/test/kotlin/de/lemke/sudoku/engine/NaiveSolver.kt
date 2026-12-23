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

/** A second solver for proofs: plain digits, plain conflict scans, its own units and nothing from the engine. */
internal class NaiveSolver(
    boxRows: Int,
    boxColumns: Int,
) {
    private val side = boxRows * boxColumns
    private val cells = side * side
    private val conflicts =
        List(cells) { cell ->
            (0 until cells).filter { other ->
                val sameRow = cell / side == other / side
                val sameColumn = cell % side == other % side
                val sameBox = cell / side / boxRows == other / side / boxRows && cell % side / boxColumns == other % side / boxColumns
                other != cell && (sameRow || sameColumn || sameBox)
            }
        }

    /** Every completion of [puzzle], at most [stopAt] of them. */
    fun solutions(
        puzzle: List<Int>,
        stopAt: Int = Int.MAX_VALUE,
    ): List<List<Int>> {
        val found = mutableListOf<List<Int>>()
        fill(puzzle.toIntArray(), 0, stopAt, found)
        return found
    }

    private fun fill(
        board: IntArray,
        cell: Int,
        stopAt: Int,
        found: MutableList<List<Int>>,
    ) {
        if (cell == cells) {
            found += board.toList()
        } else if (board[cell] != 0) {
            fill(board, cell + 1, stopAt, found)
        } else {
            var digit = 1
            while (digit <= side && found.size < stopAt) {
                if (conflicts[cell].none { board[it] == digit }) {
                    board[cell] = digit
                    fill(board, cell + 1, stopAt, found)
                    board[cell] = 0
                }
                digit++
            }
        }
    }
}
