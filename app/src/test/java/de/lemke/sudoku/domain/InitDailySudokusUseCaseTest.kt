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

import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class InitDailySudokusUseCaseTest : ShouldSpec(
    {
        lateinit var sudokusRepository: FakeSudokusRepository
        lateinit var useCase: InitDailySudokusUseCase
        lateinit var queueSudokuSave: QueueSudokuSaveUseCase
        lateinit var saveScope: CoroutineScope
        val date = LocalDate.of(2026, 1, 1)

        fun dailySudoku(on: LocalDate) =
            testSudoku(size = SudokuSize.NINE, difficulty = Difficulty.EASY, mode = GameMode.Daily(on), created = on.atStartOfDay())

        beforeEach {
            val dispatcher = UnconfinedTestDispatcher()
            val clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC)
            sudokusRepository = FakeSudokusRepository()
            saveScope = CoroutineScope(SupervisorJob())
            queueSudokuSave = QueueSudokuSaveUseCase(sudokusRepository, saveScope, dispatcher)
            useCase =
                InitDailySudokusUseCase(
                    sudokusRepository,
                    queueSudokuSave,
                    GenerateDailySudokuUseCase(GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator()), clock, dispatcher),
                    clock,
                    dispatcher,
                )
        }

        afterEach { saveScope.cancel() }

        should("generates for the looked-up date when midnight passes before the generation") {
            val instants = ArrayDeque(listOf(Instant.parse("2026-01-01T23:59:59.999Z"), Instant.parse("2026-01-02T00:00:00Z")))
            val midnight =
                object : Clock() {
                    override fun getZone() = ZoneOffset.UTC

                    override fun withZone(zone: ZoneId) = this

                    override fun instant() = if (instants.size > 1) instants.removeFirst() else instants.first()
                }
            val dispatcher = UnconfinedTestDispatcher()
            val generate = GenerateDailySudokuUseCase(GenerateFieldsUseCase(dispatcher, TestPuzzleGenerator()), midnight, dispatcher)

            InitDailySudokusUseCase(sudokusRepository, queueSudokuSave, generate, midnight, dispatcher)()

            sudokusRepository.saves.map { it.info.mode } shouldBe listOf(GameMode.Daily(date))
        }

        should("generates and saves a new daily sudoku when none exists for the date") {
            useCase(date)

            sudokusRepository.saves.map { it.info.mode to it.info.created } shouldBe
                listOf(GameMode.Daily(LocalDate.of(2026, 1, 1)) to LocalDateTime.of(2026, 1, 1, 10, 0))
        }

        should("uses the clock's date when called without a date") {
            sudokusRepository.store(dailySudoku(LocalDate.of(2026, 1, 1)))

            useCase()

            sudokusRepository.saves.shouldBeEmpty()
        }

        should("generates for the clock's date when the existing daily sudoku is of another date") {
            sudokusRepository.store(dailySudoku(LocalDate.of(2025, 12, 31)))

            useCase()

            sudokusRepository.saves.map { it.info.created } shouldBe listOf(LocalDateTime.of(2026, 1, 1, 10, 0))
        }

        should("does nothing when a daily sudoku already exists for the date") {
            sudokusRepository.store(dailySudoku(date))

            useCase(date)

            sudokusRepository.saves.shouldBeEmpty()
        }

        should("returns the id of the stored daily sudoku") {
            val stored = dailySudoku(date)
            sudokusRepository.store(stored)

            useCase(date) shouldBe stored.info.id
            sudokusRepository.saves.shouldBeEmpty()
        }

        should("returns the id of the new daily sudoku") {
            val id = useCase(date)

            sudokusRepository.saves.map { it.info.id } shouldBe listOf(id)
        }

        should("saves one daily sudoku for two calls at once") {
            val saveGate = CompletableDeferred<Unit>()
            sudokusRepository.beforeSave = { saveGate.await() }
            val first = async(UnconfinedTestDispatcher()) { useCase(date) }
            val second = async(UnconfinedTestDispatcher()) { useCase(date) }

            saveGate.complete(Unit)

            first.await() shouldBe second.await()
            sudokusRepository.saves.size shouldBe 1
        }

        should("ends after a queued save of today's game") {
            val stored = dailySudoku(date)
            sudokusRepository.store(stored)
            val saveGate = CompletableDeferred<Unit>()
            sudokusRepository.beforeSave = { saveGate.await() }
            queueSudokuSave(stored)
            val call = async(UnconfinedTestDispatcher()) { useCase(date) }

            call.isCompleted.shouldBeFalse()
            saveGate.complete(Unit)

            call.await() shouldBe stored.info.id
            sudokusRepository.saves shouldBe listOf(stored)
        }
    },
)
