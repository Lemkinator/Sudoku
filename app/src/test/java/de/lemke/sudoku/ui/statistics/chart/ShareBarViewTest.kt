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
import android.view.View
import android.view.View.MeasureSpec
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val WIDTH = 100
private const val HEIGHT = 8

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareBarViewTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val accent = context.getColor(R.color.primary_color_themed)

    private fun bar(fill: ShareFill) =
        ShareBarView(context).also {
            it.fill = fill
            it.measure(MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(HEIGHT, MeasureSpec.EXACTLY))
            it.layout(0, 0, WIDTH, HEIGHT)
        }

    private fun ShareBarView.pixel(x: Int): Int {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        return bitmap.getPixel(x, HEIGHT / 2)
    }

    @Test
    fun `draws its part in the accent color over the share behind it and the track`() {
        val view = bar(ShareFill(part = 25, max = 100, behind = 60))

        view.pixel(10) shouldBe accent
        val behind = view.pixel(40)
        val track = view.pixel(80)
        (behind == accent) shouldBe false
        (behind == track) shouldBe false
    }

    @Test
    fun `draws only the track for a share of nothing`() {
        val view = bar(ShareFill(part = 0, max = 100))

        view.pixel(2) shouldBe view.pixel(80)
    }

    @Test
    fun `asks for no more than its minimum width where the parent leaves the width open`() {
        val view = ShareBarView(context)
        view.minimumWidth = WIDTH

        view.measure(
            MeasureSpec.makeMeasureSpec(3 * WIDTH, MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(HEIGHT, MeasureSpec.EXACTLY),
        )

        view.measuredWidth shouldBe WIDTH
    }

    @Test
    fun `fills from the right edge of a right-to-left layout`() {
        val view = bar(ShareFill(part = 25, max = 100))
        view.layoutDirection = View.LAYOUT_DIRECTION_RTL

        view.pixel(90) shouldBe accent
        (view.pixel(10) == accent) shouldBe false
    }
}
