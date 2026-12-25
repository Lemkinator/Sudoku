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
import de.lemke.sudoku.AdjustableClock
import de.lemke.sudoku.data.FakeDailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.FakeSudokusRepository
import de.lemke.sudoku.domain.ReminderEvent.ALARM
import de.lemke.sudoku.domain.ReminderEvent.APP_START
import de.lemke.sudoku.domain.ReminderEvent.RESTART
import de.lemke.sudoku.domain.ReminderEvent.SETTING_CHANGED
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.testSudoku
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateDailyReminderUseCaseTest : ShouldSpec(
    {
        lateinit var defaultZone: TimeZone
        lateinit var settingsScope: CoroutineScope
        lateinit var userSettings: UserSettings
        lateinit var dailyNotifications: FakeDailyNotifications
        lateinit var sudokusRepository: FakeSudokusRepository
        lateinit var clock: AdjustableClock
        lateinit var updateDailyReminder: UpdateDailyReminderUseCase
        val untouched = Instant.parse("2026-06-20T00:00:00Z")
        val june16 = Instant.parse("2026-06-16T07:00:00Z")
        val june15 = Instant.parse("2026-06-15T07:00:00Z")

        beforeEach {
            defaultZone = TimeZone.getDefault()
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
            val dispatcher = UnconfinedTestDispatcher()
            settingsScope = CoroutineScope(Job() + dispatcher)
            userSettings = UserSettings(FakeSharedPreferences(), settingsScope)
            userSettings.dailySudokuNotificationEnabled = true
            dailyNotifications = FakeDailyNotifications()
            sudokusRepository = FakeSudokusRepository()
            clock = AdjustableClock(june15)
            updateDailyReminder =
                UpdateDailyReminderUseCase(
                    dailyNotifications,
                    userSettings,
                    IsDailySudokuCompletedUseCase(sudokusRepository, dispatcher),
                    clock,
                )
        }

        afterEach {
            settingsScope.cancel()
            TimeZone.setDefault(defaultZone)
        }

        fun now(local: String) = clock.advanceTo(LocalDateTime.parse(local).atZone(ZoneId.systemDefault()).toInstant())

        fun reminderAt(
            hour: Int,
            minute: Int,
        ) {
            userSettings.dailySudokuNotificationHour = hour
            userSettings.dailySudokuNotificationMinute = minute
        }

        fun solved(date: String) = sudokusRepository.store(testSudoku(mode = GameMode.Daily(LocalDate.parse(date)), completed = true))

        listOf(
            "2026-06-15T08:59:30" to Duration.ofSeconds(54_030),
            "2026-06-15T09:00:00" to Duration.ofHours(15),
            "2026-06-15T09:40:00" to Duration.ofHours(14).plusMinutes(20),
            "2026-06-15T14:00:00" to Duration.ofHours(10),
        ).forEach { (time, timeout) ->
            should("arm tomorrow and post until midnight on an alarm at $time") {
                now(time)

                updateDailyReminder(ALARM)

                dailyNotifications.scheduledAt shouldBe june16
                dailyNotifications.posted shouldBe listOf(timeout)
            }
        }

        should("arm today and post on an alarm that the clock makes look early") {
            now("2026-06-15T08:50:00")

            updateDailyReminder(ALARM)

            dailyNotifications.scheduledAt shouldBe june15
            dailyNotifications.posted shouldBe listOf(Duration.ofHours(15).plusMinutes(10))
        }

        should("arm the same time and post again on a second alarm") {
            now("2026-06-15T09:05:00")
            updateDailyReminder(ALARM)
            now("2026-06-15T09:06:00")

            updateDailyReminder(ALARM)

            dailyNotifications.scheduledAt shouldBe june16
            dailyNotifications.posted.size shouldBe 2
        }

        should("arm tomorrow without a post on an alarm when today's sudoku is solved") {
            solved("2026-06-15")
            now("2026-06-15T09:40:00")

            updateDailyReminder(ALARM)

            dailyNotifications.scheduledAt shouldBe june16
            dailyNotifications.posted.shouldBeEmpty()
        }

        should("arm tomorrow before a failing database read reaches the caller") {
            sudokusRepository.beforeIsDailyCompleted = { error("database") }
            now("2026-06-15T09:40:00")

            shouldThrow<IllegalStateException> { updateDailyReminder(ALARM) }.message shouldBe "database"

            dailyNotifications.scheduledAt shouldBe june16
            dailyNotifications.posted.shouldBeEmpty()
        }

        should("arm today without a post on a restart before the reminder time") {
            now("2026-06-15T08:59:30")

            updateDailyReminder(RESTART)

            dailyNotifications.scheduledAt shouldBe june15
            dailyNotifications.posted.shouldBeEmpty()
        }

        listOf("2026-06-15T09:00:00", "2026-06-15T09:40:00", "2026-06-15T18:00:00").forEach { time ->
            should("arm tomorrow and post on a restart at $time") {
                now(time)

                updateDailyReminder(RESTART)

                dailyNotifications.scheduledAt shouldBe june16
                dailyNotifications.posted.size shouldBe 1
            }
        }

        should("arm tomorrow without a post on a restart when today's sudoku is solved") {
            solved("2026-06-15")
            now("2026-06-15T18:00:00")

            updateDailyReminder(RESTART)

            dailyNotifications.scheduledAt shouldBe june16
            dailyNotifications.posted.shouldBeEmpty()
        }

        should("arm today on an app start before the reminder time") {
            now("2026-06-15T08:59:30")

            updateDailyReminder(APP_START)

            dailyNotifications.scheduledAt shouldBe june15
            dailyNotifications.posted.shouldBeEmpty()
        }

        listOf("2026-06-15T09:00:00", "2026-06-15T09:59:59").forEach { time ->
            should("leave the alarm alone on an app start at $time") {
                dailyNotifications.schedule(untouched)
                now(time)

                updateDailyReminder(APP_START)

                dailyNotifications.scheduledAt shouldBe untouched
                dailyNotifications.posted.shouldBeEmpty()
            }
        }

        should("arm tomorrow without a post on an app start an hour after the reminder time") {
            now("2026-06-15T10:00:00")

            updateDailyReminder(APP_START)

            dailyNotifications.scheduledAt shouldBe june16
            dailyNotifications.posted.shouldBeEmpty()
        }

        listOf(
            "2026-06-15T08:59:30" to june15,
            "2026-06-15T09:00:00" to june16,
            "2026-06-15T18:00:00" to june16,
        ).forEach { (time, alarm) ->
            should("arm the next reminder without a post on a settings change at $time") {
                now(time)

                updateDailyReminder(SETTING_CHANGED)

                dailyNotifications.scheduledAt shouldBe alarm
                dailyNotifications.posted.shouldBeEmpty()
            }
        }

        ReminderEvent.entries.forEach { event ->
            should("cancel the alarm and post nothing on $event while the reminder is off") {
                userSettings.dailySudokuNotificationEnabled = false
                dailyNotifications.schedule(untouched)
                now("2026-06-15T09:40:00")

                updateDailyReminder(event)

                dailyNotifications.scheduledAt.shouldBeNull()
                dailyNotifications.posted.shouldBeEmpty()
            }
        }

        should("use the time of a new zone east of the old one") {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            clock.advanceTo(Instant.parse("2026-06-15T02:00:00Z"))

            updateDailyReminder(RESTART)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-06-16T00:00:00Z")
            dailyNotifications.posted shouldBe listOf(Duration.ofHours(13))
        }

        should("use the time of a new zone west of the old one") {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            clock.advanceTo(Instant.parse("2026-06-15T08:00:00Z"))

            updateDailyReminder(RESTART)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-06-15T13:00:00Z")
            dailyNotifications.posted.shouldBeEmpty()
        }

        should("count a late alarm after midnight for the new day") {
            reminderAt(23, 30)
            solved("2026-06-15")
            now("2026-06-16T00:10:00")

            updateDailyReminder(ALARM)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-06-16T21:30:00Z")
            dailyNotifications.posted shouldBe listOf(Duration.ofHours(23).plusMinutes(50))
        }

        should("leave the alarm alone on an app start within the hour that began yesterday") {
            reminderAt(23, 30)
            dailyNotifications.schedule(untouched)
            now("2026-06-16T00:10:00")

            updateDailyReminder(APP_START)

            dailyNotifications.scheduledAt shouldBe untouched
            dailyNotifications.posted.shouldBeEmpty()
        }

        should("end the post of a spring day at its midnight") {
            reminderAt(1, 0)
            now("2026-03-29T01:30:00")

            updateDailyReminder(ALARM)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-03-29T23:00:00Z")
            dailyNotifications.posted shouldBe listOf(Duration.ofHours(21).plusMinutes(30))
        }

        should("arm 23 hours later across the spring change") {
            now("2026-03-28T09:00:00")

            updateDailyReminder(SETTING_CHANGED)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-03-29T07:00:00Z")
        }

        should("arm 25 hours later across the autumn change") {
            now("2026-10-24T09:00:00")

            updateDailyReminder(SETTING_CHANGED)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-10-25T08:00:00Z")
        }

        should("move a time in the spring gap forward by the gap") {
            reminderAt(2, 30)
            now("2026-03-29T01:00:00")

            updateDailyReminder(SETTING_CHANGED)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-03-29T01:30:00Z")
        }

        should("leave the alarm alone on an app start within the hour after a moved time") {
            reminderAt(2, 30)
            dailyNotifications.schedule(untouched)
            clock.advanceTo(Instant.parse("2026-03-29T02:00:00Z"))

            updateDailyReminder(APP_START)

            dailyNotifications.scheduledAt shouldBe untouched
        }

        should("skip the second time of a time that exists twice") {
            reminderAt(2, 30)
            clock.advanceTo(Instant.parse("2026-10-25T01:15:00Z"))

            updateDailyReminder(SETTING_CHANGED)

            dailyNotifications.scheduledAt shouldBe Instant.parse("2026-10-26T01:30:00Z")
        }
    },
)
