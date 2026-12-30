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
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class GenerateDailySudokuUseCaseTest : ShouldSpec(
    {
        val dispatcher = UnconfinedTestDispatcher()
        val fixedInstant = Instant.parse("2026-02-15T10:00:00Z")
        val clock = Clock.fixed(fixedInstant, ZoneOffset.UTC)
        val useCase = GenerateDailySudokuUseCase(GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator()), clock, dispatcher)

        should("mark the sudoku as daily of the given date, stamp created from the injected clock, and pick the difficulty of the date") {
            val sudoku = useCase(LocalDate.of(2026, 2, 14), SudokuSize.NINE)

            sudoku.info.mode shouldBe GameMode.Daily(LocalDate.of(2026, 2, 14))
            sudoku.info.created shouldBe LocalDateTime.ofInstant(fixedInstant, ZoneOffset.UTC)
            sudoku.info.difficulty shouldBe Difficulty.VERY_EASY
        }

        should("make the same board for a date each time, as a game of its own") {
            val first = useCase(LocalDate.of(2026, 2, 14), SudokuSize.NINE)
            val second = useCase(LocalDate.of(2026, 2, 14), SudokuSize.NINE)

            second.board shouldBe first.board
            second.info.id shouldNotBe first.info.id
        }

        should("store the difficulty of the puzzle and keep the given date") {
            // A daily never wants Expert, so only the puzzle can bring it in.
            val expert = PuzzleGenerator { size, _, mode -> TestPuzzleGenerator().generate(size, Difficulty.EXPERT, mode) }
            val generate = GenerateDailySudokuUseCase(GenerateFieldsUseCase(dispatcher, expert), clock, dispatcher)

            val sudoku = generate(LocalDate.of(2026, 2, 14), SudokuSize.NINE)

            sudoku.info.difficulty shouldBe Difficulty.EXPERT
            sudoku.info.mode shouldBe GameMode.Daily(LocalDate.of(2026, 2, 14))
        }
    },
)
