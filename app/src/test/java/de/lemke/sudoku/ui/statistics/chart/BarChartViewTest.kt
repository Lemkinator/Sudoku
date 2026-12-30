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

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.View.MeasureSpec
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import java.time.Duration
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WIDTH = 800
private const val VIEWPORT = 200
private const val SLIVER = 50

private class DrawnText(val text: String, val left: Float, val right: Float, val baseline: Float)

private class TextRecorder(bitmap: Bitmap) : Canvas(bitmap) {
    val texts = mutableListOf<DrawnText>()

    override fun drawText(
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
    ) {
        val width = paint.measureText(text)
        val left = if (paint.textAlign == Paint.Align.RIGHT) x - width else x - width / 2
        texts += DrawnText(text, left, left + width, y)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BarChartViewTest {
    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun bar(
        count: Int,
        label: String? = null,
        value: String? = null,
        description: String = "",
        strong: Boolean = false,
    ) = Bar(listOf(BarSegment(count, Color.RED)), label, strong, value, description)

    private fun week(showAxis: Boolean = true) =
        BarChart(listOf(2, 4, 0, 1, 1, 1, 1).mapIndexed { day, count -> bar(count, description = "day $day") }, showAxis)

    private fun BarChartView.layOut() {
        measure(MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun view(chart: BarChart) =
        BarChartView(ApplicationProvider.getApplicationContext()).also {
            it.chart = chart
            it.layOut()
        }

    private fun BarChartView.redPixels(): Int {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.count { it == Color.RED }
    }

    private fun BarChartView.drawnTexts(): List<DrawnText> =
        TextRecorder(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)).also(::draw).texts

    private fun BarChartView.node(id: Int): AccessibilityNodeInfo? = accessibilityNodeProvider.createAccessibilityNodeInfo(id)

    private fun idle(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    @Test
    fun `draws nothing without a chart`() {
        val view = BarChartView(ApplicationProvider.getApplicationContext())
        view.layOut()
        view.layout(0, 0, WIDTH, 100)

        view.drawnTexts() shouldBe emptyList()
        view.redPixels() shouldBe 0
    }

    @Test
    fun `draws nothing before it has a width`() {
        val view = BarChartView(ApplicationProvider.getApplicationContext())
        view.chart = week()

        TextRecorder(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)).also(view::draw).texts shouldBe emptyList()
    }

    @Test
    fun `keeps the axis of a chart without bars`() {
        view(BarChart(emptyList(), showAxis = true)).drawnTexts().map { it.text } shouldBe listOf("0", "1", "2")
    }

    @Test
    fun `asks for no new layout for the data it shows`() {
        val view = view(week())

        view.chart = week()

        view.isLayoutRequested.shouldBeFalse()
    }

    @Test
    fun `follows a change of the chart it shows`() {
        val view = view(week())

        view.chart = week(showAxis = false)

        view.drawnTexts() shouldBe emptyList()
        view.redPixels() shouldBeGreaterThan 0
    }

    @Test
    fun `numbers the axis at the end side`() {
        view(week()).drawnTexts().map { it.text } shouldBe listOf("0", "2", "4")
    }

    @Test
    fun `adds room for labels and values to the plot height`() {
        val plain = view(BarChart(listOf(bar(1)), showAxis = false))
        val labelled = view(BarChart(listOf(bar(1, label = "0", value = "1")), showAxis = false))

        labelled.height shouldBeGreaterThan plain.height
    }

    @Test
    fun `takes the plot height of the layout`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val attrs = Robolectric.buildAttributeSet().addAttribute(R.attr.plotHeight, "300px").build()
        val view = BarChartView(context, attrs)
        view.chart = BarChart(listOf(bar(1)), showAxis = false)
        view.layOut()

        view.height shouldBe 303
    }

    @Test
    fun `writes the value above its bar and the label below`() {
        val view = view(BarChart(listOf(bar(3, label = "zero", value = "178"), bar(0, label = "one", value = "0")), showAxis = false))

        val texts = view.drawnTexts().associateBy { it.text }

        texts.keys shouldBe setOf("178", "0", "zero", "one")
        (texts.getValue("178").baseline < texts.getValue("0").baseline).shouldBeTrue()
        (texts.getValue("0").baseline < texts.getValue("one").baseline).shouldBeTrue()
    }

    @Test
    fun `writes the value of a stacked bar above its highest part`() {
        val segments = listOf(BarSegment(1, Color.RED), BarSegment(1, Color.BLUE))
        val stacked = Bar(segments, label = null, strongLabel = false, value = "stacked", description = "")
        val single = bar(1, value = "single")

        val texts = view(BarChart(listOf(stacked, single), showAxis = false)).drawnTexts().associateBy { it.text }

        (texts.getValue("stacked").baseline < texts.getValue("single").baseline).shouldBeTrue()
    }

    @Test
    fun `skips labels that would touch the last drawn one at twice the font size`() {
        RuntimeEnvironment.setFontScale(2f)
        val days = (1..31).map { bar(1, label = "$it.", strong = it == 1) }

        val drawn = view(BarChart(days, showAxis = true)).drawnTexts().filter { it.text.endsWith(".") }

        drawn.first().text shouldBe "1."
        drawn.map { it.text } shouldNotContain "2."
        drawn.zipWithNext().all { (left, right) -> left.right < right.left }.shouldBeTrue()
    }

    @Test
    fun `keeps the outer labels inside the view`() {
        val bars = List(24) { bar(1, label = if (it == 0 || it == 23) "00:00 o'clock" else null) }

        val drawn = view(BarChart(bars, showAxis = false)).drawnTexts()

        drawn.first().left shouldBe 0f
        drawn.last().right shouldBe WIDTH.toFloat()
    }

    @Test
    fun `gives every bar one TalkBack entry with its description`() {
        val view = view(week())

        (0..6).map { view.node(it)?.contentDescription.toString() } shouldBe (0..6).map { "day $it" }
    }

    @Test
    fun `answers a request for a bar that is gone with an empty entry`() {
        val node = checkNotNull(view(week()).node(30))
        val bounds = Rect()
        @Suppress("DEPRECATION")
        node.getBoundsInParent(bounds)

        node.contentDescription.toString() shouldBe ""
        bounds.isEmpty.shouldBeTrue()
    }

    @Test
    fun `focuses the bar under the finger of an explore-by-touch user`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val manager = context.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        val view = view(week())
        FrameLayout(context).addView(view)
        val middle = view.height / 2f

        fun focusesBarAt(
            x: Float,
            y: Float,
        ) = view.dispatchGenericMotionEvent(hover(x, y))

        focusesBarAt(1f, middle).shouldBeTrue()
        focusesBarAt(-1f, middle).shouldBeFalse()
        focusesBarAt(WIDTH - 1f, middle).shouldBeFalse()
        focusesBarAt(1f, 0f).shouldBeFalse()
        focusesBarAt(1f, view.height - 0.5f).shouldBeFalse()
    }

    private fun hover(
        x: Float,
        y: Float,
    ): MotionEvent = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_HOVER_ENTER, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }

