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

package de.lemke.sudoku.ui.learn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.withTranslation
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.ui.board.BoardColors
import de.lemke.sudoku.ui.board.BoardMarks

private val SIZE = SudokuSize.NINE.value
private val BOX_SIZE = SudokuSize.NINE.boxRows

private const val CORNER_SHARE = 0.2f
private const val PADDING_SHARE = 0.1f
private const val BOX_LINE_SHARE = 0.03f

// Shares of a cell. The marks are larger than the cells would allow, because a cell is only 5 dp wide.
private const val DISC_RADIUS = 0.5f
private const val CIRCLE_RADIUS = 0.42f
private const val CIRCLE_WIDTH = 0.26f
private const val TARGET_REACH = 0.6f
private const val TARGET_CORNER = 0.3f

/** The pattern of a strategy as a tiny board without digits, to tell the rows of a list apart. */
class StrategyBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val colors = BoardColors(context)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    var marks: BoardMarks = BoardMarks()
        set(value) {
            field = value
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val side = width.toFloat()
        fillPaint.color = colors.tint
        canvas.drawRoundRect(0f, 0f, side, side, CORNER_SHARE * side, CORNER_SHARE * side, fillPaint)
        val padding = PADDING_SHARE * side
        canvas.withTranslation(padding, padding) { drawBoard(this, side - 2 * padding) }
    }

    private fun drawBoard(
        canvas: Canvas,
        side: Float,
    ) {
        val cell = side / SIZE
        fillPaint.color = colors.sameDigit
        marks.area.forEach {
            val left = it % SIZE * cell
            val top = it / SIZE * cell
            canvas.drawRect(left, top, left + cell, top + cell, fillPaint)
        }
        strokePaint.color = colors.board
        strokePaint.strokeWidth = BOX_LINE_SHARE * side
        for (line in BOX_SIZE until SIZE step BOX_SIZE) {
            canvas.drawLine(line * cell, 0f, line * cell, side, strokePaint)
            canvas.drawLine(0f, line * cell, side, line * cell, strokePaint)
        }
        val filled = marks.filled.map { it.cell }.toSet()
        fillPaint.color = colors.ring
        filled.forEach { canvas.drawCircle(middle(it % SIZE, cell), middle(it / SIZE, cell), DISC_RADIUS * cell, fillPaint) }
        (marks.outlined.map { it.cell }.toSet() - filled + marks.blockers).forEach { drawCircleMark(canvas, it, cell) }
        marks.target?.let { drawTarget(canvas, it, cell) }
    }

    private fun drawCircleMark(
        canvas: Canvas,
        index: Int,
        cell: Float,
    ) {
        strokePaint.color = colors.ring
        strokePaint.strokeWidth = CIRCLE_WIDTH * cell
        fillPaint.color = colors.board
        listOf(fillPaint, strokePaint).forEach {
            canvas.drawCircle(middle(index % SIZE, cell), middle(index / SIZE, cell), CIRCLE_RADIUS * cell, it)
        }
    }

    private fun drawTarget(
        canvas: Canvas,
        index: Int,
        cell: Float,
    ) {
        val x = middle(index % SIZE, cell)
        val y = middle(index / SIZE, cell)
        val reach = TARGET_REACH * cell
        fillPaint.color = colors.ring
        canvas.drawRoundRect(x - reach, y - reach, x + reach, y + reach, TARGET_CORNER * cell, TARGET_CORNER * cell, fillPaint)
    }

    private fun middle(
        line: Int,
        cell: Float,
    ): Float = (line + 1f / 2) * cell
}
