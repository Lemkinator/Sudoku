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

import de.sfuhrm.sudoku.Creator
import de.sfuhrm.sudoku.GameMatrix
import de.sfuhrm.sudoku.GameMatrixFactory
import de.sfuhrm.sudoku.GameSchemas
import de.sfuhrm.sudoku.Solver
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

private const val SIDE = 9

private fun libraryMatrix(puzzle: List<Int>): GameMatrix =
    GameMatrixFactory().newGameMatrix(GameSchemas.SCHEMA_9X9).apply {
        setAll(Array(SIDE) { row -> ByteArray(SIDE) { column -> puzzle[row * SIDE + column].toByte() } })
    }

private fun GameMatrix.digits() = array.flatMap { row -> row.map { it.toInt() } }

private fun librarySolutions(puzzle: List<Int>) = Solver(libraryMatrix(puzzle)).apply { setLimit(2) }.solve().map { it.digits() }

class LibraryOracleTest : ShouldSpec() {
    private val engine = SudokuEngine()
    private val rules = Rules.boxes(3, 3)

    init {
        listOf(30, 23).forEach { givens ->
            should("agree with the library solver on 1000 puzzles with $givens givens wanted") {
                (0L until 1_000).forEach { seed ->
                    val generated = engine.generate(rules, givens, seed)
                    val puzzle = generated.solution.mapIndexed { cell, digit -> if (cell in generated.givens) digit else 0 }

                    withClue("seed $seed") { librarySolutions(puzzle) shouldBe listOf(generated.solution) }
                }
            }
        }

        should("solve 200 puzzles of the library to the board they were made from") {
            repeat(200) {
                val full = Creator.createFull(GameSchemas.SCHEMA_9X9)
                val board = full.digits()
                val puzzle = Creator.createRiddle(full).digits()

                withClue(puzzle.joinToString("")) { engine.solve(rules, puzzle) shouldBe Solutions.Unique(board) }
            }
        }
    }
}
