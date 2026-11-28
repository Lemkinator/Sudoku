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

import app.cash.turbine.test
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.testSudoku
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveDailySudokuCompletedUseCaseTest : ShouldSpec(
    {
        val date = LocalDate.of(2026, 1, 1)
        lateinit var sudokusRepository: FakeSudokusRepository
        lateinit var useCase: ObserveDailySudokuCompletedUseCase

        fun daily(
            day: LocalDate,
            completed: Boolean,
        ) = testSudoku(mode = GameMode.Daily(day), created = day.atStartOfDay(), completed = completed)

        beforeEach {
            sudokusRepository = FakeSudokusRepository()
            useCase = ObserveDailySudokuCompletedUseCase(sudokusRepository, UnconfinedTestDispatcher())
        }

        should("emits false while no daily sudoku exists, then true once the given day is completed") {
            useCase(date).test {
                awaitItem() shouldBe false
                sudokusRepository.saveSudoku(daily(date, completed = true))
                awaitItem() shouldBe true
            }
        }

        should("emits false for a completed daily sudoku of another day") {
            sudokusRepository.saveSudoku(daily(date.minusDays(1), completed = true))

            useCase(date).test { awaitItem() shouldBe false }
        }

        should("emits nothing when a write leaves the completion unchanged") {
            useCase(date).test {
                awaitItem() shouldBe false
                sudokusRepository.saveSudoku(daily(date, completed = false))
                expectNoEvents()
            }
        }

        should("answers for the day it is given") {
            sudokusRepository.saveSudoku(daily(date, completed = true))

            useCase(date).test { awaitItem() shouldBe true }
            useCase(date.plusDays(1)).test { awaitItem() shouldBe false }
        }
    },
)
