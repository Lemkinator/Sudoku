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

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.ui.utils.DefaultTodaysDailyIntent
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DefaultTodaysDailyIntentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `the intent starts the main screen like the launcher and today's daily on top of it`() {
        val pendingIntent = shadowOf(DefaultTodaysDailyIntent(context).create())

        val (main, sudoku) = pendingIntent.savedIntents.also { it.size shouldBe 2 }
        main.action shouldBe "android.intent.action.MAIN"
        main.categories shouldBe setOf("android.intent.category.LAUNCHER")
        main.component shouldBe ComponentName(context, MainActivity::class.java)
        main.extras.shouldBeNull()
        val newTaskFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_TASK_ON_HOME
        main.flags and newTaskFlags shouldBe newTaskFlags
        sudoku.component shouldBe ComponentName(context, SudokuActivity::class.java)
        sudoku.extras?.keySet() shouldBe setOf("key_opens_todays_daily")
        sudoku.getBooleanExtra("key_opens_todays_daily", false) shouldBe true
        pendingIntent.isImmutable shouldBe true
    }
}
