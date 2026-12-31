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

package de.lemke.sudoku.data

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.time.Duration
import java.time.Instant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DefaultDailyNotificationsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val contentIntent = PendingIntent.getActivity(context, 0, Intent("test.TODAYS_DAILY"), PendingIntent.FLAG_IMMUTABLE)
    private val dailyNotifications = DefaultDailyNotifications(context) { contentIntent }
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val channelId get() = context.getString(R.string.daily_sudoku_notification_channel_id)
    private val notificationId = 5

    @Test
    fun `post posts a notification when permission is granted`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        dailyNotifications.post(Duration.ofHours(15))

        shadowOf(notificationManager).getNotification(notificationId).shouldNotBeNull()
        notificationManager.getNotificationChannel(channelId).shouldNotBeNull()
    }

    @Test
    fun `post creates the channel but skips the notification when permission is denied`() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        dailyNotifications.post(Duration.ofHours(15))

        shadowOf(notificationManager).getNotification(notificationId).shouldBeNull()
        notificationManager.getNotificationChannel(channelId).shouldNotBeNull()
    }

    @Test
    fun `a tap on the notification sends the content intent and removes it`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        dailyNotifications.post(Duration.ofHours(15))

        val notification = shadowOf(notificationManager).getNotification(notificationId)
        notification.contentIntent shouldBeSameInstanceAs contentIntent
        notification.flags and Notification.FLAG_AUTO_CANCEL shouldBe Notification.FLAG_AUTO_CANCEL
    }

    @Test
    fun `post lets the system remove the notification after the timeout`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        dailyNotifications.post(Duration.ofMinutes(860))

        shadowOf(notificationManager).getNotification(notificationId).timeoutAfter shouldBe 51_600_000L
    }

    @Test
    fun `schedule sets one wakeup alarm at the given time that passes Doze`() {
        dailyNotifications.schedule(Instant.parse("2026-06-15T07:00:00Z"))
        dailyNotifications.schedule(Instant.parse("2026-06-16T07:00:00Z"))

        val scheduled = shadowOf(alarmManager).scheduledAlarms.single()
        scheduled.getType() shouldBe AlarmManager.RTC_WAKEUP
        scheduled.triggerAtMs shouldBe 1_781_593_200_000L
        scheduled.isAllowWhileIdle shouldBe true
    }

    @Test
    @Config(sdk = [30])
    fun `schedule sets an exact alarm below Android 12`() {
        dailyNotifications.schedule(Instant.parse("2026-06-16T07:00:00Z"))

        val scheduled = shadowOf(alarmManager).scheduledAlarms.single()
        scheduled.getType() shouldBe AlarmManager.RTC_WAKEUP
        scheduled.triggerAtMs shouldBe 1_781_593_200_000L
        scheduled.isAllowWhileIdle shouldBe true
        scheduled.windowLengthMs shouldBe 0L
    }

    @Test
    @Config(sdk = [31])
    fun `schedule leaves the delivery window to the system from Android 12`() {
        dailyNotifications.schedule(Instant.parse("2026-06-16T07:00:00Z"))

        val scheduled = shadowOf(alarmManager).scheduledAlarms.single()
        scheduled.isAllowWhileIdle shouldBe true
        scheduled.windowLengthMs shouldBe -1L
    }

    @Test
    fun `dismiss removes the notification and keeps the alarm`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        dailyNotifications.schedule(Instant.parse("2026-06-16T07:00:00Z"))
        dailyNotifications.post(Duration.ofHours(15))

        dailyNotifications.dismiss()

        shadowOf(notificationManager).allNotifications.shouldBeEmpty()
        shadowOf(alarmManager).scheduledAlarms.size shouldBe 1
    }

    @Test
    fun `cancel removes the scheduled alarm`() {
        dailyNotifications.schedule(Instant.parse("2026-06-15T07:00:00Z"))
        shadowOf(alarmManager).nextScheduledAlarm.shouldNotBeNull()

        dailyNotifications.cancel()

        shadowOf(alarmManager).nextScheduledAlarm.shouldBeNull()
    }

    @Test
    fun `the POST_NOTIFICATIONS permission is missing until granted`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        dailyNotifications.missingPermission().shouldBeNull()

        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        dailyNotifications.missingPermission() shouldBe Manifest.permission.POST_NOTIFICATIONS
    }

    @Test
    @Config(sdk = [32])
    fun `no permission is missing below Android 13 without a POST_NOTIFICATIONS grant`() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        dailyNotifications.missingPermission().shouldBeNull()
    }

    @Test
    @Config(sdk = [32])
    fun `isBlocked is false below Android 13 without a POST_NOTIFICATIONS grant`() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        dailyNotifications.isBlocked() shouldBe false
    }

    @Test
    fun `isBlocked is false while notifications, the channel and the permission are on`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        dailyNotifications.post(Duration.ofHours(15))

        dailyNotifications.isBlocked() shouldBe false
    }

    @Test
    fun `isBlocked is true while the app's notifications are off`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(notificationManager).setNotificationsEnabled(false)

        dailyNotifications.isBlocked() shouldBe true
    }

    @Test
    fun `isBlocked is true while the daily channel is muted`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notificationManager.createNotificationChannel(NotificationChannel(channelId, "Daily", NotificationManager.IMPORTANCE_NONE))

        dailyNotifications.isBlocked() shouldBe true
    }

    @Test
    fun `isBlocked is true while the permission is denied`() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        dailyNotifications.isBlocked() shouldBe true
    }
}
