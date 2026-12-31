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
import de.lemke.sudoku.ui.game.BoardInput
import de.lemke.sudoku.ui.game.InputTap
import de.lemke.sudoku.ui.game.Selection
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
class IntroViewModelTest : ShouldSpec(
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
            IntroViewModel(
                SetDailyNotificationEnabledUseCase(userSettings, updateDailyReminder()),
                dailyNotifications,
                savedStateHandle,
            )

        should("openedFromSettings is true when the saved state handle carries true") {
            val viewModel = newViewModel(SavedStateHandle(mapOf(IntroActivity.KEY_OPENED_FROM_SETTINGS to true)))
            viewModel.openedFromSettings.shouldBeTrue()
        }

        should("openedFromSettings is false when the saved state handle carries false") {
            val viewModel = newViewModel(SavedStateHandle(mapOf(IntroActivity.KEY_OPENED_FROM_SETTINGS to false)))
            viewModel.openedFromSettings.shouldBeFalse()
        }

        should("openedFromSettings defaults to false when the key is missing from the saved state handle") {
            val viewModel = newViewModel(SavedStateHandle())
            viewModel.openedFromSettings.shouldBeFalse()
        }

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

        should("state starts at the blocks lesson") {
            newViewModel().state.value shouldBe IntroState()
        }

        should("onNext moves to the next lesson") {
            val viewModel = newViewModel()

            viewModel.onNext()

            viewModel.state.value.step shouldBe IntroStep.SELECTION
        }

        should("onTap applies the tap of the lesson") {
            val viewModel = newViewModel()
            viewModel.onNext()
            viewModel.onNext()

            viewModel.onTap(InputTap.Cell(DEMO_CELL_INDEX_4))

            viewModel.state.value shouldBe IntroState(IntroStep.ENTER_NUMBER, BoardInput(Selection.Cell(DEMO_CELL_INDEX_4)))
        }

        should("onNotesToggled toggles the notes mode in the last lesson only") {
            val viewModel = newViewModel(SavedStateHandle(mapOf("intro_state" to IntroState(IntroStep.NOTES))))

            viewModel.onNotesToggled()

            viewModel.state.value.input.notesMode
                .shouldBeTrue()
        }

        should("onErased removes an entered number") {
            val viewModel = newViewModel(SavedStateHandle(mapOf("intro_state" to IntroState(IntroStep.NOTES, entries = mapOf(4 to 5)))))

            viewModel.onErased(4)

            viewModel.state.value.entries shouldBe emptyMap()
        }

        should("state survives a new view model over the same saved state") {
            val handle = SavedStateHandle()
            newViewModel(handle).also {
                it.onNext()
                it.onNext()
                it.onTap(InputTap.Cell(DEMO_CELL_INDEX_4))
            }

            newViewModel(handle).state.value.step shouldBe IntroStep.ENTER_NUMBER
        }
    },
)
