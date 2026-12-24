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

private val FIRST_VALUES =
    mapOf(
        0L to listOf(0xe220a8397b1dcdafuL, 0x6e789e6aa1b965f4uL, 0x06c45d188009454fuL),
        1L to listOf(0x910a2dec89025cc1uL, 0xbeeb8da1658eec67uL, 0xf893a2eefb32555euL),
        1_234_567L to listOf(0x599ed017fb08fc85uL, 0x2c73f08458540fa5uL, 0x883ebce5a3f27c77uL),
    )

class SplitMix64Test : ShouldSpec() {
    init {
        FIRST_VALUES.forEach { (seed, values) ->
            should("give the known first values for seed $seed") {
                val random = SplitMix64(seed)

                List(values.size) { random.next().toULong() } shouldBe values
            }
        }

        should("stay below the bound and reach every number there") {
            val random = SplitMix64(0)

            List(10_000) { random.below(16) }.toSet() shouldBe (0..15).toSet()
        }

        should("keep the elements when it shuffles them") {
            val values = IntArray(81) { it }

            SplitMix64(1).shuffle(values)

            (values.toList() == List(81) { it }) shouldBe false
            values.sorted() shouldBe List(81) { it }
        }
    }
}
