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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

private val FOUR_CELLS = listOf(0, 1, 2, 3)

class RulesTest : ShouldSpec() {
    init {
        should("build rows, columns and boxes of a 9x9 board") {
            val rules = Rules.boxes(3, 3)

            rules.digits shouldBe 9
            rules.cellCount shouldBe 81
            rules.units shouldHaveSize 27
            rules.peers.map { it.size }.toSet() shouldBe setOf(20)
            rules.units[0] shouldContainExactly listOf(0, 1, 2, 3, 4, 5, 6, 7, 8)
            rules.units[9] shouldContainExactly listOf(0, 9, 18, 27, 36, 45, 54, 63, 72)
            rules.units[26] shouldContainExactly listOf(60, 61, 62, 69, 70, 71, 78, 79, 80)
        }

        should("build a 16x16 and a 4x4 board") {
            Rules.boxes(4, 4).units shouldHaveSize 48
            Rules
                .boxes(4, 4)
                .peers
                .map { it.size }
                .toSet() shouldBe setOf(39)
            Rules
                .boxes(2, 2)
                .peers
                .map { it.size }
                .toSet() shouldBe setOf(7)
        }

        should("build a 6x6 board with boxes of two rows and three columns") {
            val rules = Rules.boxes(2, 3)

            rules.cellCount shouldBe 36
            rules.units shouldHaveSize 18
            rules.peers.map { it.size }.toSet() shouldBe setOf(12)
            rules.units[12] shouldContainExactly listOf(0, 1, 2, 6, 7, 8)
        }

        should("keep its units when the caller changes the lists") {
            val unit = FOUR_CELLS.toMutableList()
            val rules = Rules(4, 4, listOf(unit))

            unit[0] = 3

            rules.units.single() shouldContainExactly FOUR_CELLS
        }

        should("accept a unit that is smaller than the number of digits") {
            Rules(4, 4, listOf(listOf(0, 1))).peers.map { it.toList() } shouldBe listOf(listOf(1), listOf(0), emptyList(), emptyList())
        }

        should("reject a unit with more cells than digits") {
            shouldThrow<IllegalArgumentException> { Rules(4, 16, listOf(listOf(0, 1, 2, 3, 4))) }
        }

        should("reject a cell index outside the board") {
            shouldThrow<IllegalArgumentException> { Rules(4, 16, listOf(listOf(0, 16))) }
            shouldThrow<IllegalArgumentException> { Rules(4, 16, listOf(listOf(-1, 0))) }
        }

        should("reject a repeated cell in a unit") {
            shouldThrow<IllegalArgumentException> { Rules(4, 16, listOf(listOf(0, 1, 0))) }
        }

        should("reject a number of digits that does not fit a bit mask") {
            shouldThrow<IllegalArgumentException> { Rules(32, 4, listOf(FOUR_CELLS)) }
            shouldThrow<IllegalArgumentException> { Rules(0, 4, emptyList()) }
            Rules(31, 4, listOf(FOUR_CELLS)).digits shouldBe 31
        }

        should("reject boxes with more digits than a bit mask holds before it builds them") {
            shouldThrow<IllegalArgumentException> { Rules.boxes(1000, 1000) }
            shouldThrow<IllegalArgumentException> { Rules.boxes(1_073_741_825, 4) }
            shouldThrow<IllegalArgumentException> { Rules.boxes(4, 8) }
        }

        should("reject a board without cells or boxes without rows or columns") {
            shouldThrow<IllegalArgumentException> { Rules(4, 0, emptyList()) }
            shouldThrow<IllegalArgumentException> { Rules.boxes(0, 2) }
            shouldThrow<IllegalArgumentException> { Rules.boxes(-2, -2) }
            shouldThrow<IllegalArgumentException> { Rules.boxes(2, 0) }
        }
    }
}
