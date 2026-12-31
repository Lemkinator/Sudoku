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
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.lemke.commonutils.startColorOnPrimaryCheck
import de.lemke.sudoku.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val CARD_WIDTH_DP = 356f
private const val PADDING_DP = 12f
private const val DONUT_DP = 132f
private const val SMALL_RING_DP = 62f
private const val ROW_LINE_WIDTH_DP = 60f
private const val ROW_LINE_HEIGHT_DP = 22f
private const val CARD_LINE_WIDTH_DP = 66f
private const val CARD_LINE_HEIGHT_DP = 28f

private val LIGHT = listOf("#0F9A57", "#F2A600", "#42A0FE", "#EE6FAE", "#5A48D0").map { it.toColorInt() }
private val DARK = listOf("#0B9150", "#D28E05", "#42A0FE", "#E2559A", "#6F58E0").map { it.toColorInt() }

@RunWith(RobolectricTestRunner::class)
// sdk = [36]: Robolectric's SDK 37 shadows lack InputManager.getInstance().
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartScreenshotTest {
    @Before
    fun setup() = ApplicationProvider.getApplicationContext<Context>().startColorOnPrimaryCheck()

    /** Captures [views] below each other on the card color. */
    private fun capture(
        fileName: String,
        views: (AppCompatActivity) -> List<View>,
    ) {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val width = activity.dp(CARD_WIDTH_DP)
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(activity.dp(PADDING_DP), activity.dp(PADDING_DP), activity.dp(PADDING_DP), activity.dp(PADDING_DP))
        val background = TypedValue().also { activity.theme.resolveAttribute(android.R.attr.colorBackground, it, true) }
        card.setBackgroundColor(background.data)
        views(activity).forEach { card.addView(it) }
        val frame = FrameLayout(activity)
        frame.addView(card, FrameLayout.LayoutParams(width, LayoutParams.WRAP_CONTENT))
        activity.setContentView(frame)
        card.captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun AppCompatActivity.dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    private fun stackedWeek(colors: List<Int>): BarChart {
        val days =
            listOf(
                listOf(0, 1, 1, 0, 0),
                listOf(0, 0, 1, 0, 0),
                listOf(0, 0, 1, 0, 0),
                listOf(1, 0, 1, 1, 0),
                listOf(0, 1, 2, 0, 1),
                listOf(0, 0, 1, 1, 0),
                listOf(0, 0, 0, 0, 0),
            )
        val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val bars =
            days.mapIndexed { day, counts ->
                Bar(
                    segments = counts.mapIndexed { difficulty, count -> BarSegment(count, colors[difficulty]) },
                    label = labels[day],
                    strongLabel = day == 5,
                    value = null,
                    description = labels[day],
                )
            }
        return BarChart(bars, showAxis = true)
    }

    private fun december(): CalendarMonth {
        val month = YearMonth.of(2026, 12)
        val missed = setOf(6, 13, 19, 20)
        return CalendarMonth(
            month = month,
            firstDayOfWeek = DayOfWeek.MONDAY,
            solved = (1..26).filterNot { it in missed }.map(month::atDay).toSet(),
            today = LocalDate.of(2026, 12, 26),
        )
    }

    private fun captureBars(
        fileName: String,
        colors: List<Int>,
    ) = capture(fileName) { activity -> listOf(BarChartView(activity).apply { chart = stackedWeek(colors) }) }

    private fun captureCalendar(fileName: String) =
        capture(fileName) { activity -> listOf(MonthCalendarView(activity).apply { month = december() }) }

    private fun AppCompatActivity.sized(
        view: View,
        width: Float,
        height: Float,
    ): View = view.also { it.layoutParams = LinearLayout.LayoutParams(dp(width), dp(height)).apply { bottomMargin = dp(PADDING_DP) } }

    private fun AppCompatActivity.ringViews(colors: List<Int>): List<View> {
        val donut = RingView(this)
        donut.slices = listOf(40, 66, 97, 35, 10).mapIndexed { difficulty, count -> RingSlice(count, colors[difficulty]) }
        donut.whole = 248
        val attributes =
            Robolectric
                .buildAttributeSet()
                .addAttribute(R.attr.ringWidth, "7dp")
                .addAttribute(R.attr.ringRoundEnds, "true")
                .build()
        val small = RingView(this, attributes)
        small.slices = listOf(RingSlice(38, getColor(R.color.primary_color_themed)))
        small.whole = 100
        return listOf(sized(donut, DONUT_DP, DONUT_DP), sized(small, SMALL_RING_DP, SMALL_RING_DP))
    }

    private fun AppCompatActivity.lineViews(colors: List<Int>): List<View> {
        val trend = SparklineView(this)
        trend.values = listOf(60, 50, 55, 46, 48, 41, 43, 36)
        trend.lineColor = colors.first()
        val filled = SparklineView(this, Robolectric.buildAttributeSet().addAttribute(R.attr.filled, "true").build())
        filled.values = listOf(42, 45, 44, 50, 55, 53, 58, 64)
        return listOf(sized(trend, ROW_LINE_WIDTH_DP, ROW_LINE_HEIGHT_DP), sized(filled, CARD_LINE_WIDTH_DP, CARD_LINE_HEIGHT_DP))
    }

    @Test
    fun chart_ring() = capture("chart_ring.png") { it.ringViews(LIGHT) }

    @Test
    @Config(qualifiers = "+night")
    fun chart_ring_dark() = capture("chart_ring_dark.png") { it.ringViews(DARK) }

    @Test
    fun chart_line() = capture("chart_line.png") { it.lineViews(LIGHT) }

    @Test
    @Config(qualifiers = "+night")
    fun chart_line_dark() = capture("chart_line_dark.png") { it.lineViews(DARK) }

    @Test
    fun chart_bars_stacked() = captureBars("chart_bars_stacked.png", LIGHT)

    @Test
    @Config(qualifiers = "+night")
    fun chart_bars_stacked_dark() = captureBars("chart_bars_stacked_dark.png", DARK)

    @Test
    fun chart_calendar() = captureCalendar("chart_calendar.png")

    @Test
    @Config(qualifiers = "+night")
    fun chart_calendar_dark() = captureCalendar("chart_calendar_dark.png")
}
