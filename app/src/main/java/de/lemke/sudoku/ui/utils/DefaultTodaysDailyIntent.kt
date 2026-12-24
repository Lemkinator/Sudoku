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

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.TaskStackBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import de.lemke.sudoku.data.TodaysDailyIntent
import de.lemke.sudoku.ui.MainActivity
import de.lemke.sudoku.ui.SudokuActivity
import de.lemke.sudoku.ui.SudokuActivity.Companion.KEY_OPENS_TODAYS_DAILY
import javax.inject.Inject

/** Opens today's daily sudoku with the main screen below it, in a new task. */
class DefaultTodaysDailyIntent @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : TodaysDailyIntent {
    override fun create(): PendingIntent =
        checkNotNull(
            TaskStackBuilder
                .create(context)
                // The task keeps this as its base intent. Unless it equals the launcher's, the app icon stacks a second MainActivity.
                .addNextIntent(Intent.makeMainActivity(ComponentName(context, MainActivity::class.java)))
                .addNextIntent(Intent(context, SudokuActivity::class.java).putExtra(KEY_OPENS_TODAYS_DAILY, true))
                .getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
}