    @Test
    fun `lists all bars as its parts`() {
        view(week()).node(View.NO_ID)?.childCount shouldBe 7
    }

    @Test
    fun `offers no click on a bar`() {
        val view = view(week())

        view.accessibilityNodeProvider.performAction(0, AccessibilityNodeInfo.ACTION_CLICK, null) shouldBe false
    }

    @Test
    fun `grows the bars from nothing to their full height`() {
        val activity = activity()
        val view = BarChartView(activity)
        view.chart = week(showAxis = false)
        activity.setContentView(view)
        idle(0)
        val full = view.redPixels()

        view.grow()
        view.redPixels() shouldBe 0
        idle(1000)

        view.redPixels() shouldBe full
        full shouldBeGreaterThan 0
    }

    @Test
    fun `grows a chart taller than three viewports once it fills the viewport`() {
        val activity = activity()
        val attrs = Robolectric.buildAttributeSet().addAttribute(R.attr.plotHeight, "900px").build()
        val view = BarChartView(activity, attrs)
        view.chart = week(showAxis = false)
        val column = LinearLayout(activity)
        column.orientation = LinearLayout.VERTICAL
        column.addView(View(activity), WIDTH, VIEWPORT)
        column.addView(view)
        column.addView(View(activity), WIDTH, VIEWPORT)
        val page = NestedScrollView(activity)
        page.addView(column)
        activity.setContentView(page, FrameLayout.LayoutParams(WIDTH, VIEWPORT))
        idle(0)
        view.height shouldBeGreaterThan 3 * VIEWPORT
        val full = view.redPixels()
        var shown = false

        fun scrollAndDraw(y: Int) {
            page.scrollTo(0, y)
            page.requestLayout()
            idle(1000)
        }

        view.growWhenShown({ true }) { shown = true }
        scrollAndDraw(SLIVER)

        shown.shouldBeFalse()
        view.redPixels() shouldBe 0

        scrollAndDraw(view.bottom - SLIVER)

        shown.shouldBeFalse()
        view.redPixels() shouldBe 0

        scrollAndDraw(view.top + SLIVER)

        shown.shouldBeTrue()
        view.redPixels() shouldBe full
        full shouldBeGreaterThan 0
    }

    @Test
    fun `stops growing when it leaves the window`() {
        val activity = activity()
        val frame = FrameLayout(activity)
        val view = BarChartView(activity)
        view.chart = week(showAxis = false)
        frame.addView(view)
        activity.setContentView(frame)
        idle(0)
        val full = view.redPixels()
        view.grow()

        frame.removeView(view)

        view.redPixels() shouldBe full
    }

    @Test
    fun `shows the entries of new data`() {
        val view = view(week())

        view.chart = BarChart(listOf(bar(1, description = "new")), showAxis = true)

        view.node(0)?.contentDescription.toString() shouldBe "new"
        view.drawnTexts().map { it.text } shouldContain "2"
    }
}
