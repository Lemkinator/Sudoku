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

package de.lemke.sudoku.ui.board

import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.View.MeasureSpec
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import java.time.Duration
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val SIDE = 900

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class SudokuBoardViewZoomTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val accessibilityManager = shadowOf(context.getSystemService(AccessibilityManager::class.java))
    private val clicks = mutableListOf<Int>()
    private val longClicks = mutableListOf<Int>()
    private lateinit var view: SudokuBoardView
    private lateinit var touch: TouchSender

    @Before
    fun setup() {
        view = boardView(context)
        touch = TouchSender(view)
        layout(SIDE)
    }

    private fun boardView(context: Context) =
        SudokuBoardView(context).apply {
            onCellClick = { clicks += it }
            onCellLongClick = { longClicks += it }
            render = BoardRender(testSudoku(SudokuSize.SIXTEEN).board)
        }

    private fun layout(side: Int) {
        view.measure(MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY))
        view.layout(0, 0, side, side)
    }

    private fun zoomShouldBe(
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        target: SudokuBoardView = view,
    ) {
        target.zoom.scale shouldBe (scale plusOrMinus 0.01f)
        target.zoom.offsetX shouldBe (offsetX plusOrMinus 1f)
        target.zoom.offsetY shouldBe (offsetY plusOrMinus 1f)
    }

    private fun attachedView(): SudokuBoardView {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val parent = FrameLayout(activity)
        activity.setContentView(parent)
        return boardView(activity).also {
            parent.addView(it, SIDE, SIDE)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `a pinch zooms around the point between the fingers and enters nothing`() {
        touch.pinchOpen()

        zoomShouldBe(2f, -450f, -450f)
        clicks.shouldBeEmpty()
        longClicks.shouldBeEmpty()
    }

    @Test
    fun `a tap on the zoomed board reports the cell below the finger`() {
        touch.pinchOpen()

        touch.tap(470f, 470f)
        touch.tap(10f, 470f)

        clicks shouldContainExactly listOf(136, 132)
    }

    @Test
    fun `a tap in the cut corner of the zoomed board reports nothing`() {
        touch.pinchOpen()

        touch.tap(5f, 5f)

        clicks.shouldBeEmpty()
    }

    @Test
    fun `a drag moves the zoomed board and reports no cell`() {
        touch.pinchOpen()

        touch.drag(470f, 470f, dx = 100f)

        zoomShouldBe(2f, -350f, -450f)
        clicks.shouldBeEmpty()

        touch.tap(470f, 470f)
        clicks shouldContainExactly listOf(135)
    }

    @Test
    fun `a pinch with a moving midpoint keeps the held point between the fingers`() {
        touch.spread()

        touch.moveTwoFingers(firstX = -100f, secondX = 1100f, y = 500f)

        zoomShouldBe(2.4f, -580f, -580f)
    }

    @Test
    fun `a pinch from the full board keeps the held point between the moving fingers`() {
        touch.twoFingersDown()
        touch.moveTwoFingers(firstX = 200f, secondX = 700f, y = 450f)

        touch.moveTwoFingers(firstX = 0f, secondX = 1000f, y = 500f)

        zoomShouldBe(2f, -400f, -400f)
    }

    @Test
    fun `a pinch at the edge keeps the held point as far as the board covers its frame`() {
        touch.pinchOpen()
        touch.drag(100f, 450f, dx = 700f)
        zoomShouldBe(2f, 0f, -450f)
        touch.twoFingersDown()
        touch.moveTwoFingers(firstX = 100f, secondX = 800f, y = 450f)

        touch.moveTwoFingers(firstX = -30f, secondX = 530f, y = 450f)

        zoomShouldBe(1.6f, -110f, -270f)
    }

    @Test
    fun `the movement that starts a pinch pans the board once`() {
        touch.pinchOpen()
        touch.twoFingersDown()

        touch.moveTwoFingers(firstX = 250f, secondX = 750f, y = 500f)

        zoomShouldBe(2f, -400f, -400f)
    }

    @Test
    fun `lifting one finger does not move the board and the other finger pans on`() {
        touch.spread()

        touch.liftSecondFinger(firstX = -50f, secondX = 950f)
        zoomShouldBe(2f, -450f, -450f)

        touch.move(50f, 450f)
        touch.up(50f, 450f)
        zoomShouldBe(2f, -350f, -450f)
        clicks.shouldBeEmpty()
    }

    @Test
    fun `a long press on the zoomed board reports the cell below the finger and no tap`() {
        touch.pinchOpen()

        touch.down(10f, 470f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        touch.up(10f, 470f)

        longClicks shouldContainExactly listOf(132)
        clicks.shouldBeEmpty()
    }

    @Test
    fun `a second finger cancels the tap and the long press`() {
        touch.twoFingersDown()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        touch.liftSecondFinger(firstX = 250f, secondX = 650f)
        touch.up(250f, 450f)

        clicks.shouldBeEmpty()
        longClicks.shouldBeEmpty()
    }

    @Test
    fun `smaller boards do not zoom`() {
        listOf(SudokuSize.FOUR, SudokuSize.NINE).forEach { size ->
            view.render = BoardRender(testSudoku(size).board)

            touch.pinchOpen()

            view.zoom shouldBe BoardZoom()
        }
    }

    @Test
    fun `a drag on the full board moves nothing and reports no cell`() {
        touch.drag(470f, 470f, dx = 100f)

        view.zoom shouldBe BoardZoom()
        clicks.shouldBeEmpty()
    }

    @Test
    fun `a drag before a board is rendered does nothing`() {
        view.render = null

        touch.drag(470f, 470f, dx = 100f)

        view.zoom shouldBe BoardZoom()
    }

    @Test
    fun `the board does not zoom while touch exploration is on`() {
        accessibilityManager.setTouchExplorationEnabled(true)

        touch.pinchOpen()

        view.zoom shouldBe BoardZoom()
    }

    @Test
    fun `switching touch exploration on shows the full board again`() {
        val attached = attachedView()
        TouchSender(attached).pinchOpen()
        zoomShouldBe(2f, -450f, -450f, attached)

        accessibilityManager.setTouchExplorationEnabled(true)
        shadowOf(Looper.getMainLooper()).idle()

        attached.zoom shouldBe BoardZoom()
    }

    @Test
    fun `switching touch exploration off keeps the zoom`() {
        val attached = attachedView()
        TouchSender(attached).pinchOpen()

        accessibilityManager.setTouchExplorationEnabled(false)
        shadowOf(Looper.getMainLooper()).idle()

        zoomShouldBe(2f, -450f, -450f, attached)
    }

    @Test
    fun `resetting the zoom shows the full board`() {
        touch.pinchOpen()
        zoomShouldBe(2f, -450f, -450f)

        view.resetZoom()

        view.zoom shouldBe BoardZoom()
    }

    @Test
    fun `a new board size shows the full board`() {
        touch.pinchOpen()
        zoomShouldBe(2f, -450f, -450f)

        view.render = BoardRender(testSudoku(SudokuSize.NINE).board)

        view.zoom shouldBe BoardZoom()
    }

    @Test
    fun `a new view size shows the full board`() {
        touch.pinchOpen()
        zoomShouldBe(2f, -450f, -450f)

        layout(800)

        view.zoom shouldBe BoardZoom()
    }

    @Test
    fun `a changed cell keeps the zoom`() {
        touch.pinchOpen()

        view.render = BoardRender(testSudoku(SudokuSize.SIXTEEN).board, selected = 136)

        zoomShouldBe(2f, -450f, -450f)
    }
}
