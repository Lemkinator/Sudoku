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
import android.view.View.MeasureSpec
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WIDTH = 200
private const val HEIGHT = 100

@RunWith(RobolectricTestRunner::class)
// xxhdpi: a density of 3, so 3 dp are 9 px.
@Config(application = Application::class, sdk = [36], qualifiers = "xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SparklineViewTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun SparklineView.layOut() {
        measure(MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(HEIGHT, MeasureSpec.EXACTLY))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun line(
        vararg values: Int,
        view: SparklineView = SparklineView(context),
    ) = view.also {
        it.values = values.toList()
        it.lineColor = Color.RED
        it.layOut()
    }

    private fun SparklineView.bitmap(): Bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private val blank = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)

    @Test
    fun `draws nothing for fewer than two values`() {
        line().bitmap().sameAs(blank) shouldBe true
        line(5).bitmap().sameAs(blank) shouldBe true
    }

    @Test
    fun `lays equal values into the middle row`() {
        val bitmap = line(7, 7, 7).bitmap()

        bitmap.getPixel(WIDTH / 2, HEIGHT / 2) shouldBe Color.RED
        bitmap.getPixel(WIDTH / 2, HEIGHT / 4) shouldBe Color.TRANSPARENT
    }

    @Test
    fun `marks the last value with a dot, a higher one higher`() {
        val bitmap = line(0, 10).bitmap()

        // The dot's center is 9 px from the end and 12 px from the top, its radius 9 px.
        bitmap.getPixel(WIDTH - 9, 5) shouldBe Color.RED
        bitmap.getPixel(9, HEIGHT - 12) shouldBe Color.RED
        bitmap.getPixel(9, 5) shouldBe Color.TRANSPARENT
    }

    @Test
    fun `fills below the line only when the layout asks for it`() {
        val attributes = Robolectric.buildAttributeSet().addAttribute(R.attr.filled, "true").build()
        val below = HEIGHT - 5

        line(5, 5, view = SparklineView(context, attributes)).bitmap().getPixel(WIDTH / 2, below) shouldNotBe Color.TRANSPARENT
        line(5, 5).bitmap().getPixel(WIDTH / 2, below) shouldBe Color.TRANSPARENT
    }

    @Test
    fun `has the size of a row trend unless the layout sets one`() {
        val view = SparklineView(context)
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)

        view.measure(unspecified, unspecified)

        view.measuredWidth shouldBe 180
        view.measuredHeight shouldBe 66
    }
}
