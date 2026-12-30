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

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityManager.AppTask
import android.app.ActivityManager.RecentTaskInfo
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.ui.MainActivity
import de.lemke.sudoku.ui.SettingsActivity
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAppTask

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

    @Suppress("DEPRECATION")
    private fun appTask(taskId: Int): AppTask =
        ShadowAppTask.newInstance().also { task -> shadowOf(task).setTaskInfo(RecentTaskInfo().apply { id = taskId }) }

    @Test
    fun `every task but the one of the screen closes, also one that is not running or gives no info`() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val tasks = listOf(activity.taskId, activity.taskId + 1, -1).map(::appTask) + ShadowAppTask.newInstance()
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(tasks)

        activity.finishOtherTasks()

        tasks.map { shadowOf(it).isFinishedAndRemoved } shouldBe listOf(false, true, true, true)
    }

    @Test
    fun `a task that closed on its own meanwhile does not keep the next ones open`() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val goneBeforeItsInfo = mockk<AppTask> { every { taskInfo } throws IllegalArgumentException("Unable to find task ID 5") }
        val goneBeforeItsEnd =
            mockk<AppTask> {
                every { taskInfo } returns null
                every { finishAndRemoveTask() } throws IllegalArgumentException("Unable to find task ID 6")
            }
        val open = appTask(activity.taskId + 1)
        shadowOf(context.getSystemService(ActivityManager::class.java)).setAppTasks(listOf(goneBeforeItsInfo, goneBeforeItsEnd, open))

        activity.finishOtherTasks()

        shadowOf(open).isFinishedAndRemoved shouldBe true
    }

    @Test
    fun `closing a task that closed on its own meanwhile reports null`() {
        val gone = mockk<AppTask> { every { finishAndRemoveTask() } throws IllegalArgumentException("Unable to find task ID 5") }

        gone.finishAndRemove() shouldBe null
    }
}
