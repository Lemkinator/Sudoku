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
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt
import androidx.core.content.withStyledAttributes
import de.lemke.sudoku.R

private const val DEFAULT_WIDTH_DP = 17f
private const val GAP_DP = 2.5f
private const val MIN_SLICE_DP = 1f
private const val FULL_TURN = 360f
private const val TWELVE_O_CLOCK = -90f

data class RingSlice(
    val count: Int,
    @param:ColorInt val color: Int,
)

/** Slices of [whole] clockwise from 12 o'clock; the track shows where they do not cover the ring. */
class RingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ChartView(context, attrs) {
    /** A slice as laid out, in degrees from 12 o'clock; its gap is part of the [sweep]. */
    private class Arc(
        val offset: Float,
        val sweep: Float,
        @param:ColorInt val color: Int,
    )

    private val density = resources.displayMetrics.density
    private val oval = RectF()
    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val trackPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = context.getColor(R.color.statistics_track)
        }

    private var arcs: List<Arc> = emptyList()
    private var trackShows = true
    private var gap = 0f
    private var smallest = 0f

    var slices: List<RingSlice> = emptyList()
        set(value) {
            field = value
            rebuild()
            invalidate()
        }

    var whole: Int = 0
        set(value) {
            field = value
            rebuild()
            invalidate()
        }

    init {
        var ringWidth = DEFAULT_WIDTH_DP * density
        context.withStyledAttributes(attrs, R.styleable.RingView) {
            ringWidth = getDimension(R.styleable.RingView_ringWidth, ringWidth)
            trackPaint.color = getColor(R.styleable.RingView_ringTrack, trackPaint.color)
            if (getBoolean(R.styleable.RingView_ringRoundEnds, false)) slicePaint.strokeCap = Paint.Cap.ROUND
        }
        slicePaint.strokeWidth = ringWidth
        trackPaint.strokeWidth = ringWidth
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val side =
            listOf(widthMeasureSpec, heightMeasureSpec)
                .filter { View.MeasureSpec.getMode(it) != View.MeasureSpec.UNSPECIFIED }
                .minOfOrNull(View.MeasureSpec::getSize) ?: 0
        setMeasuredDimension(side, side)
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
        if (oval.isEmpty) return
        if (trackShows) canvas.drawOval(oval, trackPaint)
        if (progress <= 0f) return
        for (index in arcs.indices) {
            val arc = arcs[index]
            slicePaint.color = arc.color
            val sweep = maxOf(arc.sweep * progress - gap, smallest)
            canvas.drawArc(oval, TWELVE_O_CLOCK + arc.offset * progress, sweep, false, slicePaint)
        }
    }

    private fun rebuild() {
        oval.setEmpty()
        arcs = emptyList()
        val side = minOf(width, height).toFloat()
        val inset = slicePaint.strokeWidth / 2
        val radius = side / 2 - inset
        if (radius <= 0f) return
        oval.set(inset, inset, side - inset, side - inset)
        trackShows = whole == 0 || slices.sumOf { it.count } < whole
        if (whole == 0) return
        val shown = slices.filter { it.count > 0 }
        gap = if (shown.size > 1) degrees(GAP_DP * density, radius) else 0f
        smallest = degrees(MIN_SLICE_DP * density, radius)
        val sweeps = apportion(shown.map { FULL_TURN * it.count / whole }, smallest + gap)
        var offset = 0f
        arcs = shown.mapIndexed { index, slice -> Arc(offset, sweeps[index], slice.color).also { offset += it.sweep } }
    }

    private fun degrees(
        arc: Float,
        radius: Float,
    ): Float = Math.toDegrees((arc / radius).toDouble()).toFloat()
}
