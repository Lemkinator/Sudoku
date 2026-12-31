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
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import androidx.core.view.ViewCompat
import com.google.android.material.color.MaterialColors
import de.lemke.sudoku.R
import de.lemke.sudoku.ui.board.Box
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import de.lemke.commonutils.R as commonutilsR
import de.lemke.commonutils.android.R as commonutilsAndroidR

private const val DAYS_PER_WEEK = 7
private const val WEEKDAY_SP = 11f
private const val DIGIT_SP = 13f
private const val DISC_DP = 30f
private const val DISC_MARGIN_DP = 4f
private const val ROW_GAP_DP = 4f
private const val TODAY_RING_DP = 2f
private const val TODAY_GAP_DP = 1f
private const val AHEAD_ALPHA = 115
private const val OPAQUE = 255
private const val HALF = 0.5f

/** The days of one month with the solved dailies. */
data class CalendarMonth(
    val month: YearMonth,
    val firstDayOfWeek: DayOfWeek,
    val solved: Set<LocalDate>,
    val today: LocalDate,
) {
    /** The empty cells before the first day. */
    internal val offset: Int get() = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + DAYS_PER_WEEK) % DAYS_PER_WEEK

    internal val rows: Int get() = (offset + month.lengthOfMonth() + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK

    internal fun stateOf(day: LocalDate): DayState =
        when {
            day.isAfter(today) -> DayState.AHEAD
            day in solved -> DayState.SOLVED
            else -> DayState.OPEN
        }
}

internal enum class DayState { SOLVED, OPEN, AHEAD }

class MonthCalendarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ChartView(context, attrs) {
    private class Day(
        val number: String,
        val state: DayState,
        val isToday: Boolean,
        val cell: Box,
    )

    private val density = resources.displayMetrics.density
    private val secondary = context.getColor(commonutilsAndroidR.color.commonutils_secondary_text_icon_color)
    private val onAccent = MaterialColors.getColor(this, commonutilsR.attr.commonutilsColorOnPrimary)

    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.primary_color_themed) }
    private val discArea = Path()
    private val ringPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = TODAY_RING_DP * density
            color = context.getColor(commonutilsR.color.commonutils_primary_text_icon_color)
        }
    private val weekdayPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = sp(WEEKDAY_SP)
            color = secondary
        }
    private val digitPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            fontFeatureSettings = "tnum"
        }

    private var weekdays: List<String> = emptyList()
    private var days: List<Day> = emptyList()
    private var areas: List<ChartArea> = emptyList()
    private var disc = 0f
    private val accessibilityHelper = ChartAccessibilityHelper(this) { areas }

    var month: CalendarMonth? = null
        set(value) {
            if (value == field) return
            field = value
            rebuild()
            requestLayout()
            invalidate()
            accessibilityHelper.invalidateRoot()
        }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibilityHelper)
        isFocusable = true
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val width = resolveSize(suggestedMinimumWidth, widthMeasureSpec)
        val rows = month?.rows ?: 0
        val height = (weekdayPaint.fontSpacing + rows * rowHeight(discSize(width))).roundToInt()
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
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
        val column = width.toFloat() / DAYS_PER_WEEK
        for (index in weekdays.indices) canvas.drawText(weekdays[index], (index + HALF) * column, -weekdayPaint.ascent(), weekdayPaint)
        for (index in days.indices) drawDay(canvas, days[index])
    }

    private fun sp(size: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics)

    private fun discSize(width: Int): Float =
        minOf(width.toFloat() / DAYS_PER_WEEK - DISC_MARGIN_DP * density, DISC_DP * density * resources.configuration.fontScale)

    private fun rowHeight(disc: Float): Float = disc + ROW_GAP_DP * density

    private fun rebuild() {
        val month = month
        if (month == null || width == 0) {
            weekdays = emptyList()
            days = emptyList()
            areas = emptyList()
            return
        }
        val locale = Locale.getDefault()
        weekdays =
            List(DAYS_PER_WEEK) { month.firstDayOfWeek.plus(it.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, locale) }
        disc = discSize(width)
        digitPaint.textSize = minOf(sp(DIGIT_SP), disc * HALF)
        val column = width.toFloat() / DAYS_PER_WEEK
        val row = rowHeight(disc)
        val numbers = NumberFormat.getIntegerInstance(locale)
        days =
            List(month.month.lengthOfMonth()) { index ->
                val date = month.month.atDay(index + 1)
                val cell = month.offset + index
                val left = cell % DAYS_PER_WEEK * column
                val top = weekdayPaint.fontSpacing + cell / DAYS_PER_WEEK * row
                Day(numbers.format(index + 1L), month.stateOf(date), date == month.today, Box(left, top, left + column, top + row))
            }
        val dates = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale)
        areas =
            days.mapIndexed { index, day ->
                val date = dates.format(month.month.atDay(index + 1))
                val text =
                    when (day.state) {
                        DayState.SOLVED -> resources.getString(R.string.day_solved, date)
                        DayState.OPEN -> resources.getString(R.string.day_not_solved, date)
                        DayState.AHEAD -> date
                    }
                ChartArea(day.cell, if (day.isToday) resources.getString(R.string.day_today, text) else text)
            }
    }

    private fun drawDay(
        canvas: Canvas,
        day: Day,
    ) {
        val x = day.cell.centerX
        val y = day.cell.centerY
        when (day.state) {
            DayState.SOLVED -> drawSolved(canvas, day)
            DayState.OPEN, DayState.AHEAD -> drawNumber(canvas, day, secondary, Typeface.DEFAULT)
        }
        if (day.isToday) canvas.drawCircle(x, y, (disc + ringPaint.strokeWidth) * HALF, ringPaint)
    }

    /** The number turns to the color on the accent only where the disc, which may still be growing, covers it. */
    private fun drawSolved(
        canvas: Canvas,
        day: Day,
    ) {
        // Today's disc gives up the gap, so its ring stays inside the cell.
        val radius = (disc * HALF - if (day.isToday) TODAY_GAP_DP * density else 0f) * progress
        when (progress) {
            0f -> {
                drawNumber(canvas, day, secondary, Typeface.DEFAULT_BOLD)
            }

            1f -> {
                canvas.drawCircle(day.cell.centerX, day.cell.centerY, radius, discPaint)
                drawNumber(canvas, day, onAccent, Typeface.DEFAULT_BOLD)
            }

            else -> {
                canvas.drawCircle(day.cell.centerX, day.cell.centerY, radius, discPaint)
                discArea.rewind()
                discArea.addCircle(day.cell.centerX, day.cell.centerY, radius, Path.Direction.CW)
                canvas.withSave {
                    clipOutPath(discArea)
                    drawNumber(this, day, secondary, Typeface.DEFAULT_BOLD)
                }
                canvas.withClip(discArea) { drawNumber(this, day, onAccent, Typeface.DEFAULT_BOLD) }
            }
        }
    }

    private fun drawNumber(
        canvas: Canvas,
        day: Day,
        color: Int,
        typeface: Typeface,
    ) {
        digitPaint.color = color
        digitPaint.typeface = typeface
        digitPaint.alpha = if (day.state == DayState.AHEAD) AHEAD_ALPHA else OPAQUE
        val baseline = day.cell.centerY - (digitPaint.ascent() + digitPaint.descent()) * HALF
        canvas.drawText(day.number, day.cell.centerX, baseline, digitPaint)
    }
}
