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

package de.lemke.sudoku

import android.app.Activity
import org.junit.rules.ExternalResource
import org.robolectric.android.controller.ActivityController

/**
 * Destroys every [ActivityController] registered via [track] after each test. An activity that stays alive is recreated by
 * `AppCompatDelegate.setDefaultNightMode`, a real static, and can fail a later test.
 */
class DestroyActivitiesRule : ExternalResource() {
    private val controllers = mutableListOf<ActivityController<*>>()

    override fun after() {
        val firstFailure =
            controllers
                .mapNotNull { runCatching { it.pause().stop().destroy() }.exceptionOrNull() }
                .firstOrNull()
        controllers.clear()
        if (firstFailure != null) throw firstFailure
    }

    internal fun register(controller: ActivityController<*>) {
        controllers += controller
    }
}

fun <T : Activity> ActivityController<T>.track(rule: DestroyActivitiesRule): ActivityController<T> = also { rule.register(it) }
