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

private const val MAX_DIGITS = Int.SIZE_BITS - 1

/**
 * The shape of a board. Each unit holds cell indices whose digits all differ; a unit with as many cells as [digits] holds every digit.
 */
class Rules(
    val digits: Int,
    val cellCount: Int,
    units: List<List<Int>>,
) {
    val units: List<List<Int>> = units.map { it.toList() }

    init {
        require(digits in 1..MAX_DIGITS) { "digits must be in 1..$MAX_DIGITS, was $digits" }
        require(cellCount > 0) { "cellCount must be positive, was $cellCount" }
        this.units.forEach { unit ->
            require(unit.size <= digits) { "A unit of ${unit.size} cells cannot hold $digits digits without a repeat" }
            require(unit.all { it in 0 until cellCount }) { "Unit $unit names a cell outside 0 until $cellCount" }
            require(unit.toSet().size == unit.size) { "Unit $unit repeats a cell" }
        }
    }

    internal val peers: List<IntArray> =
        List(cellCount) { cell ->
            this.units
                .filter { cell in it }
                .flatten()
                .toSet()
                .minus(cell)
                .toIntArray()
        }

    /** Whether two cells share a unit, as `sights[first][second]`. */
    internal val sights: List<BooleanArray> =
        peers.map { seen -> BooleanArray(cellCount).also { sight -> seen.forEach { sight[it] = true } } }

    internal val allDigits: Int = (1 shl digits) - 1

    companion object {
        /** Rows, columns and boxes of [boxRows] by [boxColumns] cells. */
        fun boxes(
            boxRows: Int,
            boxColumns: Int,
        ): Rules {
            require(boxRows > 0 && boxColumns > 0) { "A box needs rows and columns, was ${boxRows}x$boxColumns" }
            require(boxRows.toLong() * boxColumns <= MAX_DIGITS) { "A box holds at most $MAX_DIGITS cells, was ${boxRows}x$boxColumns" }
            val side = boxRows * boxColumns
            val rows = List(side) { row -> List(side) { column -> row * side + column } }
            val columns = List(side) { column -> List(side) { row -> row * side + column } }
            val boxes =
                List(side) { box ->
                    val firstRow = box / boxRows * boxRows
                    val firstColumn = box % boxRows * boxColumns
                    List(side) { i -> (firstRow + i / boxColumns) * side + firstColumn + i % boxColumns }
                }
            return Rules(side, side * side, rows + columns + boxes)
        }
    }
}
