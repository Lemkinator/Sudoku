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
import android.view.ViewGroup
import androidx.core.view.children
import androidx.core.view.isVisible
import kotlin.math.roundToInt

private const val GAP_DP = 8

/** The figures of a card side by side, spread over the width, or below each other where they do not fit. */
class FigureRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {
    private val gap = (GAP_DP * resources.displayMetrics.density).roundToInt()

    var stacked = false
        private set

    private val shownChildren: List<View> get() = children.filter { it.isVisible }.toList()

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val figures = shownChildren
        val unbounded = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        figures.forEach { it.measure(unbounded, unbounded) }
        val width = MeasureSpec.getSize(widthMeasureSpec)
        stacked = figures.sumOf { it.measuredWidth } + gap * (figures.size - 1) > width
        if (stacked) figures.forEach { measureChild(it, widthMeasureSpec, heightMeasureSpec) }
        val height = if (stacked) figures.sumOf { it.measuredHeight } else figures.maxOfOrNull { it.measuredHeight } ?: 0
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        val figures = shownChildren
        val free = width - figures.sumOf { it.measuredWidth }
        var taken = 0
        var top = 0
        figures.forEachIndexed { index, figure ->
            val start = if (stacked) 0 else taken + free * index / maxOf(figures.lastIndex, 1)
            val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - start - figure.measuredWidth else start
            figure.layout(left, top, left + figure.measuredWidth, top + figure.measuredHeight)
            if (stacked) top += figure.measuredHeight else taken += figure.measuredWidth
        }
    }
}
