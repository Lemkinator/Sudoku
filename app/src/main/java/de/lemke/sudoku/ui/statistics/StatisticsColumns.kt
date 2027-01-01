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

package de.lemke.sudoku.ui.statistics

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener
import android.widget.LinearLayout

/**
 * The columns of the statistics page, which tell their width before they measure, so cards can move before the first layout. They tell it
 * again when a screen reader starts or stops.
 */
class StatisticsColumns(
    context: Context,
    attrs: AttributeSet?,
) : LinearLayout(context, attrs) {
    /** Called in the measure pass that brings a new width or follows a screen reader; it can move views between the columns. */
    var onNewWidth: (Int) -> Unit = {}
    private var arrangedWidth = 0
    private var arranging = false
    private val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)
    private val touchExplorationListener = TouchExplorationStateChangeListener { arrangeAnew() }

    /** TalkBack goes from the last visible row of one column to the next column and never reads the rows below the screen edge. */
    val needsSingleColumn: Boolean get() = accessibilityManager.isTouchExplorationEnabled

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        accessibilityManager.addTouchExplorationStateChangeListener(touchExplorationListener)
        arrangeAnew()
    }

    override fun onDetachedFromWindow() {
        accessibilityManager.removeTouchExplorationStateChangeListener(touchExplorationListener)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val newWidth = MeasureSpec.getSize(widthMeasureSpec)
        if (newWidth > 0 && newWidth != arrangedWidth) {
            arrangedWidth = newWidth
            arranging = true
            onNewWidth(newWidth)
            arranging = false
            // Without this, a return to a width that this view or its parent cached moves the cards only in the layout pass.
            forceLayout()
            (parent as View).forceLayout()
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    // The running pass measures the moved views; a request from inside it gets lost or costs a second pass.
    override fun requestLayout() {
        if (!arranging) super.requestLayout()
    }

    private fun arrangeAnew() {
        arrangedWidth = 0
        requestLayout()
    }
}
