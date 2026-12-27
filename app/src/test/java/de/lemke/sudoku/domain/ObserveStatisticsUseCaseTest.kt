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
import de.lemke.commonutils.data.FakeSharedPreferences
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.WinStreak
import de.lemke.sudoku.testSudoku
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher

private val MORNING = LocalDateTime.of(2026, 12, 1, 8, 0)
private val NOW = Instant.parse("2026-12-26T12:00:00Z")

private fun solved(): Sudoku = testSudoku(created = MORNING, completed = true)

private fun pausedWithTwoErrors(): Sudoku =
    testSudoku(created = MORNING.plusHours(1)).let { it.copy(info = it.info.copy(seconds = 30, errorsMade = 2)) }

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveStatisticsUseCaseTest : ShouldSpec(
    {
        lateinit var repository: FakeSudokusRepository
        lateinit var settingsScope: CoroutineScope
        lateinit var userSettings: UserSettings
        lateinit var observeStatistics: ObserveStatisticsUseCase

        beforeEach {
            repository = FakeSudokusRepository()
            settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
            userSettings = UserSettings(FakeSharedPreferences(), settingsScope)
            val gameTime = GameTime(Clock.fixed(NOW, ZoneOffset.UTC), TimeSource.Monotonic)
            observeStatistics = ObserveStatisticsUseCase(repository, userSettings, gameTime, UnconfinedTestDispatcher())
        }

        afterEach { settingsScope.cancel() }

        should("end the streak once a new error limit makes a paused game lost") {
            repository.store(solved(), pausedWithTwoErrors())

            observeStatistics().test {
                awaitItem().streak shouldBe WinStreak(current = 1, best = 1, recent = listOf(true))

                userSettings.errorLimit = 2

                awaitItem().streak shouldBe WinStreak(current = 0, best = 1, recent = listOf(true, false))
                cancelAndIgnoreRemainingEvents()
            }
        }

        should("take today from the clock and follow the stored games") {
            observeStatistics().test {
                awaitItem().today shouldBe LocalDate.of(2026, 12, 26)

                repository.store(solved())

                awaitItem().wins.part shouldBe 1
                cancelAndIgnoreRemainingEvents()
            }
        }
    },
)
