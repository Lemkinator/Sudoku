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

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.core.view.descendants
import androidx.core.view.isVisible
import com.google.android.material.tabs.TabLayout
import de.lemke.commonutils.awaitMainLooperUntil
import de.lemke.commonutils.idleMainLooper
import dev.oneuiproject.oneui.dialog.GridMenuDialog
import io.kotest.matchers.nulls.shouldNotBeNull
import org.robolectric.shadows.ShadowDialog
import dev.oneuiproject.oneui.design.R as designR

internal val MainActivity.moreTab: TabLayout.Tab
    get() = binding.bottomTab.findTab(designR.id.bottom_tab_menu_show_grid_dialog).shouldNotBeNull()

internal val shownGrids: List<GridMenuDialog>
    get() = ShadowDialog.getShownDialogs().filterIsInstance<GridMenuDialog>().filter { it.isShowing }

private val GridMenuDialog.labels: List<TextView>
    get() =
        (window.shouldNotBeNull().decorView as ViewGroup)
            .descendants
            .filterIsInstance<TextView>()
            .filter { it.id == designR.id.grid_menu_item_title }
            .toList()

internal val GridMenuDialog.titles: List<String>
    get() = labels.map { it.text.toString() }

/** Taps the entry of the open grid with [title], [times] times before the grid reacts. */
private fun GridMenuDialog.tap(
    title: String,
    times: Int,
) {
    val entry =
        generateSequence<View>(labels.first { it.text.toString() == title }) { it.parent as? View }
            .first { it.hasOnClickListeners() }
    repeat(times) { entry.performClick() }
    idleMainLooper()
}

/** Opens the entries behind More with a finger, as a sighted user does. */
internal fun MainActivity.touchMore(): GridMenuDialog {
    // The library drops a touch that follows another one within 400 ms of real time.
    awaitMainLooperUntil {
        val now = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            moreTab.view.dispatchTouchEvent(MotionEvent.obtain(now, now, action, 1f, 1f, 0))
        }
        idleMainLooper()
        shownGrids.isNotEmpty()
    }
    return shownGrids.single()
}

/** Taps the entry [id] where this screen shows it: behind More on a phone, in the drawer on a tablet. */
internal fun MainActivity.tapEntry(
    @IdRes id: Int,
    times: Int = 1,
) {
    if (binding.bottomTab.isVisible) {
        val title =
            binding.bottomTab
                .findMenuItem(id)
                .shouldNotBeNull()
                .title
                .toString()
        touchMore().tap(title, times)
    } else {
        repeat(times) { (binding.navigationView.findMenuItem(id) as MenuItemImpl).invoke() }
    }
}
