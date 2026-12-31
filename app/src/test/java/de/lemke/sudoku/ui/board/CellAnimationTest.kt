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

package de.lemke.sudoku.ui.board

import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe

class CellAnimationTest : ShouldSpec(
    {
        should("start steps of a row wave 40 ms apart on a 9x9 board") { CellAnimation.WAVE.stepMillis(SudokuSize.NINE) shouldBe 40L }

        should("start steps of a board wave 6 ms apart on a 9x9 board") { CellAnimation.BOARD_WAVE.stepMillis(SudokuSize.NINE) shouldBe 6L }

        should("start steps of a board wave 15 ms apart on a 4x4 board") {
            CellAnimation.BOARD_WAVE.stepMillis(SudokuSize.FOUR) shouldBe 15L
        }

        should("start steps of a board wave 3 ms apart on a 16x16 board") {
            CellAnimation.BOARD_WAVE.stepMillis(SudokuSize.SIXTEEN) shouldBe 3L
        }

        should("start every step of a pulse together") { CellAnimation.PULSE.stepMillis(SudokuSize.NINE) shouldBe 0L }

        should("last two legs after the last step starts") {
            CellAnimation.WAVE.totalMillis(steps = 5, size = SudokuSize.NINE) shouldBe 660L
        }

        should("last two legs for a single step") { CellAnimation.PULSE.totalMillis(steps = 1, size = SudokuSize.NINE) shouldBe 1200L }

        should("last two legs for no step") { CellAnimation.PULSE.totalMillis(steps = 0, size = SudokuSize.NINE) shouldBe 1200L }

        should("scale the whole cell only in a pulse") {
            CellAnimation.entries.map { it.scalesCell } shouldBe listOf(false, false, true)
        }

        should("rest before the start, peak after one leg and rest after two") {
            listOf(-5f, 0f, 125f, 250f, 375f, 500f, 600f).map(CellAnimation.WAVE::peakAt) shouldBe
                listOf(0f, 0f, 0.5f, 1f, 0.5f, 0f, 0f)
        }
    },
)
