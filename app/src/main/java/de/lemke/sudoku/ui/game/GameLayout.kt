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
import android.view.View
import android.view.View.MeasureSpec.AT_MOST
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.makeMeasureSpec
import android.view.ViewGroup
import androidx.core.content.res.use
import de.lemke.sudoku.R
import de.lemke.sudoku.ui.board.Box
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class GameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {
    private val controlsAtEnd =
        context.obtainStyledAttributes(attrs, R.styleable.GameLayout).use {
            it.getInt(R.styleable.GameLayout_controlsPosition, POSITION_BOTTOM) == POSITION_END
        }
    private val controlsScroll =
        context.obtainStyledAttributes(attrs, R.styleable.GameLayout).use {
            it.getBoolean(R.styleable.GameLayout_controlsScroll, false)
        }
    private val boardAtTop =
        context.obtainStyledAttributes(attrs, R.styleable.GameLayout).use {
            it.getBoolean(R.styleable.GameLayout_boardAtTop, false)
        }

    private val board: View get() = getChildAt(0)
    private val controls: View get() = getChildAt(1)

    /** Lies over the controls and can grow into the free space up to the board, which never moves for it. */
    private val panel: View? get() = getChildAt(2)?.takeIf { it.visibility != GONE }
    private val panelWidth = resources.getDimensionPixelSize(R.dimen.hint_panel_width)
    private val panelGap = resources.getDimensionPixelSize(R.dimen.game_margin)

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val params = controls.layoutParams
        val boardReserve = if (controlsScroll) min(width, height) / 2 else 0
        if (controlsAtEnd) {
            controls.measure(controlsSpec(width - boardReserve, params.width), makeMeasureSpec(height, EXACTLY))
        } else {
            controls.measure(makeMeasureSpec(width, EXACTLY), controlsSpec(height - boardReserve, params.height))
        }
        val arrangement = arrangement(width, height)
        val side = arrangement.board.width.roundToInt()
        board.measure(makeMeasureSpec(side, EXACTLY), makeMeasureSpec(side, EXACTLY))
        panel?.let { measurePanel(it, width, height, arrangement.board) }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        val width = r - l
        val arrangement = arrangement(width, b - t)
        val mirrored = controlsAtEnd && layoutDirection == LAYOUT_DIRECTION_RTL
        place(board, arrangement.board, width, mirrored)
        place(controls, arrangement.controls, width, mirrored)
        panel?.let {
            val left = if (controlsAtEnd) width - it.measuredWidth else 0
            val top = b - t - it.measuredHeight
            place(it, Box(left.toFloat(), top.toFloat(), width.toFloat(), (b - t).toFloat()), width, mirrored)
        }
    }

    private fun measurePanel(
        panel: View,
        width: Int,
        height: Int,
        board: Box,
    ) {
        if (controlsAtEnd) {
            val most = max(controls.measuredWidth, width - board.right.toInt() - panelGap)
            val extent = panelWidth.coerceIn(controls.measuredWidth, most)
            panel.measure(makeMeasureSpec(extent, EXACTLY), makeMeasureSpec(height, EXACTLY))
        } else {
            val most = max(controls.measuredHeight, height - board.bottom.toInt() - panelGap)
            panel.measure(makeMeasureSpec(width, EXACTLY), makeMeasureSpec(most, AT_MOST))
            val extent = max(controls.measuredHeight, panel.measuredHeight)
            panel.measure(makeMeasureSpec(width, EXACTLY), makeMeasureSpec(extent, EXACTLY))
        }
    }

    private fun controlsSpec(
        available: Int,
        dimension: Int,
    ): Int {
        val spec = getChildMeasureSpec(makeMeasureSpec(available, AT_MOST), 0, dimension)
        return if (controlsScroll) makeMeasureSpec(min(MeasureSpec.getSize(spec), available), MeasureSpec.getMode(spec)) else spec
    }

    private fun arrangement(
        width: Int,
        height: Int,
    ): GameArrangement {
        val extent = if (controlsAtEnd) controls.measuredWidth else controls.measuredHeight
        return arrangeGame(width, height, extent, controlsAtEnd, boardAtTop)
    }

    private fun place(
        child: View,
        box: Box,
        width: Int,
        mirrored: Boolean,
    ) {
        val left = if (mirrored) width - box.right else box.left
        child.layout(left.roundToInt(), box.top.roundToInt(), (left + box.width).roundToInt(), box.bottom.roundToInt())
    }

    private companion object {
        const val POSITION_BOTTOM = 0
        const val POSITION_END = 1
    }
}
