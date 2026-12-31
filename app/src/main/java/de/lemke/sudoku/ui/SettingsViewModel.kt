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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.commonutils.backup.BackupScreenDeps
import de.lemke.sudoku.data.DailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.SetDailyNotificationEnabledUseCase
import javax.inject.Inject
import kotlinx.coroutines.launch

sealed interface DailyNotificationToggleResult {
    data object Applied : DailyNotificationToggleResult

    data class NeedsPermission(val permission: String) : DailyNotificationToggleResult

    data object SystemNotificationsDisabled : DailyNotificationToggleResult
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userSettings: UserSettings,
    private val dailyNotifications: DailyNotifications,
    private val setDailyNotificationEnabled: SetDailyNotificationEnabledUseCase,
    backupScreen: BackupScreenDeps,
) : ViewModel() {
    val sectionLabels = backupScreen.sectionLabels
    val backup = backupScreen.stateHolder(viewModelScope)

    val dailySudokuNotificationHour: Int get() = userSettings.dailySudokuNotificationHour
    val dailySudokuNotificationMinute: Int get() = userSettings.dailySudokuNotificationMinute

    val isDailyNotificationChecked: Boolean
        get() = userSettings.dailySudokuNotificationEnabled && !dailyNotifications.isBlocked()

    fun onDailyNotificationToggleRequested(enabled: Boolean): DailyNotificationToggleResult {
        val missingPermission = dailyNotifications.missingPermission()
        return when {
            !enabled -> {
                setDailySudokuNotification(false)
                DailyNotificationToggleResult.Applied
            }

            missingPermission != null -> {
                DailyNotificationToggleResult.NeedsPermission(missingPermission)
            }

            dailyNotifications.isBlocked() -> {
                DailyNotificationToggleResult.SystemNotificationsDisabled
            }

            userSettings.dailySudokuNotificationEnabled -> {
                DailyNotificationToggleResult.Applied
            }

            else -> {
                setDailySudokuNotification(true)
                DailyNotificationToggleResult.Applied
            }
        }
    }

    fun onNotificationPermissionResult(isGranted: Boolean) {
        if (isGranted) setDailySudokuNotification(true)
    }

    fun onDailyNotificationTimeSelected(
        hourOfDay: Int,
        minute: Int,
    ) {
        val unchanged =
            userSettings.dailySudokuNotificationEnabled &&
                userSettings.dailySudokuNotificationHour == hourOfDay &&
                userSettings.dailySudokuNotificationMinute == minute
        if (unchanged) return
        userSettings.dailySudokuNotificationHour = hourOfDay
        userSettings.dailySudokuNotificationMinute = minute
        setDailySudokuNotification(true)
    }

    private fun setDailySudokuNotification(enabled: Boolean) {
        viewModelScope.launch { setDailyNotificationEnabled(enabled) }
    }
}
