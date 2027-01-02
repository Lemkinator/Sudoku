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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.getSystemService
import androidx.core.graphics.blue
import androidx.core.graphics.get
import androidx.core.graphics.green
import androidx.core.graphics.red
import com.github.takahirom.roborazzi.captureRoboImage
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.ui.finishAnimationsAtFirstFrame
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.time.Duration
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

private const val SIDE = 900
private const val FRAME_MILLIS = 10L
private const val HALF_BREATH_MILLIS = 1000L

/** The marks of [HIDDEN_SINGLE] enter in 400 ms for the area, 760 ms for the three reasons and 350 ms for the ring. */
private const val ENTER_MILLIS = 1510L
private const val RING_ENTER_MILLIS = 350L

/** In the middle of the second disc of [POINTING], after 400 ms for the area and 180 ms for the first disc. */
private const val SECOND_REASON_MILLIS = 680L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SudokuBoardViewMarksTest {
    private lateinit var view: SudokuBoardView
    private val clicks = mutableListOf<Int>()
    private val marked = HIDDEN_SINGLE.render(HintStage.WHY)

    @Before
    fun setup() {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        view = SudokuBoardView(activity)
        view.marksMove = true
        view.render = marked
        activity.setContentView(view, ViewGroup.LayoutParams(SIDE, SIDE))
        shadowOf(Looper.getMainLooper()).idle()
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MILLIS))
    }

    private fun draw(): Bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }

    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun tap() {
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            val now = SystemClock.uptimeMillis()
            MotionEvent.obtain(now, now, action, 50f, 50f, 0).also {
                view.dispatchTouchEvent(it)
                it.recycle()
            }
        }
    }

    /** Whether another picture follows without a touch. */
    private fun moves(): Boolean {
        val before = draw()
        pass(HALF_BREATH_MILLIS / 2)
        return !draw().sameAs(before)
    }

    @Test
    fun `new marks stand still until they shall enter`() {
        moves().shouldBeFalse()
    }

    @Test
    fun `marks enter from an empty board and breathe until a tap`() {
        val rest = draw()

        view.enterMarks(before = null)
        draw().sameAs(rest).shouldBeFalse()
        pass(ENTER_MILLIS + HALF_BREATH_MILLIS)
        moves().shouldBeTrue()

        tap()
        moves().shouldBeFalse()
        tap()
        moves().shouldBeTrue()
    }

    @Test
    fun `a tap while marks enter shows the finished picture`() {
        val rest = draw()

        view.enterMarks(before = null)
        pass(100)
        tap()

        draw().sameAs(rest).shouldBeTrue()
        moves().shouldBeFalse()
    }

    @Test
    fun `every kind of mark enters and breathes`() {
        listOf(POINTING.render(HintStage.LOOK), POINTING.render(HintStage.WHY), COLORING.render(HintStage.WHY)).forEach { render ->
            view.render = render
            val rest = draw()

            view.enterMarks(before = null)
            pass(100)
            draw().sameAs(rest).shouldBeFalse()
            pass(3000)
            moves().shouldBeTrue()
        }
    }

    @Test
    fun board_marks_entering() {
        view.render = POINTING.render(HintStage.WHY)
        view.enterMarks(before = null)
        pass(SECOND_REASON_MILLIS)
        draw().captureRoboImage("src/test/screenshots/board_marks_entering.png")
    }

    @Test
    fun board_marks_full_breath() {
        view.enterMarks(before = null)
        pass(ENTER_MILLIS + HALF_BREATH_MILLIS)
        draw().captureRoboImage("src/test/screenshots/board_marks_full_breath.png")
    }

    @Test
    fun `the halo of a wrong number has the color of its ring`() {
        val board = HIDDEN_SINGLE.board
        val wrong = board.with(11, Cell(board[11].solution, value = board[11].solution - 1))
        view.render = BoardRender(wrong, marks = BoardMarks(target = 11))
        val rest = draw()

        view.enterMarks(before = null)
        pass(RING_ENTER_MILLIS + HALF_BREATH_MILLIS)

        val halo = draw()[195, 150]
        halo.red shouldBeLessThan rest[195, 150].red - 50
        listOf(halo.green, halo.blue).forEach { it shouldBeInRange halo.red - 5..halo.red + 5 }
    }

    @Test
    fun `reasons breathe while nothing follows them`() {
        listOf(HIDDEN_SINGLE, COLORING).map { it.render(HintStage.WHY) }.forEach { render ->
            view.render = render.copy(marks = render.marks?.copy(ruledOut = emptySet(), target = null))
            view.enterMarks(before = null)
            pass(3000)
            moves().shouldBeTrue()
        }
    }

    @Test
    fun `an area that grows keeps the part that was there`() {
        val look = POINTING.render(HintStage.LOOK)
        view.render = POINTING.render(HintStage.WHY)
        view.enterMarks(before = null)
        val fromNothing = draw()

        view.enterMarks(before = look.marks)

        draw().sameAs(fromNothing).shouldBeFalse()
    }

    @Test
    fun `the tap on a board that moves still reaches the listener`() {
        view.onCellClick = { clicks += it }
        view.enterMarks(before = null)

        tap()

        clicks shouldBe listOf(0)
    }

    @Test
    fun `marks stand still while nobody sees the board`() {
        view.enterMarks(before = null)
        pass(ENTER_MILLIS)

        view.visibility = View.INVISIBLE
        val hidden = draw()
        pass(HALF_BREATH_MILLIS)
        draw().sameAs(hidden).shouldBeTrue()

        view.visibility = View.VISIBLE
        moves().shouldBeTrue()
    }

    @Test
    fun `marks stand still without the setting, with touch exploration and without system animations`() {
        val rest = draw()

        view.marksMove = false
        view.enterMarks(before = null)
        draw().sameAs(rest).shouldBeTrue()
        tap()
        moves().shouldBeFalse()

        view.marksMove = true
        view.enterMarks(before = null)
        draw().sameAs(rest).shouldBeFalse()
        val accessibility = shadowOf(view.context.getSystemService<AccessibilityManager>())
        accessibility.setTouchExplorationEnabled(true)
        draw().sameAs(rest).shouldBeTrue()

        accessibility.setTouchExplorationEnabled(false)
        finishAnimationsAtFirstFrame()
        view.enterMarks(before = null)
        draw().sameAs(rest).shouldBeTrue()
    }

    @Test
    fun `a board without marks has nothing to move`() {
        view.render = BoardRender(HIDDEN_SINGLE.board)
        view.enterMarks(before = null)
        tap()
        moves().shouldBeFalse()

        view.render = null
        view.enterMarks(before = null)
        moves().shouldBeFalse()
    }
}
