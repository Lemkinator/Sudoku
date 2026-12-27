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
import android.os.Looper
import android.util.AttributeSet
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.time.Duration
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SIDE = 300
private const val STROKE = 40

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RingViewTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun attributes(roundEnds: Boolean = false): AttributeSet =
        Robolectric
            .buildAttributeSet()
            .addAttribute(R.attr.ringWidth, "${STROKE}px")
            .addAttribute(R.attr.ringTrack, "#FF000000")
            .addAttribute(R.attr.ringRoundEnds, roundEnds.toString())
            .build()

    private fun RingView.layOut() {
        val spec = MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY)
        measure(spec, spec)
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun ring(
        whole: Int,
        vararg slices: RingSlice,
        roundEnds: Boolean = false,
    ) = RingView(context, attributes(roundEnds)).also {
        it.slices = slices.toList()
        it.whole = whole
        it.layOut()
    }

    private fun RingView.bitmap(): Bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    /** The color in the middle of the ring, [degrees] clockwise from 12 o'clock. */
    private fun RingView.colorAt(degrees: Double): Int {
        val radius = (SIDE - STROKE) / 2.0
        val angle = Math.toRadians(degrees)
        return bitmap().getPixel((SIDE / 2 + radius * sin(angle)).roundToInt(), (SIDE / 2 - radius * cos(angle)).roundToInt())
    }

    @Test
    fun `starts the first slice at 12 o'clock`() {
        val view = ring(4, RingSlice(1, Color.RED), RingSlice(3, Color.BLUE))

        view.colorAt(10.0) shouldBe Color.RED
        view.colorAt(180.0) shouldBe Color.BLUE
        view.colorAt(89.0) shouldBe Color.TRANSPARENT
    }

    @Test
    fun `closes the ring for one slice of all`() {
        val view = ring(5, RingSlice(5, Color.RED), RingSlice(0, Color.BLUE))

        view.colorAt(359.8) shouldBe Color.RED
        view.colorAt(180.0) shouldBe Color.RED
    }

    @Test
    fun `shows only the track for nothing of nothing`() {
        val view = ring(0, RingSlice(0, Color.RED))

        view.colorAt(10.0) shouldBe Color.BLACK
        view.colorAt(200.0) shouldBe Color.BLACK
    }

    @Test
    fun `shows the track behind the rest of a part`() {
        val view = ring(4, RingSlice(1, Color.RED))

        view.colorAt(45.0) shouldBe Color.RED
        view.colorAt(200.0) shouldBe Color.BLACK
    }

    @Test
    fun `keeps a count of 1 in 1000 visible`() {
        ring(1000, RingSlice(1, Color.RED)).colorAt(0.5) shouldBe Color.RED
        ring(1000, RingSlice(999, Color.BLUE), RingSlice(1, Color.RED)).colorAt(356.5) shouldBe Color.RED
    }

    @Test
    fun `keeps a tiny first slice clear of the next one`() {
        val view = ring(1000, RingSlice(1, Color.RED), RingSlice(999, Color.BLUE))

        view.colorAt(0.5) shouldBe Color.RED
        view.colorAt(10.0) shouldBe Color.BLUE
    }

    @Test
    fun `keeps a tiny slice in the middle clear of the next one`() {
        val view = ring(1000, RingSlice(500, Color.BLUE), RingSlice(1, Color.RED), RingSlice(499, Color.GREEN))

        // The blue slice gives up its share of the room, so the red one starts at 178.2 degrees.
        view.colorAt(178.7) shouldBe Color.RED
        view.colorAt(200.0) shouldBe Color.GREEN
    }

    @Test
    fun `keeps its slices when it gets its size later`() {
        val view = RingView(context, attributes())
        view.slices = listOf(RingSlice(1, Color.RED))
        view.whole = 1

        view.layOut()

        view.colorAt(180.0) shouldBe Color.RED
    }

    @Test
    fun `follows a new whole`() {
        val view = ring(1, RingSlice(1, Color.RED))

        view.whole *= 2

        view.colorAt(90.0) shouldBe Color.RED
        view.colorAt(270.0) shouldBe Color.BLACK
    }

    @Test
    fun `rounds the ends only when the layout asks for it`() {
        val justBefore = 355.0

        ring(4, RingSlice(1, Color.RED), roundEnds = true).colorAt(justBefore) shouldBe Color.RED
        ring(4, RingSlice(1, Color.RED)).colorAt(justBefore) shouldBe Color.BLACK
    }

    @Test
    fun `uses the statistics track color without a layout`() {
        val view = RingView(context)
        view.layOut()

        view.bitmap().getPixel(SIDE / 2, 5) shouldBe context.getColor(R.color.statistics_track)
    }

    @Test
    fun `stays square and draws nothing without room for its stroke`() {
        val view = RingView(context, attributes())
        view.measure(MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        view.measuredHeight shouldBe SIDE
        view.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        view.measuredWidth shouldBe 0
        view.layout(0, 0, STROKE, STROKE)
        val bitmap = Bitmap.createBitmap(STROKE, STROKE, Bitmap.Config.ARGB_8888)

        view.draw(Canvas(bitmap))

        bitmap.getPixel(STROKE / 2, 1) shouldBe Color.TRANSPARENT
    }

    @Test
    fun `takes the shorter side`() {
        val view = RingView(context)
        val short = MeasureSpec.makeMeasureSpec(STROKE, MeasureSpec.EXACTLY)
        val long = MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY)

        view.measure(long, short)
        view.measuredWidth shouldBe STROKE
        view.measure(short, long)
        view.measuredHeight shouldBe STROKE
    }

    @Test
    fun `sweeps the slices from nothing`() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = RingView(activity, attributes())
        view.slices = listOf(RingSlice(1, Color.RED))
        view.whole = 1
        activity.setContentView(FrameLayout(activity).apply { addView(view, FrameLayout.LayoutParams(SIDE, SIDE)) })
        shadowOf(Looper.getMainLooper()).idle()

        view.grow()
        view.colorAt(180.0) shouldNotBe Color.RED
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

        view.colorAt(180.0) shouldBe Color.RED
    }
}
