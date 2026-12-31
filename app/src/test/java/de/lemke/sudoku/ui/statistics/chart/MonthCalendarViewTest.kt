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

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import de.lemke.commonutils.R as commonutilsR
import de.lemke.commonutils.android.R as commonutilsAndroidR

private const val COLUMN = 100
private const val WIDTH = 7 * COLUMN
private const val FRAME_MILLIS = 16L
private const val FRAMES_TO_A_SMALL_DISC = 4

private val DECEMBER = YearMonth.of(2026, 12)

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "en-rUS")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MonthCalendarViewTest {
    private val context =
        ApplicationProvider.getApplicationContext<Application>().let { ContextThemeWrapper(it, it.applicationInfo.theme) }

    private fun month(
        firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
        month: YearMonth = DECEMBER,
    ) = CalendarMonth(
        month = month,
        firstDayOfWeek = firstDayOfWeek,
        solved = setOf(LocalDate.of(2026, 12, 6), LocalDate.of(2026, 12, 26)),
        today = LocalDate.of(2026, 12, 26),
    )

    private fun MonthCalendarView.layOut() {
        measure(MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun view(month: CalendarMonth) =
        MonthCalendarView(context).also {
            it.month = month
            it.layOut()
        }

    private fun MonthCalendarView.node(day: Int): AccessibilityNodeInfo =
        checkNotNull(accessibilityNodeProvider.createAccessibilityNodeInfo(day - 1))

    private fun MonthCalendarView.bounds(day: Int): Rect {
        val bounds = Rect()
        @Suppress("DEPRECATION")
        node(day).getBoundsInParent(bounds)
        return bounds
    }

    private fun MonthCalendarView.column(day: Int) = bounds(day).centerX() / COLUMN

    /** The number of rows, from the height of one row and the bottom of the last day. */
    private fun MonthCalendarView.rows(): Int {
        val first = bounds(1)
        return (bounds(31).top - first.top) / first.height() + 1
    }

    @Test
    fun `puts the first of December 2026 into the second column of a week from Monday`() {
        val view = view(month())

        view.column(1) shouldBe 1
        view.rows() shouldBe 5
    }

    @Test
    fun `puts it into the third column of a week from Sunday`() {
        view(month(DayOfWeek.SUNDAY)).column(1) shouldBe 2
    }

    @Test
    fun `gives every day one TalkBack entry that says its state`() {
        val view = view(month())

        view.node(26).contentDescription.toString() shouldBe "December 26, solved, today"
        view.node(5).contentDescription.toString() shouldBe "December 5, not solved"
        view.node(31).contentDescription.toString() shouldBe "December 31"
        view.node(32).contentDescription.toString() shouldBe ""
    }

    @Test
    fun `says that an open today is today`() {
        val view = view(month().copy(solved = emptySet()))

        view.node(26).contentDescription.toString() shouldBe "December 26, not solved, today"
    }

    @Test
    fun `grows with the number of rows`() {
        val february = view(month(month = YearMonth.of(2027, 2)))
        val december = view(month())
        val row = december.bounds(1).height()

        december.height shouldBe february.height + row
    }

    @Test
    fun `asks for no new layout for the month it shows`() {
        val view = view(month())

        view.month = month()

        view.isLayoutRequested shouldBe false
    }

    @Test
    fun `focuses the day under the finger of an explore-by-touch user`() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        val view = view(month())
        FrameLayout(context).addView(view)
        val day = view.bounds(1)
        val event =
            MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_HOVER_ENTER, day.exactCenterX(), day.exactCenterY(), 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }

        view.dispatchGenericMotionEvent(event) shouldBe true
        event.setLocation(day.exactCenterX(), 0f)
        view.dispatchGenericMotionEvent(event) shouldBe false
    }

    @Test
    fun `follows a new month`() {
        val view = view(month())

        view.month = view.month?.copy(month = YearMonth.of(2026, 11))

        view.node(1).contentDescription.toString() shouldBe "November 1, not solved"
    }

    @Test
    fun `draws nothing without a month`() {
        val view = MonthCalendarView(context)
        view.layOut()
        val bitmap = Bitmap.createBitmap(WIDTH, WIDTH, Bitmap.Config.ARGB_8888)

        view.draw(Canvas(bitmap))

        bitmap.sameAs(Bitmap.createBitmap(WIDTH, WIDTH, Bitmap.Config.ARGB_8888)) shouldBe true
    }

    private fun MonthCalendarView.pixelsOfDay(
        day: Int,
        color: Int,
    ): Int {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        val cell = bounds(day)
        return (cell.left until cell.right).sumOf { x -> (cell.top until cell.bottom).count { bitmap.getPixel(x, it) == color } }
    }

    @Test
    @Config(qualifiers = "en-rUS-night-xhdpi")
    fun `draws the digit of a solved day like a normal one until its disc covers it`() {
        val normal = context.getColor(commonutilsAndroidR.color.commonutils_secondary_text_icon_color)
        context.theme.applyStyle(commonutilsR.style.ThemeOverlay_CommonUtils_BlackOnPrimary, true)
        val onAccent = Color.BLACK
        val grown = view(month())
        val waiting = view(month())

        waiting.growWhenShown({ true }) {}

        waiting.pixelsOfDay(6, normal) shouldBeGreaterThan 0
        waiting.pixelsOfDay(6, onAccent) shouldBe 0
        grown.pixelsOfDay(6, onAccent) shouldBeGreaterThan 0
        grown.pixelsOfDay(6, normal) shouldBe 0
    }

    @Test
    @Config(qualifiers = "en-rUS-xhdpi")
    fun `draws the digit of a solved day white on the light accent`() {
        context.theme.applyStyle(commonutilsR.style.ThemeOverlay_CommonUtils_WhiteOnPrimary, true)

        view(month()).pixelsOfDay(6, Color.WHITE) shouldBeGreaterThan 0
    }

    private fun MonthCalendarView.numbersDrawn(): List<String> {
        val numbers = mutableListOf<String>()
        val canvas =
            object : Canvas(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)) {
                override fun drawText(
                    text: String,
                    x: Float,
                    y: Float,
                    paint: Paint,
                ) {
                    numbers += text
                }
            }
        draw(canvas)
        return numbers
    }

    @Test
    fun `draws the number of a solved day once while its disc is absent or full`() {
        val grown = view(month())
        val waiting = view(month())

        waiting.growWhenShown({ true }) {}

        grown.numbersDrawn().count { it == "6" } shouldBe 1
        waiting.numbersDrawn().count { it == "6" } shouldBe 1
    }

    @Test
    @Config(qualifiers = "en-rUS-night-xhdpi")
    fun `shows both colors of the number while the disc of a solved day grows`() {
        context.theme.applyStyle(commonutilsR.style.ThemeOverlay_CommonUtils_BlackOnPrimary, true)
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MILLIS))
        val view = view(month())

        view.grow()
        repeat(FRAMES_TO_A_SMALL_DISC) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MILLIS)) }

        view.pixelsOfDay(6, context.getColor(commonutilsAndroidR.color.commonutils_secondary_text_icon_color)) shouldBeGreaterThan 0
        view.pixelsOfDay(6, Color.BLACK) shouldBeGreaterThan 0
    }

    @Test
    fun `fills a solved day with the accent color`() {
        val view = view(month())
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val solved = view.bounds(26)
        val open = view.bounds(5)
        val inDisc = solved.width() / 8

        bitmap.getPixel(solved.centerX() - inDisc, solved.centerY()) shouldBe context.getColor(R.color.primary_color_themed)
        bitmap.getPixel(open.centerX() - inDisc, open.centerY()) shouldBe 0
    }
}
