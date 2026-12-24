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
import android.app.NotificationManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.games.PlayGamesSdk
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import de.lemke.commonutils.HiltTestRule
import de.lemke.commonutils.bypassOobe
import de.lemke.commonutils.idleMainLooper
import de.lemke.sudoku.data.DailyNotifications
import de.lemke.sudoku.data.TodaysDailyIntent
import de.lemke.sudoku.data.UserSettings
import de.lemke.sudoku.domain.model.GameMode
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Duration
import javax.inject.Inject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [36])
class TodaysDailyTapTest {
    @get:Rule(order = 0)
    val hiltRule = HiltTestRule(this)

    @Inject
    lateinit var userSettings: UserSettings

    @Inject
    lateinit var todaysDailyIntent: TodaysDailyIntent

    @Inject
    lateinit var dailyNotifications: DailyNotifications

    private val context = ApplicationProvider.getApplicationContext<HiltTestApplication>()
    private val tappedIntents get() = shadowOf(todaysDailyIntent.create()).savedIntents

    @Before
    fun setup() {
        hiltRule.inject()
        userSettings.bypassOobe()
        // Robolectric skips the Play Games SDK's auto-init ContentProvider under HiltTestApplication.
        PlayGamesSdk.initialize(context)
    }

    @Test
    fun `after today's daily is closed a recreated main screen opens nothing`() {
        val (main, sudoku) = tappedIntents
        ActivityScenario.launch<SudokuActivity>(sudoku).use { scenario ->
            idleMainLooper()
            scenario.onActivity {
                it.sudoku.info.mode
                    .shouldBeInstanceOf<GameMode.Daily>()
            }
        }

        ActivityScenario.launch<MainActivity>(main).use { scenario ->
            idleMainLooper()
            scenario.recreate()
            idleMainLooper()

            shadowOf(context).nextStartedActivity.shouldBeNull()
        }
    }

    @Test
    fun `opening the app keeps the reminder`() {
        shadowOf(context).grantPermissions(POST_NOTIFICATIONS)
        dailyNotifications.post(Duration.ofHours(1))

        ActivityScenario.launch(MainActivity::class.java).use {
            idleMainLooper()

            shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.size shouldBe 1
        }
    }
}
