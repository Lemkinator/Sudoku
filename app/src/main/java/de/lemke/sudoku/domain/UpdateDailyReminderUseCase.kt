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

import de.lemke.sudoku.data.DailyNotifications
import de.lemke.sudoku.data.UserSettings
import java.time.Clock
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

enum class ReminderEvent { ALARM, RESTART, APP_START, SETTING_CHANGED }

/** Arms the daily reminder and posts it, depending on what happened. The alarm is armed first, so a failing post keeps the chain. */
class UpdateDailyReminderUseCase @Inject constructor(
    private val dailyNotifications: DailyNotifications,
    private val userSettings: UserSettings,
    private val isDailySudokuCompleted: IsDailySudokuCompletedUseCase,
    private val clock: Clock,
) {
    suspend operator fun invoke(event: ReminderEvent) {
        if (!userSettings.dailySudokuNotificationEnabled) return dailyNotifications.cancel()
        val now = clock.instant().atZone(ZoneId.systemDefault())
        val next = nextAfter(now)
        when (event) {
            ReminderEvent.ALARM -> {
                schedule(nextAfter(now.plusMinutes(1)))
                postUnlessSolved(now)
            }

            ReminderEvent.RESTART -> {
                schedule(next)
                if (next.toLocalDate() != now.toLocalDate()) postUnlessSolved(now)
            }

            ReminderEvent.APP_START -> {
                if (nextAfter(now.minusHours(1)) == next) schedule(next)
            }

            ReminderEvent.SETTING_CHANGED -> {
                schedule(next)
            }
        }
    }

    /** The first reminder strictly after [moment], in the zone of [moment]. */
    private fun nextAfter(moment: ZonedDateTime): ZonedDateTime {
        val time = LocalTime.of(userSettings.dailySudokuNotificationHour, userSettings.dailySudokuNotificationMinute)
        val today = ZonedDateTime.of(moment.toLocalDate(), time, moment.zone)
        return if (today.isAfter(moment)) today else ZonedDateTime.of(moment.toLocalDate().plusDays(1), time, moment.zone)
    }

    private fun schedule(at: ZonedDateTime) = dailyNotifications.schedule(at.toInstant())

    private suspend fun postUnlessSolved(now: ZonedDateTime) {
        val today = now.toLocalDate()
        if (isDailySudokuCompleted(today)) return
        dailyNotifications.post(Duration.between(now, today.plusDays(1).atStartOfDay(now.zone)))
    }
}
