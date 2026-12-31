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

import de.lemke.sudoku.domain.model.Difficulty.EXPERT
import de.lemke.sudoku.domain.model.Difficulty.HARD
import de.lemke.sudoku.domain.model.Difficulty.MEDIUM
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class GenerateSudokuUseCaseTest : ShouldSpec(
    {
        val dispatcher = UnconfinedTestDispatcher()
        val useCase = GenerateSudokuUseCase(GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator()), Clock.systemUTC(), dispatcher)

        should("pass size/difficulty through to GenerateFieldsUseCase and mark the sudoku as normal mode") {
            val sudoku = useCase(SudokuSize.NINE, HARD)

            sudoku.info.size shouldBe SudokuSize.NINE
            sudoku.info.difficulty shouldBe HARD
            sudoku.info.mode shouldBe GameMode.Normal
            sudoku.board.cells shouldHaveSize 81
            sudoku.board shouldBe EnginePuzzleGenerator { 1L }.generate(SudokuSize.NINE, HARD, GameMode.Normal).board
        }

        should("store the difficulty of the puzzle, not the wanted one") {
            val medium = PuzzleGenerator { size, _, mode -> TestPuzzleGenerator().generate(size, MEDIUM, mode) }
            val wantingExpert = GenerateSudokuUseCase(GenerateFieldsUseCase(dispatcher, medium), Clock.systemUTC(), dispatcher)

            wantingExpert(SudokuSize.NINE, EXPERT).info.difficulty shouldBe MEDIUM
        }
    },
)
