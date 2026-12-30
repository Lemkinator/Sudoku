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

package de.lemke.sudoku.ui.utils

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.ui.MainActivity
import de.lemke.sudoku.ui.SettingsActivity
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class TaskStacksTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `a screen above the main screen starts in a new task with the launcher's intent below it`() {
        val intents = context.stackAboveMain(Intent(context, SettingsActivity::class.java)).intents

        intents.map { it.component } shouldBe
            listOf(ComponentName(context, MainActivity::class.java), ComponentName(context, SettingsActivity::class.java))
        val main = intents.first()
        main.action shouldBe "android.intent.action.MAIN"
        main.categories shouldBe setOf("android.intent.category.LAUNCHER")
        val newTaskFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_TASK_ON_HOME
        main.flags and newTaskFlags shouldBe newTaskFlags
    }
}
