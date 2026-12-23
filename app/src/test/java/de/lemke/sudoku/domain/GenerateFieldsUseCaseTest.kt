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
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class GenerateFieldsUseCaseTest : ShouldSpec(
    {
        val useCase = GenerateFieldsUseCase(UnconfinedTestDispatcher(), TestPuzzleGenerator())

        listOf(
            Triple(SudokuSize.FOUR, 16, (1..4).toSet()),
            Triple(SudokuSize.NINE, 81, (1..9).toSet()),
            Triple(SudokuSize.SIXTEEN, 256, (1..16).toSet()),
        ).forEach { (size, fieldCount, digits) ->
            should("generate a $size grid with its field count and digits") {
                val board = useCase(size, Difficulty.MEDIUM)
                board.size shouldBe size
                board.cells shouldHaveSize fieldCount
                board.cells.map { it.solution }.toSet() shouldBe digits
            }
        }

        should("generate the puzzle of the requested difficulty") {
            val board = useCase(SudokuSize.NINE, Difficulty.HARD)
            board.cells.count { it.value == null } shouldBe 51
        }

        should("pass an IllegalStateException of the generator on to the caller") {
            val failing = GenerateFieldsUseCase(UnconfinedTestDispatcher(), PuzzleGenerator { _, _ -> error("no board") })
            shouldThrow<IllegalStateException> { failing(SudokuSize.NINE, Difficulty.EASY) }.message shouldBe "no board"
        }
    },
)
