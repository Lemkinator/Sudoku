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

package de.lemke.sudoku.ui.statistics.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import androidx.annotation.ColorInt
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.withClip
import de.lemke.sudoku.R
import kotlin.math.roundToInt

private const val DEFAULT_WIDTH_DP = 60f
private const val DEFAULT_HEIGHT_DP = 22f
private const val LINE_DP = 2f
private const val DOT_DP = 3f
private const val SIDE_PADDING_DP = 3f
private const val VERTICAL_PADDING_DP = 4f
private const val FILL_ALPHA = 36

/** A trend without an axis: a higher value lies higher, a dot marks the last one. */
class SparklineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ChartView(context, attrs) {
    private val density = resources.displayMetrics.density
    private val dotRadius = DOT_DP * density
    private val line = Path()
    private val area = Path()
    private var filled = false
    private var dotX = 0f
    private var dotY = 0f

    private val linePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = LINE_DP * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    var values: List<Int> = emptyList()
        set(value) {
            field = value
            rebuild()
            invalidate()
        }

    @ColorInt var lineColor: Int = context.getColor(R.color.primary_color_themed)
        set(value) {
            field = value
            applyColor()
            invalidate()
        }

    init {
        context.withStyledAttributes(attrs, R.styleable.SparklineView) {
            filled = getBoolean(R.styleable.SparklineView_filled, false)
        }
        applyColor()
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        setMeasuredDimension(
            resolveSize((DEFAULT_WIDTH_DP * density).roundToInt(), widthMeasureSpec),
            resolveSize((DEFAULT_HEIGHT_DP * density).roundToInt(), heightMeasureSpec),
        )
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild()
    }

    override fun onDraw(canvas: Canvas) {
        if (values.size < 2) return
        canvas.withClip(0f, 0f, width * progress, height.toFloat()) {
            if (filled) drawPath(area, areaPaint)
            drawPath(line, linePaint)
            drawCircle(dotX, dotY, dotRadius, dotPaint)
        }
    }

    private fun applyColor() {
        linePaint.color = lineColor
        dotPaint.color = lineColor
        areaPaint.color = lineColor
        areaPaint.alpha = FILL_ALPHA
    }

    private fun rebuild() {
        line.rewind()
        area.rewind()
        if (values.size < 2) return
        val lowest = values.min()
        val range = values.max() - lowest
        val side = SIDE_PADDING_DP * density
        val edge = VERTICAL_PADDING_DP * density
        val step = (width - 2 * side) / (values.size - 1)
        values.forEachIndexed { index, value ->
            dotX = side + index * step
            dotY = if (range == 0) height / 2f else height - edge - (height - 2 * edge) * (value - lowest) / range
            if (index == 0) line.moveTo(dotX, dotY) else line.lineTo(dotX, dotY)
        }
        area.addPath(line)
        area.lineTo(dotX, height.toFloat())
        area.lineTo(side, height.toFloat())
        area.close()
    }
}
