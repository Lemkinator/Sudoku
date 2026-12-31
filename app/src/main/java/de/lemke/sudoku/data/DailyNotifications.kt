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

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.S
import android.os.Build.VERSION_CODES.TIRAMISU
import androidx.core.app.ActivityCompat
import androidx.core.app.AlarmManagerCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.NotificationManagerCompat.IMPORTANCE_NONE
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.lemke.sudoku.R
import de.lemke.sudoku.receivers.AlarmReceiver
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** The content intent of the daily notification, which opens today's daily sudoku. */
fun interface TodaysDailyIntent {
    fun create(): PendingIntent
}

/** Shows the daily sudoku notification and schedules the alarm that triggers it. */
interface DailyNotifications {
    /** The permission that the user still has to grant before a notification can be posted, or null. */
    fun missingPermission(): String?

    /** Whether the system keeps the daily notification from the user: notifications, its channel or the permission is off. */
    fun isBlocked(): Boolean

    /** Replaces the waiting daily alarm with one at [at]. */
    fun schedule(at: Instant)

    fun cancel()

    /** Posts the daily notification, which the system removes after [timeout]. */
    fun post(timeout: Duration)

    /** Removes the daily notification. The alarm stays. */
    fun dismiss()
}

class DefaultDailyNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val todaysDailyIntent: TodaysDailyIntent,
) : DailyNotifications {
    private val channelId = context.getString(R.string.daily_sudoku_notification_channel_id)

    override fun missingPermission(): String? =
        if (SDK_INT >= TIRAMISU && ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) != PERMISSION_GRANTED) {
            POST_NOTIFICATIONS
        } else {
            null
        }

    override fun isBlocked(): Boolean {
        val notificationManager = NotificationManagerCompat.from(context)
        return when {
            !notificationManager.areNotificationsEnabled() -> true
            notificationManager.getNotificationChannel(channelId)?.importance == IMPORTANCE_NONE -> true
            SDK_INT >= TIRAMISU -> ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) != PERMISSION_GRANTED
            else -> false
        }
    }

    override fun post(timeout: Duration) {
        createNotificationChannel()
        if (ActivityCompat.checkSelfPermission(context, POST_NOTIFICATIONS) == PERMISSION_GRANTED) {
            val notification = createNotificationBuilder().setTimeoutAfter(timeout.toMillis()).build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    override fun dismiss() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    override fun schedule(at: Instant) {
        createNotificationChannel()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Before Android 12 an inexact alarm can come 75 % of its lead time late, instead of within the hour.
        if (SDK_INT < S) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(alarmManager, AlarmManager.RTC_WAKEUP, at.toEpochMilli(), createAlarmIntent())
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), createAlarmIntent())
        }
    }

    override fun cancel() {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(createAlarmIntent())
    }

    private fun createNotificationChannel() {
        val name = context.getString(R.string.daily_sudoku_notification_channel_name)
        val descriptionText = context.getString(R.string.daily_sudoku_notification_channel_description)
        val importance = NotificationManager.IMPORTANCE_DEFAULT
        val channel =
            NotificationChannel(channelId, name, importance).apply {
                description = descriptionText
            }
        val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    private fun createNotificationBuilder(): NotificationCompat.Builder =
        NotificationCompat
            .Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setContentTitle(context.getString(R.string.daily_sudoku))
            .setContentText(context.getString(R.string.daily_sudoku_notification_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(todaysDailyIntent.create())
            .setAutoCancel(true)

    private fun createAlarmIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            context.applicationContext,
            DAILY_SUDOKU_NOTIFICATION_REQUEST_CODE,
            Intent(context.applicationContext, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private companion object {
        const val NOTIFICATION_ID = 5
        const val DAILY_SUDOKU_NOTIFICATION_REQUEST_CODE = 55
    }
}
