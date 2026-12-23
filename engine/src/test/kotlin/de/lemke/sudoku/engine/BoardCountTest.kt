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
import io.kotest.matchers.shouldBe

private fun countBoards(
    rules: Rules,
    firstRow: List<Int> = emptyList(),
): Int {
    val candidates = IntArray(rules.cellCount) { cell -> firstRow.getOrNull(cell)?.let { 1 shl it.dec() } ?: rules.allDigits }
    val outcome = Search(rules).run(candidates, Int.MAX_VALUE, Int.MAX_VALUE) {}
    return outcome.solutions
}

class BoardCountTest : ShouldSpec() {
    init {
        should("find all 288 boards of 4x4, as the naive solver does") {
            countBoards(Rules.boxes(2, 2)) shouldBe 288
            NaiveSolver(2, 2).solutions(List(16) { 0 }).size shouldBe 288
        }

        should("find the 12 boards of 4x4 that start with 1234, as the naive solver does") {
            countBoards(Rules.boxes(2, 2), listOf(1, 2, 3, 4)) shouldBe 12
            NaiveSolver(2, 2).solutions(listOf(1, 2, 3, 4) + List(12) { 0 }).size shouldBe 12
        }

        // OEIS A291187: 28,200,960 boards of 6x6, 720 for each first row.
        should("find the 39168 boards of 6x6 that start with 123456") {
            countBoards(Rules.boxes(2, 3), listOf(1, 2, 3, 4, 5, 6)) shouldBe 39_168
        }

        should("find the 48 boards of a 4x4 with both diagonals") {
            val boxes = Rules.boxes(2, 2)
            val diagonals = listOf(listOf(0, 5, 10, 15), listOf(3, 6, 9, 12))

            countBoards(Rules(4, 16, boxes.units + diagonals)) shouldBe 48
        }
    }
}
