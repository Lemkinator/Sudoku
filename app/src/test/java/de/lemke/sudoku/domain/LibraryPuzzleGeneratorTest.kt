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

package de.lemke.sudoku.domain

import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import de.sfuhrm.sudoku.GameMatrix
import de.sfuhrm.sudoku.GameMatrixFactory
import de.sfuhrm.sudoku.GameSchema
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

class LibraryPuzzleGeneratorTest : ShouldSpec(
    {
        val generator = LibraryPuzzleGenerator()

        should("leave 51 cells of a 9x9 HARD puzzle empty") {
            val board = generator.generate(SudokuSize.NINE, Difficulty.HARD)
            board.size shouldBe SudokuSize.NINE
            board.cells.count { it.value == null } shouldBe 51
        }

        // A real 16x16 createFull can backtrack for minutes.
        should("take a 16x16 puzzle's solution from the full board and leave 100 cells empty") {
            val board = LibraryPuzzleGenerator(::patternMatrix).generate(SudokuSize.SIXTEEN, Difficulty.MEDIUM)
            val rows = board.cells.map { it.solution }.chunked(16)
            rows[0] shouldBe (1..16).toList()
            rows[1] shouldBe (5..16).toList() + (1..4).toList()
            board.cells.count { it.value == null } shouldBe 100
        }

        should("fill a 4x4 puzzle with the digits 1 to 4") {
            val board = generator.generate(SudokuSize.FOUR, Difficulty.MEDIUM)
            board.cells.map { it.solution }.toSet() shouldBe setOf(1, 2, 3, 4)
        }

        should("show the solution on given cells and no value on the others") {
            val board = generator.generate(SudokuSize.NINE, Difficulty.EASY)
            board.cells.map { it.origin }.toSet() shouldBe setOf(CellOrigin.GIVEN, CellOrigin.PLAYER)
            board.cells.filter { it.origin == CellOrigin.GIVEN }.forEach { it.value shouldBe it.solution }
            board.cells.filter { it.origin == CellOrigin.PLAYER }.forEach { it.value shouldBe null }
        }
    },
)

private fun patternMatrix(schema: GameSchema): GameMatrix {
    val size = schema.width
    val blockSize = schema.blockWidth
    return GameMatrixFactory().newGameMatrix(schema).apply {
        setAll(
            Array(size) { row ->
                ByteArray(size) { col -> ((blockSize * (row % blockSize) + row / blockSize + col) % size + 1).toByte() }
            },
        )
    }
}
