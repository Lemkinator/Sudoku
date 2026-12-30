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

class SharedPuzzlesTest : ShouldSpec(
    {
        should("derive the seed of a daily from the digits and the day") {
            SharedPuzzles.dailySeed(9, 20_819) shouldBe 72_067_489_642_598_739
            SharedPuzzles.dailySeed(9, -1) shouldBe 72_068_589_154_205_695
        }

        should("derive the seed of a level from the digits and the number") {
            SharedPuzzles.levelSeed(9, 1) shouldBe 144_125_083_680_505_857
            SharedPuzzles.levelSeed(4, 1) shouldBe 144_119_586_122_366_977
            SharedPuzzles.levelSeed(16, 1) shouldBe 144_132_780_261_900_289
        }

        should("give every daily and every level its own seed") {
            val seeds =
                listOf(4, 6, 9, 16).flatMap { digits ->
                    (1..2_000).map { SharedPuzzles.levelSeed(digits, it) } + (-1_000L..40_000L).map { SharedPuzzles.dailySeed(digits, it) }
                }

            seeds.toSet().size shouldBe 172_004
        }

        should("give a day the same level each time") {
            (20_819L..20_832L).map { SharedPuzzles.dailyLevel(9, it) } shouldBe listOf(1, 0, 1, 0, 1, 0, 3, 0, 0, 0, 0, 0, 1, 1)
        }

        should("spread the days over the levels by 30, 40, 20 and 10 percent") {
            (0L until 100_000L).groupingBy { SharedPuzzles.dailyLevel(9, it) }.eachCount() shouldBe
                mapOf(0 to 29_785, 1 to 39_831, 2 to 20_155, 3 to 10_229)
        }
    },
)
