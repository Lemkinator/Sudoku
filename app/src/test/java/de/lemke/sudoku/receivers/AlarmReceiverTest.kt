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

package de.lemke.sudoku.receivers

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.InstallIn
import dagger.hilt.android.EarlyEntryPoint
import dagger.hilt.android.EarlyEntryPoints
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.components.SingletonComponent
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.data.DailyNotifications
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.data.database.SudokusRepository
import de.lemke.sudoku.domain.SaveSudokuUseCase
import de.lemke.sudoku.domain.model.Difficulty
import de.lemke.sudoku.domain.model.GameMode
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@EarlyEntryPoint
@InstallIn(SingletonComponent::class)
interface AlarmReceiverTestEntryPoint {
    fun userSettings(): UserSettings

    fun saveSudoku(): SaveSudokuUseCase

    fun dailyNotifications(): DailyNotifications

    fun sudokusRepository(): SudokusRepository
}

/**
 * No HiltAndroidRule: the receiver must work before any test component exists. The early component it reads ignores
 * @BindValue and @UninstallModules, so the tests seed through that graph and await the receiver's goAsync result.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class AlarmReceiverTest {
    @get:Rule
    val closeTestResources = HiltTestRule.closeResourcesRule()

    private val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
    private val graph = EarlyEntryPoints.get(context, AlarmReceiverTestEntryPoint::class.java)
    private val notificationManager = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val alarmManager = shadowOf(context.getSystemService(AlarmManager::class.java))

    private val defaultTimeZone = TimeZone.getDefault()

    @Before
    fun setup() {
        shadowOf(context).grantPermissions(POST_NOTIFICATIONS)
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(defaultTimeZone)
    }

    @Suppress("ExplicitCollectionElementAccessMethod")
    private fun broadcast(action: String) {
        context.sendBroadcast(Intent(context, AlarmReceiver::class.java).setAction(action))
        idleMainLooper()
        val receiver =
            shadowOf(context)
                .registeredReceivers
                .map { it.broadcastReceiver }
                .filterIsInstance<AlarmReceiver>()
                .single()
        val pendingResult = shadowOf(receiver).originalPendingResult
        shadowOf(pendingResult).future.get(10, TimeUnit.SECONDS) shouldBeSameInstanceAs pendingResult
    }

    private fun scheduledHourAndMinute(): Pair<Int, Int> {
        val alarm = alarmManager.peekNextScheduledAlarm().shouldNotBeNull()
        alarm.getType() shouldBe AlarmManager.RTC_WAKEUP
        val trigger = Calendar.getInstance().apply { timeInMillis = alarm.triggerAtMs }
        return trigger.get(Calendar.HOUR_OF_DAY) to trigger.get(Calendar.MINUTE)
    }

    private fun enableReminderAtMidnight() {
        graph.userSettings().dailySudokuNotificationEnabled = true
        graph.userSettings().dailySudokuNotificationHour = 0
        graph.userSettings().dailySudokuNotificationMinute = 0
    }

    private fun solveToday() {
        val today =
            testSudoku(
                size = SudokuSize.FOUR,
                mode = GameMode.Daily(LocalDate.now()),
                difficulty = Difficulty.VERY_EASY,
                completed = true,
            )
        runBlocking { graph.saveSudoku()(today) }
    }

    /** Puts the local time between 12:00 and 13:00, whenever the test runs, so a reminder at 18:00 is still ahead. */
    private fun enableReminderAheadAtSix() {
        val offset = ZoneOffset.ofHours(12 - Instant.now().atZone(ZoneOffset.UTC).hour)
        TimeZone.setDefault(TimeZone.getTimeZone(offset))
        graph.userSettings().dailySudokuNotificationEnabled = true
        graph.userSettings().dailySudokuNotificationHour = 18
        graph.userSettings().dailySudokuNotificationMinute = 0
    }

    private fun assertOnlyArmsAheadOfTheReminder(action: String) {
        enableReminderAheadAtSix()

        broadcast(action)

        notificationManager.allNotifications.shouldBeEmpty()
        scheduledHourAndMinute() shouldBe (18 to 0)
    }

    @Test
    fun `onReceive on the alarm sends the daily notification when today's sudoku is not completed`() {
        enableReminderAtMidnight()

        broadcast("de.lemke.sudoku.TEST_ALARM")

        val notifications = notificationManager.allNotifications
        notifications shouldHaveSize 1
        val notification = notifications.single()
        notification.channelId shouldBe "Daily_Sudoku_Notification_Channel"
        notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString() shouldBe "Daily Sudoku"
        notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() shouldBe "Hey, it is time for your daily Sudoku!"
        scheduledHourAndMinute() shouldBe (0 to 0)
        runBlocking { graph.sudokusRepository().observeAllSummaries().first() }.shouldBeEmpty()
    }

    @Test
    fun `onReceive on the alarm sends the notification although the reminder time is still ahead`() {
        enableReminderAheadAtSix()

        broadcast("de.lemke.sudoku.TEST_ALARM")

        notificationManager.allNotifications shouldHaveSize 1
        scheduledHourAndMinute() shouldBe (18 to 0)
    }

    @Test
    fun `onReceive on a system event sends the missed notification and arms the alarm`() {
        enableReminderAtMidnight()

        listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED).forEach { action ->
            context.getSystemService(NotificationManager::class.java).cancel(5)
            graph.dailyNotifications().cancel()

            broadcast(action)

            notificationManager.allNotifications shouldHaveSize 1
            scheduledHourAndMinute() shouldBe (0 to 0)
        }
    }

    @Test
    fun `onReceive after a boot arms the alarm and waits for a reminder time still ahead`() =
        assertOnlyArmsAheadOfTheReminder(Intent.ACTION_BOOT_COMPLETED)

    @Test
    fun `onReceive after an update arms the alarm and waits for a reminder time still ahead`() =
        assertOnlyArmsAheadOfTheReminder(Intent.ACTION_MY_PACKAGE_REPLACED)

    @Test
    fun `onReceive after a time zone change arms the alarm and waits for a reminder time still ahead`() =
        assertOnlyArmsAheadOfTheReminder(Intent.ACTION_TIMEZONE_CHANGED)

    @Test
    fun `onReceive does not send a notification and cancels the alarm when disabled`() {
        graph.dailyNotifications().schedule(Instant.parse("2026-06-20T00:00:00Z"))
        alarmManager.peekNextScheduledAlarm().shouldNotBeNull()
        graph.userSettings().dailySudokuNotificationEnabled = false

        broadcast("de.lemke.sudoku.TEST_ALARM")

        notificationManager.allNotifications.shouldBeEmpty()
        alarmManager.peekNextScheduledAlarm().shouldBeNull()
    }

    @Test
    fun `onReceive does not send a notification when today's daily sudoku is already completed`() {
        enableReminderAtMidnight()
        solveToday()

        listOf("de.lemke.sudoku.TEST_ALARM", Intent.ACTION_BOOT_COMPLETED).forEach { broadcast(it) }

        notificationManager.allNotifications.shouldBeEmpty()
        scheduledHourAndMinute() shouldBe (0 to 0)
    }

    @Test
    fun `the manifest receiver listens for a time zone change`() {
        val receivers =
            context.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_TIMEZONE_CHANGED).setPackage(context.packageName), 0)

        receivers.map { it.activityInfo.name } shouldBe listOf("de.lemke.sudoku.receivers.AlarmReceiver")
    }
}
