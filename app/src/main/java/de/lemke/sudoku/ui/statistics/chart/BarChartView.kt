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
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import androidx.core.content.withStyledAttributes
import androidx.core.view.ViewCompat
import de.lemke.sudoku.R
import de.lemke.sudoku.ui.board.Box
import java.text.NumberFormat
import kotlin.math.roundToInt
import de.lemke.commonutils.R as commonutilsR
import de.lemke.commonutils.android.R as commonutilsAndroidR
import dev.oneuiproject.oneui.design.R as designR

private const val DEFAULT_PLOT_HEIGHT_DP = 100f
private const val TEXT_SP = 11f
private const val LINE_DP = 1f
private const val MIN_AXIS_DP = 24f
private const val AXIS_GAP_DP = 4f
private const val LABEL_GAP_DP = 6f
private const val VALUE_GAP_DP = 4f
private const val HALF = 0.5f

/** Stacked or single bars over a base line, optionally with an axis. */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ChartView(context, attrs) {
    /** A text at its place; [y] is the baseline, for a value the top of its full bar. */
    private class ChartText(
        val text: String,
        val x: Float,
        val y: Float,
        val paint: Paint,
    )

    private val density = resources.displayMetrics.density
    private var plotHeight = DEFAULT_PLOT_HEIGHT_DP * density

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint =
        Paint().apply {
            color = context.getColor(designR.color.oui_des_list_divider_color)
            strokeWidth = LINE_DP * density
        }
    private val labelPaint = textPaint(commonutilsAndroidR.color.commonutils_secondary_text_icon_color, Paint.Align.CENTER)
    private val strongLabelPaint =
        textPaint(commonutilsR.color.commonutils_primary_text_icon_color, Paint.Align.CENTER).apply { typeface = Typeface.DEFAULT_BOLD }
    private val valuePaint = textPaint(commonutilsR.color.commonutils_primary_text_icon_color, Paint.Align.CENTER)
    private val axisPaint = textPaint(commonutilsAndroidR.color.commonutils_secondary_text_icon_color, Paint.Align.RIGHT)

    private var plot = Box(0f, 0f, 0f, 0f)
    private var geometry: BarChartGeometry? = null
    private var blocks: List<BarBlock> = emptyList()
    private var axisTexts: List<ChartText> = emptyList()
    private var valueTexts: List<ChartText> = emptyList()
    private var labelTexts: List<ChartText> = emptyList()
    private var areas: List<ChartArea> = emptyList()
    private val accessibilityHelper = ChartAccessibilityHelper(this) { areas }

    var chart: BarChart? = null
        set(value) {
            if (value == field) return
            field = value
            rebuild()
            requestLayout()
            invalidate()
            accessibilityHelper.invalidateRoot()
        }

    init {
        context.withStyledAttributes(attrs, R.styleable.BarChartView) {
            plotHeight = getDimension(R.styleable.BarChartView_plotHeight, plotHeight)
            valuePaint.textSize = getDimension(R.styleable.BarChartView_valueTextSize, valuePaint.textSize)
            labelPaint.textSize = getDimension(R.styleable.BarChartView_labelTextSize, labelPaint.textSize)
            strongLabelPaint.textSize = labelPaint.textSize
            if (getBoolean(R.styleable.BarChartView_mediumValues, false)) {
                valuePaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
        }
        ViewCompat.setAccessibilityDelegate(this, accessibilityHelper)
        isFocusable = true
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val height = (topSpace() + plotHeight + labelSpace()).roundToInt()
        setMeasuredDimension(resolveSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(height, heightMeasureSpec))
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

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibilityHelper.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    override fun onDraw(canvas: Canvas) {
        val geometry = geometry ?: return
        val lines = geometry.gridLines
        if (lines.isEmpty()) canvas.drawLine(0f, plot.bottom, plot.right, plot.bottom, linePaint)
        for (index in lines.indices) canvas.drawLine(0f, lines[index].y, plot.right, lines[index].y, linePaint)
        for (index in axisTexts.indices) drawText(canvas, axisTexts[index], axisTexts[index].y)
        for (index in blocks.indices) drawBlock(canvas, blocks[index])
        val valueRise = VALUE_GAP_DP * density + valuePaint.descent()
        for (index in valueTexts.indices) drawText(canvas, valueTexts[index], grown(valueTexts[index].y) - valueRise)
        for (index in labelTexts.indices) drawText(canvas, labelTexts[index], labelTexts[index].y)
    }

    private fun textPaint(
        colorRes: Int,
        align: Paint.Align,
    ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(colorRes)
        textAlign = align
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXT_SP, resources.displayMetrics)
        fontFeatureSettings = "tnum"
    }

    private fun topSpace(): Float {
        val chart = chart ?: return 0f
        val forValues = if (chart.bars.any { it.value != null }) valuePaint.fontSpacing + VALUE_GAP_DP * density else 0f
        val forAxis = if (chart.showAxis) axisPaint.fontSpacing * HALF else 0f
        return maxOf(forValues, forAxis)
    }

    private fun labelSpace(): Float =
        if (chart?.bars.orEmpty().any { it.label != null }) labelPaint.fontSpacing + LABEL_GAP_DP * density else LINE_DP * density

    private fun rebuild() {
        geometry = null
        areas = emptyList()
        blocks = emptyList()
        axisTexts = emptyList()
        valueTexts = emptyList()
        labelTexts = emptyList()
        val chart = chart ?: return
        if (width == 0) return
        val format = NumberFormat.getIntegerInstance()
        val axisWidth =
            if (chart.showAxis) {
                val widest = axisPaint.measureText(format.format(2 * axisStep(chart.highest)))
                maxOf(MIN_AXIS_DP * density, widest + AXIS_GAP_DP * density)
            } else {
                0f
            }
        plot = Box(0f, topSpace(), width - axisWidth, height - labelSpace())
        val rebuilt = BarChartGeometry(plot, density, chart)
        geometry = rebuilt
        areas = chart.bars.mapIndexed { index, bar -> ChartArea(rebuilt.slots[index], bar.description) }
        blocks = rebuilt.blocks.flatten()
        val centered = (axisPaint.ascent() + axisPaint.descent()) * HALF
        axisTexts = rebuilt.gridLines.map { ChartText(format.format(it.value), width.toFloat(), it.y - centered, axisPaint) }
        valueTexts = valueTextsOf(chart, rebuilt)
        labelTexts = labelTextsOf(chart, rebuilt)
    }

    private fun valueTextsOf(
        chart: BarChart,
        geometry: BarChartGeometry,
    ): List<ChartText> =
        chart.bars.mapIndexedNotNull { index, bar ->
            bar.value?.let { value ->
                val barTop = geometry.blocks[index].minOfOrNull { it.box.top } ?: plot.bottom
                ChartText(value, geometry.slots[index].centerX, barTop, valuePaint)
            }
        }

    /** The labels that fit: one that would touch the last one kept is left out. */
    private fun labelTextsOf(
        chart: BarChart,
        geometry: BarChartGeometry,
    ): List<ChartText> {
        val baseline = plot.bottom + LABEL_GAP_DP * density - labelPaint.ascent()
        var takenUpTo = Float.NEGATIVE_INFINITY
        return chart.bars.mapIndexedNotNull { index, bar ->
            val label = bar.label ?: return@mapIndexedNotNull null
            val paint = if (bar.strongLabel) strongLabelPaint else labelPaint
            val half = paint.measureText(label) * HALF
            val center = maxOf(half, minOf(geometry.slots[index].centerX, width - half))
            if (center - half < takenUpTo + AXIS_GAP_DP * density) return@mapIndexedNotNull null
            takenUpTo = center + half
            ChartText(label, center, baseline, paint)
        }
    }

    private fun drawText(
        canvas: Canvas,
        text: ChartText,
        baseline: Float,
    ) {
        canvas.drawText(text.text, text.x, baseline, text.paint)
    }

    private fun drawBlock(
        canvas: Canvas,
        block: BarBlock,
    ) {
        barPaint.color = block.color
        val box = block.box
        canvas.drawRoundRect(box.left, grown(box.top), box.right, grown(box.bottom), block.radius, block.radius, barPaint)
    }

    private fun grown(y: Float): Float = plot.bottom - (plot.bottom - y) * progress
}
