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

package de.lemke.sudoku.ui.game

import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import androidx.core.view.updateLayoutParams
import de.lemke.sudoku.R

/** Ends this content above the navigation bar. [navBarInset] and [appBarHeight] come from `onBottomOcclusionChanged`. */
internal fun View.endAboveNavigationBar(
    navBarInset: Int,
    appBarHeight: Int,
) {
    // The toolbar layout gives its content the full window height, but starts it below the app bar.
    updateLayoutParams<MarginLayoutParams> {
        bottomMargin = resources.getDimensionPixelSize(R.dimen.game_margin) + navBarInset + appBarHeight
    }
    // A fixed app bar reports its height only while it is laid out, and a layout request from a layout pass can get lost.
    if (isInLayout) post { requestLayout() }
}
