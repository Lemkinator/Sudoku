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
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

private class Shape(
    val name: String,
    val rules: Rules,
    val seeds: LongRange,
)

private val SHAPES =
    listOf(
        Shape("4x4", Rules.boxes(2, 2), 0L..999L),
        Shape("6x6", Rules.boxes(2, 3), 0L..999L),
        Shape("9x9", Rules.boxes(3, 3), 0L..999L),
        Shape("16x16", Rules.boxes(4, 4), 0L..199L),
    )

private fun create(
    rules: Rules,
    seed: Long,
) = BoardFactory(Limits()).create(rules, SplitMix64(seed)) {}

class BoardFactoryTest : ShouldSpec() {
    init {
        SHAPES.forEach { shape ->
            should("fill every unit of a ${shape.name} board with every digit") {
                val digits = (1..shape.rules.digits).toList()

                shape.seeds.forEach { seed ->
                    val board = create(shape.rules, seed)

                    shape.rules.units.forEach { unit -> withClue("seed $seed") { unit.map { board[it] }.sorted() shouldBe digits } }
                }
            }
        }

        should("reach all 288 boards of 4x4") {
            val rules = Rules.boxes(2, 2)

            (0L..9_999L).map { create(rules, it).toList() }.toSet().size shouldBe 288
        }

        should("give up after 100 starts that spend their limit") {
            var states = 0

            val thrown =
                shouldThrow<IllegalStateException> {
                    BoardFactory(Limits(boardNodes = 1)).create(Rules.boxes(3, 3), SplitMix64(0)) { states++ }
                }

            thrown.message shouldBe "No board within 100 starts"
            states shouldBe 100
        }

        should("give up at the first start for rules that no board fits") {
            val triangle = Rules(2, 3, listOf(listOf(0, 1), listOf(1, 2), listOf(0, 2)))
            var states = 0

            val thrown =
                shouldThrow<IllegalStateException> { BoardFactory(Limits()).create(triangle, SplitMix64(0)) { states++ } }

            thrown.message shouldBe "The rules have no board"
            states shouldBe 3
        }
    }
}
