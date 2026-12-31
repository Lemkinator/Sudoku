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

import android.content.Context
import android.util.AttributeSet
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.UNSPECIFIED
import android.view.View.MeasureSpec.makeMeasureSpec
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.res.use
import androidx.core.view.children
import androidx.core.view.isVisible
import de.lemke.sudoku.R

private const val BUTTONS_PER_WRAPPED_LINE = 2
private val unspecified = makeMeasureSpec(0, UNSPECIFIED)

/** Shares its space equally between its visible buttons, in one line or, when a label does not fit, in lines of two. */
class ControlGrid(
    context: Context,
    attrs: AttributeSet?,
) : ViewGroup(context, attrs) {
    private val vertical =
        context.obtainStyledAttributes(attrs, R.styleable.ControlGrid).use {
            it.getInt(R.styleable.ControlGrid_android_orientation, LinearLayout.HORIZONTAL) == LinearLayout.VERTICAL
        }
    private val gaps = 2 * resources.getDimensionPixelSize(R.dimen.control_button_gap)
    private var lines: List<List<StackedIconButton>> = emptyList()

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val buttons = children.filterIsInstance<StackedIconButton>().filter { it.isVisible }.toList()
        if (vertical) {
            measureColumns(buttons, MeasureSpec.getSize(heightMeasureSpec))
        } else {
            measureRows(buttons, MeasureSpec.getSize(widthMeasureSpec))
        }
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        var lineStart = 0
        lines.forEach { line ->
            val share = (if (vertical) b - t else r - l) / line.size
            line.forEachIndexed { index, button ->
                if (vertical) place(button, lineStart, index * share, r - l) else place(button, index * share, lineStart, r - l)
            }
            lineStart += line.map { if (vertical) it.measuredWidth else it.measuredHeight }.max() + gaps
        }
    }

    private fun measureRows(
        buttons: List<StackedIconButton>,
        width: Int,
    ) {
        lines = linesOf(buttons, fitInOneLine = buttons.all { it.minimumLabelWidth + gaps <= width / buttons.size })
        lines.forEach { row -> row.forEach { it.measure(makeMeasureSpec(width / row.size - gaps, EXACTLY), unspecified) } }
        setMeasuredDimension(width, lines.sumOf { row -> row.map { it.measuredHeight }.max() + gaps })
    }

    private fun measureColumns(
        buttons: List<StackedIconButton>,
        height: Int,
    ) {
        buttons.forEach { it.measure(unspecified, unspecified) }
        val fitInOneLine = buttons.all { it.measuredHeight + gaps <= height / buttons.size }
        val width = buttons.map { if (fitInOneLine) it.measuredWidth else it.minimumLabelWidth }.max()
        lines = linesOf(buttons, fitInOneLine)
        lines.forEach { column ->
            column.forEach { it.measure(makeMeasureSpec(width, EXACTLY), makeMeasureSpec(height / column.size - gaps, EXACTLY)) }
        }
        setMeasuredDimension(lines.size * (width + gaps), height)
    }

    private fun linesOf(
        buttons: List<StackedIconButton>,
        fitInOneLine: Boolean,
    ): List<List<StackedIconButton>> = if (fitInOneLine) listOf(buttons) else buttons.chunked(BUTTONS_PER_WRAPPED_LINE)

    private fun place(
        button: StackedIconButton,
        start: Int,
        top: Int,
        width: Int,
    ) {
        val inset = gaps / 2
        val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - start - inset - button.measuredWidth else start + inset
        button.layout(left, top + inset, left + button.measuredWidth, top + inset + button.measuredHeight)
    }
}
