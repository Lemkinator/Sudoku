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
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class GenerateFieldsUseCaseTest : ShouldSpec(
    {
        val useCase = GenerateFieldsUseCase(UnconfinedTestDispatcher(), TestPuzzleGenerator())

        listOf(
            SudokuSize.FOUR to 16,
            SudokuSize.NINE to 81,
            SudokuSize.SIXTEEN to 256,
        ).forEach { (size, fieldCount) ->
            should("generate a $size grid with its field count") {
                val board = useCase(size, Difficulty.MEDIUM, GameMode.Normal).board
                board.size shouldBe size
                board.cells shouldHaveSize fieldCount
            }
        }

        should("generate the puzzle of the requested difficulty") {
            val board = useCase(SudokuSize.NINE, Difficulty.HARD, GameMode.Normal).board
            board.cells.count { it.value == null } shouldBe 51
            board shouldBe EnginePuzzleGenerator { 1L }.generate(SudokuSize.NINE, Difficulty.HARD, GameMode.Normal).board
        }

        should("run the generator on the passed dispatcher") {
            coroutineScope {
                val dispatcher = StandardTestDispatcher()
                var calls = 0
                val dispatched =
                    GenerateFieldsUseCase(dispatcher) { size, difficulty, mode ->
                        calls++
                        TestPuzzleGenerator().generate(size, difficulty, mode)
                    }
                val board = async(start = CoroutineStart.UNDISPATCHED) { dispatched(SudokuSize.FOUR, Difficulty.EASY, GameMode.Normal) }

                calls shouldBe 0
                dispatcher.scheduler.advanceUntilIdle()

                calls shouldBe 1
                board.await().board.size shouldBe SudokuSize.FOUR
            }
        }

        should("pass an IllegalStateException of the generator on to the caller") {
            val failing = GenerateFieldsUseCase(UnconfinedTestDispatcher(), PuzzleGenerator { _, _, _ -> error("no board") })
            shouldThrow<IllegalStateException> { failing(SudokuSize.NINE, Difficulty.EASY, GameMode.Normal) }.message shouldBe "no board"
        }
    },
)
