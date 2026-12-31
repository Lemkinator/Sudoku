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

package de.lemke.sudoku.domain.model

import de.lemke.sudoku.testSudoku
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate

private fun errorLimits(
    mode: GameMode,
    normalLimit: Int,
): List<Int> =
    listOf(SudokuSize.FOUR, SudokuSize.NINE, SudokuSize.SIXTEEN).map { testSudoku(size = it, mode = mode).info.errorLimit(normalLimit) }

class GameInfoTest : ShouldSpec(
    {
        should("allow five errors in a 16x16 level and three in a smaller one, whatever the setting") {
            errorLimits(GameMode.Level(3), normalLimit = 7) shouldBe listOf(3, 3, 5)
            errorLimits(GameMode.Level(3), normalLimit = 0) shouldBe listOf(3, 3, 5)
        }

        should("allow three errors in a daily game of any size, whatever the setting") {
            errorLimits(GameMode.Daily(LocalDate.of(2026, 3, 14)), normalLimit = 7) shouldBe listOf(3, 3, 3)
            errorLimits(GameMode.Daily(LocalDate.of(2026, 3, 14)), normalLimit = 0) shouldBe listOf(3, 3, 3)
        }

        should("take the error limit of the settings for a normal game, 0 for none") {
            errorLimits(GameMode.Normal, normalLimit = 7) shouldBe listOf(7, 7, 7)
            errorLimits(GameMode.Normal, normalLimit = 0) shouldBe listOf(0, 0, 0)
        }
    },
)
