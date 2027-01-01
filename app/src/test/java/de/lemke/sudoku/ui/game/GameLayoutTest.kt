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

package de.lemke.sudoku.ui.game

import android.app.Application
import android.content.Context
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup.LayoutParams
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class GameLayoutTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun layout(
        layout: GameLayout,
        width: Int,
        height: Int,
    ) {
        layout.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        layout.layout(0, 0, width, height)
    }

    private fun GameLayout.with(controlsParams: LayoutParams): Pair<View, View> {
        val board = View(context)
        val controls = View(context)
        addView(board, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(controls, controlsParams)
        return board to controls
    }

    private fun View.bounds() = listOf(left, top, right, bottom)

    @Test
    fun `controls sit on the bottom edge by default`() {
        val layout = GameLayout(context)
        val (board, controls) = layout.with(LayoutParams(LayoutParams.MATCH_PARENT, 200))

        layout(layout, 500, 1000)

        board.bounds() shouldBe listOf(0, 150, 500, 650)
        controls.bounds() shouldBe listOf(0, 800, 500, 1000)
    }

    @Test
    fun `controls of a fixed width sit on the end edge`() {
        val attributes = Robolectric.buildAttributeSet().addAttribute(R.attr.controlsPosition, "end").build()
        val layout = GameLayout(context, attributes)
        val (board, controls) = layout.with(LayoutParams(320, LayoutParams.MATCH_PARENT))

        layout(layout, 1000, 600)

        board.bounds() shouldBe listOf(40, 0, 640, 600)
        controls.bounds() shouldBe listOf(680, 0, 1000, 600)
    }

    @Test
    fun `controls of a fixed width sit on the left edge in a right to left layout`() {
        val attributes = Robolectric.buildAttributeSet().addAttribute(R.attr.controlsPosition, "end").build()
        val layout = GameLayout(context, attributes)
        layout.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val (board, controls) = layout.with(LayoutParams(320, LayoutParams.MATCH_PARENT))

        layout(layout, 1000, 600)

        board.bounds() shouldBe listOf(360, 0, 960, 600)
        controls.bounds() shouldBe listOf(0, 0, 320, 600)
    }

    private class TallView(
        context: Context,
        private val desired: Int = 5000,
    ) : View(context) {
        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) = setMeasuredDimension(resolveSize(desired, widthMeasureSpec), resolveSize(desired, heightMeasureSpec))
    }

    @Test
    fun `scrolling controls below the board leave half the board side`() {
        val attributes = Robolectric.buildAttributeSet().addAttribute(R.attr.controlsScroll, "true").build()
        val layout = GameLayout(context, attributes)
        val board = View(context)
        val controls = TallView(context)
        layout.addView(board, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        layout.addView(controls, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        layout(layout, 500, 1000)

        board.bounds() shouldBe listOf(125, 0, 375, 250)
        controls.bounds() shouldBe listOf(0, 250, 500, 1000)
    }

    @Test
    fun `scrolling controls at the end leave half the board side`() {
        val attributes =
            Robolectric
                .buildAttributeSet()
                .addAttribute(R.attr.controlsPosition, "end")
                .addAttribute(R.attr.controlsScroll, "true")
                .build()
        val layout = GameLayout(context, attributes)
        val board = View(context)
        val controls = TallView(context)
        layout.addView(board, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        layout.addView(controls, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))

        layout(layout, 1000, 600)

        board.bounds() shouldBe listOf(0, 150, 300, 450)
        controls.bounds() shouldBe listOf(300, 0, 1000, 600)
    }

    @Test
    fun `scrolling controls of a fixed width shrink to leave half the board side`() {
        val attributes =
            Robolectric
                .buildAttributeSet()
                .addAttribute(R.attr.controlsPosition, "end")
                .addAttribute(R.attr.controlsScroll, "true")
                .build()
        val layout = GameLayout(context, attributes)
        val (board, controls) = layout.with(LayoutParams(320, LayoutParams.MATCH_PARENT))

        layout(layout, 500, 400)

        board.bounds() shouldBe listOf(0, 100, 200, 300)
        controls.bounds() shouldBe listOf(200, 0, 500, 400)
    }

    @Test
    fun `scrolling controls of a fixed width that fits keep their width`() {
        val attributes =
            Robolectric
                .buildAttributeSet()
                .addAttribute(R.attr.controlsPosition, "end")
                .addAttribute(R.attr.controlsScroll, "true")
                .build()
        val layout = GameLayout(context, attributes)
        val (board, controls) = layout.with(LayoutParams(320, LayoutParams.MATCH_PARENT))

        layout(layout, 1000, 600)

        board.bounds() shouldBe listOf(40, 0, 640, 600)
        controls.bounds() shouldBe listOf(680, 0, 1000, 600)
    }

    @Test
    fun `scrolling controls below the board clamp a fixed height to leave half the board side`() {
        val attributes = Robolectric.buildAttributeSet().addAttribute(R.attr.controlsScroll, "true").build()
        val layout = GameLayout(context, attributes)
        val (_, controls) = layout.with(LayoutParams(LayoutParams.MATCH_PARENT, 900))

        layout(layout, 500, 1000)

        controls.bounds() shouldBe listOf(0, 250, 500, 1000)
    }

    @Test
    fun `fixed controls below the board stay whole and the board shrinks`() {
        val layout = GameLayout(context)
        val board = View(context)
        val controls = TallView(context, desired = 800)
        layout.addView(board, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        layout.addView(controls, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        layout(layout, 500, 1000)

        board.bounds() shouldBe listOf(150, 0, 350, 200)
        controls.bounds() shouldBe listOf(0, 200, 500, 1000)
    }

    @Test
    fun `fixed controls at the end stay whole and the board shrinks`() {
        val attributes = Robolectric.buildAttributeSet().addAttribute(R.attr.controlsPosition, "end").build()
        val layout = GameLayout(context, attributes)
        val board = View(context)
        val controls = TallView(context, desired = 800)
        layout.addView(board, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        layout.addView(controls, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))

        layout(layout, 1000, 600)

        board.bounds() shouldBe listOf(0, 200, 200, 400)
        controls.bounds() shouldBe listOf(200, 0, 1000, 600)
    }

    private fun GameLayout.withPanel(desired: Int = 0): View =
        TallView(context, desired).also { addView(it, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }

    private fun atEnd() = GameLayout(context, Robolectric.buildAttributeSet().addAttribute(R.attr.controlsPosition, "end").build())

    @Test
    @Config(qualifiers = "+mdpi")
    fun `a short panel covers the controls and moves nothing`() {
        val layout = GameLayout(context)
        val (board, controls) = layout.with(LayoutParams(LayoutParams.MATCH_PARENT, 200))
        val panel = layout.withPanel(desired = 50)

        layout(layout, 500, 1000)

        board.bounds() shouldBe listOf(0, 150, 500, 650)
        controls.bounds() shouldBe listOf(0, 800, 500, 1000)
        panel.bounds() shouldBe listOf(0, 800, 500, 1000)
    }

    @Test
    @Config(qualifiers = "+mdpi")
    fun `a taller panel grows towards the board`() {
        val layout = GameLayout(context)
        layout.with(LayoutParams(LayoutParams.MATCH_PARENT, 200))
        val panel = layout.withPanel(desired = 280)

        layout(layout, 500, 1000)

        panel.bounds() shouldBe listOf(0, 720, 500, 1000)
    }

    @Test
    @Config(qualifiers = "+mdpi")
    fun `a panel with a long text ends at the margin below the board`() {
        val layout = GameLayout(context)
        val (board, _) = layout.with(LayoutParams(LayoutParams.MATCH_PARENT, 200))
        val panel = layout.withPanel(desired = 5000)

        layout(layout, 500, 1000)

        board.bounds() shouldBe listOf(0, 150, 500, 650)
        panel.bounds() shouldBe listOf(0, 660, 500, 1000)
    }

    @Test
    @Config(qualifiers = "+mdpi")
    fun `a panel at the end is wider than narrow controls`() {
        val layout = atEnd()
        val (board, controls) = layout.with(LayoutParams(100, LayoutParams.MATCH_PARENT))
        val panel = layout.withPanel()

        layout(layout, 1200, 600)

        board.bounds() shouldBe listOf(250, 0, 850, 600)
        controls.bounds() shouldBe listOf(1100, 0, 1200, 600)
        panel.bounds() shouldBe listOf(860, 0, 1200, 600)
    }

    @Test
    @Config(qualifiers = "+mdpi")
    fun `a panel at the end keeps the margin to the board, even if it gets narrower than the controls`() {
        val narrow = atEnd()
        narrow.with(LayoutParams(100, LayoutParams.MATCH_PARENT))
        val narrowPanel = narrow.withPanel()
        val tight = atEnd()
        tight.with(LayoutParams(400, LayoutParams.MATCH_PARENT))
        val tightPanel = tight.withPanel()

        layout(narrow, 1000, 600)
        layout(tight, 1000, 600)

        narrowPanel.bounds() shouldBe listOf(760, 0, 1000, 600)
        tightPanel.bounds() shouldBe listOf(610, 0, 1000, 600)
    }

    @Test
    @Config(qualifiers = "+mdpi")
    fun `a panel at the end sits on the left edge in a right to left layout`() {
        val layout = atEnd()
        layout.layoutDirection = View.LAYOUT_DIRECTION_RTL
        layout.with(LayoutParams(100, LayoutParams.MATCH_PARENT))
        val panel = layout.withPanel()

        layout(layout, 1200, 600)

        panel.bounds() shouldBe listOf(0, 0, 340, 600)
    }

    @Test
    @Config(qualifiers = "+mdpi")
    fun `a gone panel takes no part`() {
        val layout = GameLayout(context)
        layout.with(LayoutParams(LayoutParams.MATCH_PARENT, 200))
        val panel = layout.withPanel(desired = 280)
        panel.visibility = View.GONE

        layout(layout, 500, 1000)

        panel.bounds() shouldBe listOf(0, 0, 0, 0)
    }
}
