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

package de.lemke.sudoku.ui

import android.Manifest.permission.POST_NOTIFICATIONS
import androidx.lifecycle.SavedStateHandle
import de.lemke.commonutils.data.FakeSharedPreferences
import de.lemke.sudoku.data.FakeDailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.IsDailySudokuCompletedUseCase
import de.lemke.sudoku.domain.SetDailyNotificationEnabledUseCase
import de.lemke.sudoku.domain.UpdateDailyReminderUseCase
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
class DailyReminderViewModelTest : ShouldSpec(
    {
        lateinit var settingsScope: CoroutineScope
        lateinit var userSettings: UserSettings
        lateinit var dailyNotifications: FakeDailyNotifications

        beforeEach {
            settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
            userSettings = UserSettings(FakeSharedPreferences(), settingsScope)
            dailyNotifications = FakeDailyNotifications()
        }

        afterEach { settingsScope.cancel() }

        fun updateDailyReminder() =
            UpdateDailyReminderUseCase(
                dailyNotifications,
                userSettings,
                IsDailySudokuCompletedUseCase(FakeSudokusRepository(), UnconfinedTestDispatcher()),
                Clock.systemDefaultZone(),
            )

        fun newViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
            DailyReminderViewModel(
                SetDailyNotificationEnabledUseCase(userSettings, updateDailyReminder()),
                dailyNotifications,
                savedStateHandle,
            )

        should("notificationChoice starts pending") {
            val viewModel = newViewModel()
            viewModel.notificationChoice.value shouldBe NotificationChoice.Pending
        }

        should("onNotificationsDeclined disables notifications and reports Saved") {
            val viewModel = newViewModel()

            viewModel.onNotificationsDeclined()

            viewModel.notificationChoice.value shouldBe NotificationChoice.Saved
            userSettings.dailySudokuNotificationEnabled.shouldBeFalse()
            dailyNotifications.scheduledAt.shouldBeNull()
        }

        should("onNotificationsAccepted enables notifications and reports Saved when permission is granted") {
            dailyNotifications.permissionGranted = true
            val viewModel = newViewModel()

            viewModel.onNotificationsAccepted()

            viewModel.notificationChoice.value shouldBe NotificationChoice.Saved
            userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
            dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(9, 0)
        }

        should("onNotificationsAccepted only reports RequestPermission when permission is not granted") {
            dailyNotifications.permissionGranted = false
            val viewModel = newViewModel()

            viewModel.onNotificationsAccepted()

            viewModel.notificationChoice.value shouldBe NotificationChoice.RequestPermission(POST_NOTIFICATIONS)
            userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
            dailyNotifications.scheduledAt.shouldBeNull()
        }

        should("onNotificationPermissionResult enables notifications and reports Saved when granted") {
            val viewModel = newViewModel()

            viewModel.onNotificationPermissionResult(true)

            viewModel.notificationChoice.value shouldBe NotificationChoice.Saved
            userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
            dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(9, 0)
        }

        should("onNotificationPermissionResult disables notifications and reports Saved when not granted") {
            val viewModel = newViewModel()

            viewModel.onNotificationPermissionResult(false)

            viewModel.notificationChoice.value shouldBe NotificationChoice.Saved
            userSettings.dailySudokuNotificationEnabled.shouldBeFalse()
            dailyNotifications.scheduledAt.shouldBeNull()
        }

        should("handling the current result returns to pending") {
            val viewModel = newViewModel()
            viewModel.onNotificationsDeclined()

            viewModel.onNotificationChoiceHandled(NotificationChoice.Saved)

            viewModel.notificationChoice.value shouldBe NotificationChoice.Pending
        }

        should("handling a requested permission returns to pending, and the permission result then reports Saved") {
            dailyNotifications.permissionGranted = false
            val viewModel = newViewModel()
            viewModel.onNotificationsAccepted()

            viewModel.onNotificationChoiceHandled(NotificationChoice.RequestPermission(POST_NOTIFICATIONS))

            viewModel.notificationChoice.value shouldBe NotificationChoice.Pending
            viewModel.onNotificationPermissionResult(true)
            viewModel.notificationChoice.value shouldBe NotificationChoice.Saved
        }

        should("handling a stale result keeps the current result") {
            dailyNotifications.permissionGranted = false
            val viewModel = newViewModel()
            viewModel.onNotificationsAccepted()

            viewModel.onNotificationChoiceHandled(NotificationChoice.Saved)

            viewModel.notificationChoice.value shouldBe NotificationChoice.RequestPermission(POST_NOTIFICATIONS)
        }
    },
)
