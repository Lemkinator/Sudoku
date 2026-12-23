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

import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

class TestPuzzleGeneratorTest : ShouldSpec(
    {
        listOf(
            SudokuSize.FOUR to 12,
            SudokuSize.NINE to 58,
            SudokuSize.SIXTEEN to 140,
        ).forEach { (size, emptyCells) ->
            should("leave $emptyCells cells of a $size EXPERT puzzle empty") {
                val board = TestPuzzleGenerator().generate(size, Difficulty.EXPERT)
                board.size shouldBe size
                board.cells.count { it.value == null } shouldBe emptyCells
            }
        }

        should("fill every row, column and block of a 16x16 puzzle with the digits 1 to 16") {
            val board = TestPuzzleGenerator().generate(SudokuSize.SIXTEEN, Difficulty.EXPERT)
            val rows = board.cells.map { it.solution }.chunked(16)
            rows[1] shouldBe (5..16).toList() + (1..4).toList()
            val digits = (1..16).toSet()
            rows.forEach { row -> row.toSet() shouldBe digits }
            (0 until 16).forEach { col -> rows.map { it[col] }.toSet() shouldBe digits }
            (0 until 16).forEach { block ->
                val blockRow = block / 4 * 4
                val blockCol = block % 4 * 4
                (blockRow until blockRow + 4).flatMap { row -> rows[row].subList(blockCol, blockCol + 4) }.toSet() shouldBe digits
            }
        }
    },
)
