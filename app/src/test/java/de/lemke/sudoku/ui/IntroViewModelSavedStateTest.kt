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
import android.app.Application
import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import de.lemke.commonutils.data.FakeSharedPreferences
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.data.FakeDailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.IsDailySudokuCompletedUseCase
import de.lemke.sudoku.domain.SetDailyNotificationEnabledUseCase
import de.lemke.sudoku.domain.UpdateDailyReminderUseCase
import de.lemke.sudoku.ui.game.BoardInput
import de.lemke.sudoku.ui.game.Selection
import io.kotest.matchers.shouldBe
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class IntroViewModelSavedStateTest {
    private val dailyNotifications = FakeDailyNotifications()
    private val settingsScope = CoroutineScope(Job() + Dispatchers.Main)
    private val userSettings = UserSettings(FakeSharedPreferences(), settingsScope)

    private fun updateDailyReminder() =
        UpdateDailyReminderUseCase(
            dailyNotifications,
            userSettings,
            IsDailySudokuCompletedUseCase(FakeSudokusRepository(), UnconfinedTestDispatcher()),
            Clock.systemDefaultZone(),
        )

    private fun viewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        IntroViewModel(
            SetDailyNotificationEnabledUseCase(userSettings, updateDailyReminder()),
            dailyNotifications,
            savedStateHandle,
        )

    /** The saved state of [savedStateHandle] after a round trip through a parcel, as the system restores it after process death. */
    private fun restoredHandle(savedStateHandle: SavedStateHandle): SavedStateHandle {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(savedStateHandle.savedStateProvider().saveState())
            parcel.setDataPosition(0)
            val savedState: Bundle = requireNotNull(parcel.readBundle(IntroViewModel::class.java.classLoader))
            return SavedStateHandle.createHandle(savedState, null)
        } finally {
            parcel.recycle()
        }
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
    }

    @Test
    fun `an unhandled saved choice resumes after process death`() {
        val savedStateHandle = SavedStateHandle()
        viewModel(savedStateHandle).onNotificationsDeclined()
        idleMainLooper()

        viewModel(restoredHandle(savedStateHandle)).notificationChoice.value shouldBe NotificationChoice.Saved
    }

    @Test
    fun `an unhandled permission request resumes after process death`() {
        dailyNotifications.permissionGranted = false
        val savedStateHandle = SavedStateHandle()
        viewModel(savedStateHandle).onNotificationsAccepted()

        val restored = viewModel(restoredHandle(savedStateHandle))

        restored.notificationChoice.value shouldBe NotificationChoice.RequestPermission(POST_NOTIFICATIONS)
    }

    @Test
    fun `a handled choice restores as pending after process death`() {
        val savedStateHandle = SavedStateHandle()
        val viewModel = viewModel(savedStateHandle)
        viewModel.onNotificationsDeclined()
        idleMainLooper()
        viewModel.onNotificationChoiceHandled(NotificationChoice.Saved)

        viewModel(restoredHandle(savedStateHandle)).notificationChoice.value shouldBe NotificationChoice.Pending
    }

    @Test
    fun `every selection and the entered numbers of the lesson state survive a parcel`() {
        listOf(Selection.Cell(4), Selection.Digit(2), Selection.Delete, Selection.Hint).forEach { selection ->
            val state = IntroState(IntroStep.TOOLS, BoardInput(selection, notesMode = true), mapOf(4 to 5, 24 to 3))
            val savedStateHandle = SavedStateHandle().also { it["state"] = state }

            restoredHandle(savedStateHandle).get<IntroState>("state") shouldBe state
        }
    }
}
