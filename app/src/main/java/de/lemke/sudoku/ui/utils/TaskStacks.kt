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
import android.app.TaskStackBuilder
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import de.lemke.sudoku.ui.MainActivity

private const val TAG = "TaskStacks"

/** A new task with the main screen and [target] on top. */
internal fun Context.stackAboveMain(target: Intent): TaskStackBuilder =
    TaskStackBuilder
        .create(this)
        // The task keeps this as its base intent. Unless it equals the launcher's, the app icon stacks a second MainActivity.
        .addNextIntent(Intent.makeMainActivity(ComponentName(this, MainActivity::class.java)))
        .addNextIntent(target)

/** Closes every other task of this app: a share opens its own task, and a game left open elsewhere would save its old state. */
internal fun Activity.finishOtherTasks() {
    appTasks.forEach { task -> unlessClosed { if (task.id != taskId) task.finishAndRemoveTask() } }
}

/** The task of this activity, or null if the activity runs in the task of another app. */
internal fun Activity.ownTask(): AppTask? = appTasks.firstOrNull { task -> unlessClosed { task.id } == taskId }

/** Closes the task with every screen in it; null if it is closed already. */
internal fun AppTask.finishAndRemove(): Unit? = unlessClosed { finishAndRemoveTask() }

private val Activity.appTasks: List<AppTask> get() = getSystemService(ActivityManager::class.java).appTasks

/** The result of [action] on a task, or null if the task closed on its own meanwhile. */
private inline fun <T> unlessClosed(action: () -> T): T? =
    try {
        action()
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "The task closed on its own meanwhile:", e)
        null
    }

// Its replacement `taskInfo.taskId` needs API 29.
@Suppress("DEPRECATION")
private val AppTask.id: Int? get() = taskInfo?.id
