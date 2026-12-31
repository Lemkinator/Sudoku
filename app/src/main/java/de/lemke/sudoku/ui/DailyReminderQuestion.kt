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

import android.content.DialogInterface.BUTTON_NEGATIVE
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle.State.RESUMED
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lemke.commonutils.ui.utils.SingleLaunchResultLauncher
import de.lemke.commonutils.ui.utils.advanceOnboarding
import de.lemke.commonutils.ui.utils.collectState
import de.lemke.commonutils.ui.utils.registerForSingleLaunchResult
import de.lemke.commonutils.ui.utils.showOnce
import de.lemke.sudoku.R
import de.lemke.sudoku.data.DailyNotifications
import de.lemke.sudoku.domain.SetDailyNotificationEnabledUseCase
import java.io.Serializable
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import de.lemke.commonutils.android.R as commonutilsAndroidR
import dev.oneuiproject.oneui.design.R as designR

private const val NOTIFICATIONS_DIALOG_TAG = "notifications"
private const val KEY_NOTIFICATION_CHOICE = "notification_choice"

/**
 * The answer to the notifications question. [DailyReminderQuestion] acts on a [Result] and then reports it handled.
 * An unhandled [Result] stays in the saved state, so the activity resumes it after process death.
 */
sealed interface NotificationChoice : Serializable {
    sealed interface Result : NotificationChoice

    data object Pending : NotificationChoice

    data class RequestPermission(val permission: String) : Result

    data object Saved : Result
}

@HiltViewModel
class DailyReminderViewModel @Inject constructor(
    private val setDailyNotificationEnabled: SetDailyNotificationEnabledUseCase,
    private val dailyNotifications: DailyNotifications,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val notificationChoice: StateFlow<NotificationChoice>
        field = savedStateHandle.getMutableStateFlow<NotificationChoice>(KEY_NOTIFICATION_CHOICE, NotificationChoice.Pending)

    fun onNotificationsDeclined() = setNotificationsEnabledAndAdvance(false)

    fun onNotificationsAccepted() {
        val permission = dailyNotifications.missingPermission()
        if (permission == null) {
            setNotificationsEnabledAndAdvance(true)
        } else {
            notificationChoice.value = NotificationChoice.RequestPermission(permission)
        }
    }

    fun onNotificationPermissionResult(isGranted: Boolean) = setNotificationsEnabledAndAdvance(isGranted)

    fun onNotificationChoiceHandled(result: NotificationChoice.Result) {
        notificationChoice.compareAndSet(result, NotificationChoice.Pending)
    }

    private fun setNotificationsEnabledAndAdvance(enabled: Boolean) {
        viewModelScope.launch {
            setDailyNotificationEnabled(enabled)
            notificationChoice.value = NotificationChoice.Saved
        }
    }
}

/**
 * Asks whether the daily sudoku may notify, at the end of the first start; the answer advances the onboarding.
 * It registers for the permission result, so the activity creates it in `onCreate`.
 */
class DailyReminderQuestion(
    private val activity: AppCompatActivity,
    private val viewModel: DailyReminderViewModel,
) {
    private val requestPermissionLauncher: SingleLaunchResultLauncher<String> =
        activity.registerForSingleLaunchResult(RequestPermission(), viewModel::onNotificationPermissionResult)

    init {
        activity.collectState(viewModel.notificationChoice, minActiveState = RESUMED) {
            if (it is NotificationChoice.Result) onNotificationChoice(it)
        }
    }

    fun ask() {
        when (val choice = viewModel.notificationChoice.value) {
            is NotificationChoice.Result -> onNotificationChoice(choice)
            NotificationChoice.Pending -> showDialog()
        }
    }

    private fun onNotificationChoice(result: NotificationChoice.Result) {
        val settled =
            when (result) {
                NotificationChoice.Saved -> {
                    activity.advanceOnboarding().isSettled
                }

                is NotificationChoice.RequestPermission -> {
                    requestPermissionLauncher.tryLaunch(result.permission)
                }
            }
        if (settled) viewModel.onNotificationChoiceHandled(result)
    }

    private fun showDialog() {
        val dialog =
            AlertDialog
                .Builder(activity)
                .setTitle(R.string.notifications_title)
                .setMessage(R.string.daily_sudoku_notification_channel_description)
                .setNegativeButton(R.string.decline_notifications) { _, _ -> viewModel.onNotificationsDeclined() }
                .setPositiveButton(commonutilsAndroidR.string.commonutils_ok) { _, _ -> viewModel.onNotificationsAccepted() }
                .setCancelable(false)
                .showOnce(NOTIFICATIONS_DIALOG_TAG) ?: return
        dialog.getButton(BUTTON_NEGATIVE).setTextColor(activity.getColor(designR.color.oui_des_functional_red_color))
    }
}
