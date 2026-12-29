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
import android.util.AttributeSet
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.withScale
import de.lemke.sudoku.R

private const val CORNER_DP = 4f

/** [part] of [max] in the accent color, over [behind] of it in the soft one. */
data class ShareFill(
    val part: Int,
    val max: Int,
    val behind: Int = 0,
)

/** A horizontal bar over its track, from the start edge. */
class ShareBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ChartView(context, attrs) {
    private val radius = CORNER_DP * resources.displayMetrics.density
    private val trackPaint = paint(R.color.statistics_track)
    private val behindPaint = paint(R.color.statistics_accent_soft)
    private val partPaint = paint(R.color.primary_color_themed)
    private var trackInset = 0f

    var fill = ShareFill(part = 0, max = 1)
        set(value) {
            field = value
            invalidate()
        }

    init {
        context.withStyledAttributes(attrs, R.styleable.ShareBarView) {
            trackInset = getDimension(R.styleable.ShareBarView_trackInset, 0f)
        }
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        setMeasuredDimension(resolveSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(suggestedMinimumHeight, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val mirrored = if (layoutDirection == LAYOUT_DIRECTION_RTL) -1f else 1f
        canvas.withScale(x = mirrored, pivotX = width / 2f) {
            drawRoundRect(0f, trackInset, width.toFloat(), height - trackInset, radius, radius, trackPaint)
            drawShare(this, fill.behind, behindPaint)
            drawShare(this, fill.part, partPaint)
        }
    }

    private fun paint(colorRes: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(colorRes) }

    private fun drawShare(
        canvas: Canvas,
        value: Int,
        paint: Paint,
    ) {
        val end = width * progress * value / fill.max
        if (end > 0f) canvas.drawRoundRect(0f, 0f, end, height.toFloat(), radius, radius, paint)
    }
}
