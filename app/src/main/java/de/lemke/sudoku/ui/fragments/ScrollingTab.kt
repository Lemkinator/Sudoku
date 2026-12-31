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

package de.lemke.sudoku.ui.fragments

import androidx.core.widget.SeslScrollable

/** A page whose content scrolls below the floating bars of its [ScrollingTabHost]. */
internal interface ScrollingTab {
    /** The view that scrolls at the moment, or null while the page has no view. */
    val scrollingView: SeslScrollable?
}

/** The activity of the [ScrollingTab]s. */
internal interface ScrollingTabHost {
    fun onScrollingViewChanged()

    fun showTabBar(show: Boolean)
}
