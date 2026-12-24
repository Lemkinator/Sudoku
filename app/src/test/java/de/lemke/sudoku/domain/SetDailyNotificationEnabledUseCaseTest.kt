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

import de.lemke.commonutils.data.FakeSharedPreferences
import de.lemke.sudoku.data.FakeDailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class SetDailyNotificationEnabledUseCaseTest : ShouldSpec(
    {
        lateinit var settingsScope: CoroutineScope
        lateinit var userSettings: UserSettings
        lateinit var dailyNotifications: FakeDailyNotifications
        lateinit var useCase: SetDailyNotificationEnabledUseCase

        beforeEach {
            settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
            userSettings = UserSettings(FakeSharedPreferences(), settingsScope)
            dailyNotifications = FakeDailyNotifications()
            val updateDailyReminder =
                UpdateDailyReminderUseCase(
                    dailyNotifications,
                    userSettings,
                    IsDailySudokuCompletedUseCase(FakeSudokusRepository(), UnconfinedTestDispatcher()),
                    Clock.systemDefaultZone(),
                )
            useCase = SetDailyNotificationEnabledUseCase(userSettings, updateDailyReminder)
        }

        afterEach { settingsScope.cancel() }

        should("writes true to userSettings and enables the daily notification") {
            useCase(true)

            userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
            dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(9, 0)
        }

        should("writes false to userSettings and disables the daily notification") {
            useCase(true)

            useCase(false)

            userSettings.dailySudokuNotificationEnabled.shouldBeFalse()
            dailyNotifications.scheduledAt.shouldBeNull()
        }
    },
)
