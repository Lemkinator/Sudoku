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
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.lemke.commonutils.backup.BackupSectionLabel
import de.lemke.commonutils.backup.DirectBackupTransaction
import de.lemke.commonutils.backup.FakeBackupDocuments
import de.lemke.commonutils.backup.core.BackupApp
import de.lemke.commonutils.backup.core.BackupEngine
import de.lemke.commonutils.backup.core.BackupFileExtension
import de.lemke.commonutils.backup.testBackupScreenDeps
import de.lemke.commonutils.freshTestPreferences
import de.lemke.sudoku.R
import de.lemke.sudoku.data.FakeDailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.backup.SudokuBackupSection
import de.lemke.sudoku.data.database.AppDatabase
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.IsDailySudokuCompletedUseCase
import de.lemke.sudoku.domain.SetDailyNotificationEnabledUseCase
import de.lemke.sudoku.domain.UpdateDailyReminderUseCase
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class SettingsViewModelTest {
    private val settingsScope = CoroutineScope(Job() + UnconfinedTestDispatcher())
    private val userSettings = UserSettings(freshTestPreferences(), settingsScope)
    private val dailyNotifications = FakeDailyNotifications()
    private val database =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    private val sectionLabels = setOf(BackupSectionLabel("sudokus", R.string.backup_section_sudokus))
    private val viewModel by lazy { newViewModel() }

    private fun newViewModel(dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher()): SettingsViewModel {
        val updateDailyReminder =
            UpdateDailyReminderUseCase(
                dailyNotifications,
                userSettings,
                IsDailySudokuCompletedUseCase(FakeSudokusRepository(), dispatcher),
                Clock.systemDefaultZone(),
            )
        return SettingsViewModel(
            userSettings,
            dailyNotifications,
            SetDailyNotificationEnabledUseCase(userSettings, updateDailyReminder),
            testBackupScreenDeps(
                BackupEngine(
                    setOf(SudokuBackupSection(database.gameDao(), Clock.systemDefaultZone())),
                    DirectBackupTransaction(),
                    BackupApp("sudoku", 1, BackupFileExtension(".sudokubackup")),
                    { "2026-10-30T12:00:00Z" },
                ),
                dispatcher,
                FakeBackupDocuments(),
                sectionLabels,
            ),
        )
    }

    @After
    fun tearDown() {
        settingsScope.cancel()
        database.close()
    }

    @Test
    fun `dailySudokuNotificationHour reads through to userSettings`() {
        userSettings.dailySudokuNotificationHour = 7
        viewModel.dailySudokuNotificationHour shouldBe 7
    }

    @Test
    fun `dailySudokuNotificationMinute reads through to userSettings`() {
        userSettings.dailySudokuNotificationMinute = 45
        viewModel.dailySudokuNotificationMinute shouldBe 45
    }

    @Test
    fun `isDailyNotificationChecked is false when dailySudokuNotificationEnabled is false although system notifications are on`() {
        userSettings.dailySudokuNotificationEnabled = false
        dailyNotifications.blocked = false
        viewModel.isDailyNotificationChecked.shouldBeFalse()
    }

    @Test
    fun `isDailyNotificationChecked is false when system notifications are disabled`() {
        userSettings.dailySudokuNotificationEnabled = true
        dailyNotifications.blocked = true
        viewModel.isDailyNotificationChecked.shouldBeFalse()
    }

    @Test
    fun `isDailyNotificationChecked is true when enabled, notifications are on, and the channel is not silenced`() {
        userSettings.dailySudokuNotificationEnabled = true
        viewModel.isDailyNotificationChecked.shouldBeTrue()
    }

    @Test
    fun `returns Applied and disables the notification when enabled is false`() {
        dailyNotifications.schedule(Instant.parse("2026-06-20T00:00:00Z"))
        val result = viewModel.onDailyNotificationToggleRequested(false)
        result shouldBe DailyNotificationToggleResult.Applied
        userSettings.dailySudokuNotificationEnabled.shouldBeFalse()
        dailyNotifications.scheduledAt.shouldBeNull()
    }

    @Test
    fun `returns NeedsPermission when enabled is true and permission is not granted`() {
        userSettings.dailySudokuNotificationEnabled = false
        dailyNotifications.permissionGranted = false
        val result = viewModel.onDailyNotificationToggleRequested(true)
        result shouldBe DailyNotificationToggleResult.NeedsPermission(POST_NOTIFICATIONS)
        userSettings.dailySudokuNotificationEnabled.shouldBeFalse()
        dailyNotifications.scheduledAt.shouldBeNull()
    }

    @Test
    fun `returns SystemNotificationsDisabled when permission is granted but system notifications are off`() {
        userSettings.dailySudokuNotificationEnabled = false
        dailyNotifications.blocked = true
        val result = viewModel.onDailyNotificationToggleRequested(true)
        result shouldBe DailyNotificationToggleResult.SystemNotificationsDisabled
        userSettings.dailySudokuNotificationEnabled.shouldBeFalse()
        dailyNotifications.scheduledAt.shouldBeNull()
    }

    @Test
    fun `returns Applied and enables the notification when permission and system notifications allow it`() {
        userSettings.dailySudokuNotificationEnabled = false
        val result = viewModel.onDailyNotificationToggleRequested(true)
        result shouldBe DailyNotificationToggleResult.Applied
        userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
        dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(9, 0)
    }

    @Test
    fun `onNotificationPermissionResult enables the notification when granted`() {
        userSettings.dailySudokuNotificationEnabled = false
        viewModel.onNotificationPermissionResult(true)
        userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
        dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(9, 0)
    }

    @Test
    fun `a denied permission request leaves a switched on reminder on and its alarm armed`() {
        userSettings.dailySudokuNotificationEnabled = true
        dailyNotifications.schedule(Instant.parse("2026-06-20T00:00:00Z"))
        viewModel.onNotificationPermissionResult(false)
        userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
        dailyNotifications.scheduledAt shouldBe Instant.parse("2026-06-20T00:00:00Z")
    }

    @Test
    fun `a denied permission request leaves a switched off reminder off and arms nothing`() {
        userSettings.dailySudokuNotificationEnabled = false
        viewModel.onNotificationPermissionResult(false)
        userSettings.dailySudokuNotificationEnabled.shouldBeFalse()
        dailyNotifications.scheduledAt.shouldBeNull()
    }

    @Test
    fun `onDailyNotificationTimeSelected writes hour and minute to userSettings and enables the notification`() {
        userSettings.dailySudokuNotificationEnabled = false
        viewModel.onDailyNotificationTimeSelected(14, 30)
        userSettings.dailySudokuNotificationHour shouldBe 14
        userSettings.dailySudokuNotificationMinute shouldBe 30
        userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
        dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(14, 30)
    }

    @Test
    fun `onDailyNotificationToggleRequested leaves the alarm alone when the reminder is already on`() {
        userSettings.dailySudokuNotificationEnabled = true
        dailyNotifications.schedule(Instant.parse("2026-06-20T00:00:00Z"))

        val result = viewModel.onDailyNotificationToggleRequested(true)

        result shouldBe DailyNotificationToggleResult.Applied
        dailyNotifications.scheduledAt shouldBe Instant.parse("2026-06-20T00:00:00Z")
    }

    @Test
    fun `onDailyNotificationTimeSelected leaves the alarm alone when the reminder is on at that time`() {
        userSettings.dailySudokuNotificationEnabled = true
        dailyNotifications.schedule(Instant.parse("2026-06-20T00:00:00Z"))

        viewModel.onDailyNotificationTimeSelected(9, 0)

        dailyNotifications.scheduledAt shouldBe Instant.parse("2026-06-20T00:00:00Z")
    }

    @Test
    fun `onDailyNotificationTimeSelected arms a new minute of the same hour`() {
        userSettings.dailySudokuNotificationEnabled = true

        viewModel.onDailyNotificationTimeSelected(9, 5)

        dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(9, 5)
    }

    @Test
    fun `onDailyNotificationTimeSelected turns the reminder on at the unchanged time`() {
        userSettings.dailySudokuNotificationEnabled = false

        viewModel.onDailyNotificationTimeSelected(9, 0)

        userSettings.dailySudokuNotificationEnabled.shouldBeTrue()
        dailyNotifications.scheduledAt?.atZone(ZoneId.systemDefault())?.toLocalTime() shouldBe LocalTime.of(9, 0)
    }
}
