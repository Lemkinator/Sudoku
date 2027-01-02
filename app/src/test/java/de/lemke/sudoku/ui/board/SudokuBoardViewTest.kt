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
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Picture
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.testSudoku
import io.kotest.assertions.withClue
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import java.time.Duration
import kotlin.math.abs
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import de.lemke.commonutils.R as commonutilsR
import dev.oneuiproject.oneui.design.R as designR

private const val SIDE = 900
private const val BOARD_COLOR = 0xFFFCFCFF.toInt()
private const val FRAMES_INTO_ANIMATION = 6
private const val PULSE_FRAME_MILLIS = 50L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SudokuBoardViewTest {
    // The application context does not carry the manifest theme that gives the board its background.
    private val context: Context =
        ApplicationProvider.getApplicationContext<Application>().let { ContextThemeWrapper(it, it.applicationInfo.theme) }
    private lateinit var view: SudokuBoardView
    private var clicked: Int? = null
    private var longClicked: Int? = null

    @Before
    fun setup() {
        view = SudokuBoardView(context)
        view.onCellClick = { clicked = it }
        view.onCellLongClick = { longClicked = it }
        view.render = BoardRender(testSudoku(SudokuSize.NINE).board)
        layout()
    }

    private fun layout(
        target: SudokuBoardView = view,
        side: Int = SIDE,
    ) {
        target.measure(MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY))
        target.layout(0, 0, side, side)
    }

    private fun touch(
        action: Int,
        x: Float,
        y: Float,
    ) {
        val now = SystemClock.uptimeMillis()
        MotionEvent.obtain(now, now, action, x, y, 0).also {
            view.dispatchTouchEvent(it)
            it.recycle()
        }
    }

    private fun tap(
        x: Float,
        y: Float,
    ) {
        touch(MotionEvent.ACTION_DOWN, x, y)
        touch(MotionEvent.ACTION_UP, x, y)
    }

    private fun longPress(
        x: Float,
        y: Float,
    ) {
        touch(MotionEvent.ACTION_DOWN, x, y)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        touch(MotionEvent.ACTION_UP, x, y)
    }

    private fun draw(target: SudokuBoardView = view): Bitmap =
        Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888).also { target.draw(Canvas(it)) }

    private fun drawFresh(
        render: BoardRender,
        side: Int = SIDE,
    ): Bitmap {
        val fresh = SudokuBoardView(context)
        fresh.render = render
        layout(fresh, side)
        return draw(fresh)
    }

    @Test
    fun `a tap at the center reports cell 40`() {
        tap(450f, 450f)

        clicked shouldBe 40
        longClicked.shouldBeNull()
    }

    @Test
    fun `a quick second tap on the next cell is reported too`() {
        val clicks = mutableListOf<Int>()
        view.onCellClick = { clicks += it }
        val touch = TouchSender(view)

        touch.tap(450f, 450f)
        touch.pause(100)
        touch.tap(550f, 450f)

        clicks shouldBe listOf(40, 41)
    }

    @Test
    fun `a tap in the cut corner reports nothing`() {
        tap(5f, 5f)

        clicked.shouldBeNull()
    }

    @Test
    fun `a long press reports the cell and no tap`() {
        longPress(150f, 50f)

        longClicked shouldBe 1
        clicked.shouldBeNull()
    }

    @Test
    fun `a long press in the cut corner reports nothing`() {
        longPress(5f, 5f)

        longClicked.shouldBeNull()
    }

    @Test
    fun `a tap before a board is rendered reports nothing`() {
        val bare = SudokuBoardView(context)
        bare.onCellClick = { clicked = it }
        bare.measure(MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY))
        bare.layout(0, 0, SIDE, SIDE)
        val now = SystemClock.uptimeMillis()
        bare.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 450f, 450f, 0))
        bare.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, 450f, 450f, 0))

        clicked.shouldBeNull()
    }

    @Test
    fun `a tap clicks the view and a long press vibrates`() {
        var viewClicks = 0
        view.setOnClickListener { viewClicks++ }

        tap(450f, 450f)
        longPress(450f, 450f)

        viewClicks shouldBe 1
        shadowOf(view).lastHapticFeedbackPerformed() shouldBe HapticFeedbackConstants.LONG_PRESS
    }

    @Test
    fun `a passive board neither clicks nor vibrates`() {
        var viewClicks = 0
        view.setOnClickListener { viewClicks++ }
        view.onCellClick = null
        view.onCellLongClick = null

        tap(450f, 450f)
        longPress(450f, 450f)

        viewClicks shouldBe 0
        shadowOf(view).lastHapticFeedbackPerformed() shouldBe -1
    }

    @Test
    fun `the view measures the largest square`() {
        view.measure(MeasureSpec.makeMeasureSpec(1080, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(1500, MeasureSpec.AT_MOST))

        view.measuredWidth to view.measuredHeight shouldBe (1080 to 1080)
    }

    @Test
    fun `the view measures the shorter limit when the height is smaller`() {
        view.measure(MeasureSpec.makeMeasureSpec(1080, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(700, MeasureSpec.AT_MOST))

        view.measuredWidth to view.measuredHeight shouldBe (700 to 700)
    }

    @Test
    fun `an unconstrained view measures zero`() {
        view.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))

        view.measuredWidth to view.measuredHeight shouldBe (0 to 0)
    }

    @Test
    fun `the view reports its board geometry after layout`() {
        view.geometry?.size shouldBe SudokuSize.NINE
        view.geometry?.metrics?.side shouldBe SIDE.toFloat()
    }

    @Test
    fun `a view without a size has no geometry`() {
        val bare = SudokuBoardView(context)
        bare.render = BoardRender(testSudoku(SudokuSize.NINE).board)

        bare.geometry.shouldBeNull()
    }

    @Test
    fun `changing the board size rebuilds the geometry`() {
        view.render = BoardRender(testSudoku(SudokuSize.FOUR).board)

        view.geometry?.size shouldBe SudokuSize.FOUR
    }

    @Test
    fun `an equal render keeps the geometry`() {
        val geometry = view.geometry

        view.render = BoardRender(testSudoku(SudokuSize.NINE).board)

        view.geometry shouldBeSameInstanceAs geometry
    }

    @Test
    fun `a new selection or board of the same size keeps the geometry`() {
        val board = testSudoku(SudokuSize.NINE).board
        val geometry = view.geometry

        view.render = BoardRender(board, selected = 3)
        view.render = BoardRender(board.with(0, Cell(board[0].solution, value = board[0].solution)), selected = 3)

        view.geometry shouldBeSameInstanceAs geometry
    }

    @Test
    fun `a board change draws like a fresh view with the same board`() {
        val board = testSudoku(SudokuSize.FOUR).board
        view.render = BoardRender(board)
        val before = draw()
        val changed = BoardRender(board.with(1, Cell(board[1].solution, value = board[1].solution)))

        view.render = changed

        val after = draw()
        after.sameAs(before).shouldBeFalse()
        after.sameAs(drawFresh(changed)).shouldBeTrue()
    }

    @Test
    fun `a notes-only change draws like a fresh view with the same notes`() {
        val board = testSudoku(SudokuSize.FOUR).board
        view.render = BoardRender(board)
        val before = draw()
        val noted = BoardRender(board.with(1, Cell(board[1].solution, notes = NoteMask.of(1, 2))))

        view.render = noted

        val after = draw()
        after.sameAs(before).shouldBeFalse()
        after.sameAs(drawFresh(noted)).shouldBeTrue()
    }

    @Test
    fun `removing the render clears the geometry and draws nothing`() {
        view.render = BoardRender(testSudoku(SudokuSize.NINE).board, selected = 40)

        view.render = null

        view.geometry.shouldBeNull()
        draw().getPixel(450, 450) shouldBe Color.TRANSPARENT
    }

    @Test
    fun `the cut corner stays transparent and the board is filled`() {
        val bitmap = draw()

        bitmap.getPixel(2, 2) shouldBe Color.TRANSPARENT
        bitmap.getPixel(130, 130) shouldBe BOARD_COLOR
    }

    @Test
    fun `a selected cell keeps the board color inside a ring`() {
        view.render = BoardRender(testSudoku(SudokuSize.NINE).board, selected = 40)

        val bitmap = draw()

        bitmap.getPixel(402, 450) shouldBe context.getColor(R.color.board_ring)
        bitmap.getPixel(415, 415) shouldBe BOARD_COLOR
    }

    @Test
    fun `a selected wrong cell draws its ring in the text color`() {
        val board = testSudoku(SudokuSize.NINE).board
        view.render = BoardRender(board.with(40, Cell(board[40].solution, value = board[40].solution % 9 + 1)), selected = 40)

        val bitmap = draw()

        bitmap.getPixel(402, 450) shouldBe BoardColors(context).player
        bitmap.getPixel(415, 415) shouldBe context.getColor(R.color.board_error)
    }

    @Test
    fun `the ring of a corner cell stays inside the rounded corner`() {
        val board = testSudoku(SudokuSize.SIXTEEN).board
        val far = SIDE - 1

        listOf(0 to (0 to 0), 15 to (far to 0), 240 to (0 to far), 255 to (far to far)).forEach { (cell, corner) ->
            view.render = BoardRender(board, selected = cell)
            val bitmap = draw()

            fun colorInside(distance: Int) = bitmap.getPixel(abs(corner.first - distance), abs(corner.second - distance))
            colorInside(2) shouldBe Color.TRANSPARENT
            colorInside(25) shouldBe context.getColor(R.color.board_ring)
        }
    }

    @Test
    fun `the ring follows the selection like a fresh view draws it`() {
        val board = testSudoku(SudokuSize.SIXTEEN).board
        val first = BoardRender(board, selected = 0)
        val second = BoardRender(board, selected = 40)

        view.render = first
        draw().sameAs(drawFresh(first)).shouldBeTrue()
        view.render = second
        draw().sameAs(drawFresh(second)).shouldBeTrue()
    }

    @Test
    fun `a new view size draws like a fresh view of that size`() {
        val render = BoardRender(testSudoku(SudokuSize.SIXTEEN).board, selected = 40)
        view.render = render
        draw()

        layout(side = 800)

        draw().sameAs(drawFresh(render, side = 800)).shouldBeTrue()
    }

    @Test
    fun `zooming replays the recorded cells until the board changes`() {
        val board = testSudoku(SudokuSize.SIXTEEN).board
        val pictures = mutableSetOf<Picture>()
        val canvas =
            object : Canvas(Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)) {
                override fun drawPicture(picture: Picture) {
                    pictures += picture
                    super.drawPicture(picture)
                }
            }
        view.render = BoardRender(board)
        view.draw(canvas)

        TouchSender(view).pinchOpen()
        view.zoom shouldNotBe BoardZoom()
        view.draw(canvas)
        pictures shouldHaveSize 1

        view.render = BoardRender(board, selected = 40)
        view.draw(canvas)
        pictures shouldHaveSize 2
    }

    @Test
    fun `a pulsing selected cell keeps its ring`() {
        view.render = BoardRender(testSudoku(SudokuSize.NINE).board, selected = 40)
        val ring = context.getColor(R.color.board_ring)

        view.animateCells(listOf(listOf(40, 41)), CellAnimation.PULSE)
        repeat(FRAMES_INTO_ANIMATION) { shadowOf(Looper.getMainLooper()).runOneTask() }

        (draw().countPixels(ring) > 0).shouldBeTrue()
    }

    @Test
    fun `a wrong value takes the error tone and digit color`() {
        val board = testSudoku(SudokuSize.FOUR).board
        view.render = BoardRender(board.with(2, Cell(board[2].solution, value = 1)))

        val bitmap = draw()

        bitmap.getPixel(470, 20) shouldBe context.getColor(R.color.board_error)
        (bitmap.countPixels(context.getColor(R.color.board_error_digit)) > 0).shouldBeTrue()
    }

    @Test
    fun `thin lines and box lines use the divider color`() {
        view.render = BoardRender(testSudoku(SudokuSize.FOUR).board)
        val divider = ColorUtils.compositeColors(context.getColor(designR.color.oui_des_list_divider_color), BOARD_COLOR)

        val bitmap = draw()

        bitmap.getPixel(225, 100) shouldBe divider
        bitmap.getPixel(450, 100) shouldBe divider
        bitmap.getPixel(449, 100) shouldBe divider
        bitmap.getPixel(340, 100) shouldNotBe divider
    }

    @Test
    fun `an emphasized note draws in the given color and a plain note does not`() {
        val board = testSudoku(SudokuSize.FOUR).board
        val withNote = board.with(1, Cell(board[1].solution, notes = NoteMask.of(3)))
        val accent = context.getColor(R.color.board_given)

        view.render = BoardRender(withNote)
        val plain = draw().countPixels(accent)
        view.render = BoardRender(withNote, highlightedDigit = 3)
        val emphasized = draw().countPixels(accent)

        (emphasized > plain).shouldBeTrue()
    }

    @Test
    fun `marks draw like in a fresh view and leave with the marks`() {
        val board = COLORING.noted()
        view.render = BoardRender(board)
        val plain = draw()

        view.render = COLORING.render(HintStage.WHY, board)
        draw().sameAs(drawFresh(COLORING.render(HintStage.WHY, board))).shouldBeTrue()
        draw().sameAs(plain).shouldBeFalse()

        view.render = COLORING.render(HintStage.DONE, board)
        draw().sameAs(plain).shouldBeTrue()
    }

    @Test
    fun `the ring moves to the target of the marks and back`() {
        val ring = context.getColor(R.color.board_ring)
        view.render = BoardRender(HIDDEN_SINGLE.board)
        draw().countPixels(ring) shouldBe 0

        view.render = HIDDEN_SINGLE.render(HintStage.WHY, HIDDEN_SINGLE.board)
        draw().getPixel(203, 150) shouldBe ring

        view.render = BoardRender(HIDDEN_SINGLE.board)
        draw().countPixels(ring) shouldBe 0
    }

    private fun pixelInSlot(
        render: BoardRender,
        index: Int,
        slot: Int,
        right: Float = 0f,
        down: Float,
    ): Int {
        view.render = render
        val box = noteSlots(checkNotNull(view.geometry).contentBox(index), render.notesOf(index).count)[slot]
        return draw().getPixel((box.centerX + right * box.width).toInt(), (box.centerY + down * box.width).toInt())
    }

    @Test
    fun `one group lies on a filled spot and the other on an outlined one`() {
        val ring = context.getColor(R.color.board_ring)
        val render = COLORING.render(HintStage.WHY)
        val (filled, outlined) =
            COLORING.step.pattern.groups
                .map { group -> group.minOf { it.cell } }

        pixelInSlot(render, filled, slot = 1, down = 0.44f) shouldBe ring
        pixelInSlot(render, filled, slot = 1, down = 0.36f) shouldBe ring
        pixelInSlot(render, outlined, slot = 1, down = 0.44f) shouldBe ring
        pixelInSlot(render, outlined, slot = 1, down = 0.36f) shouldBe BOARD_COLOR
    }

    @Test
    fun `a note that goes has a line in the text color, on a filled spot in the color of the board`() {
        val player = context.getColor(commonutilsR.color.commonutils_primary_text_icon_color)
        val note = COLORING.step.removes
        val candidates = mapOf(22 to NoteMask.of(6, 7))
        val plain = BoardRender(COLORING.noted(), marks = BoardMarks(area = emptySet(), ruledOut = note, candidates = candidates))
        val onSpot = plain.copy(marks = checkNotNull(plain.marks).copy(filled = note))

        pixelInSlot(plain, 22, slot = 1, right = 0.3f, down = 0.3f) shouldBe player
        pixelInSlot(onSpot, 22, slot = 1, right = 0.3f, down = 0.3f) shouldBe BOARD_COLOR
    }

    @Test
    fun `a pale note uses less of the text color than a note of the player`() {
        val player = context.getColor(commonutilsR.color.commonutils_primary_text_icon_color)

        val pale = drawFresh(POINTING.render(HintStage.WHY, POINTING.noted(8, 53)))
        val own = drawFresh(POINTING.render(HintStage.WHY))

        pale.countPixels(player) shouldBeLessThan own.countPixels(player)
    }

    @Test
    fun `marks hide the highlights of the player until they go`() {
        val board = POINTING.noted(8, 53)
        val marked = POINTING.render(HintStage.WHY, board)
        val highlights = BoardRender(board, selected = 40, highlightedDigit = 7, showPeers = true)
        view.render = highlights
        val before = draw()

        view.render = highlights.copy(marks = marked.marks)
        draw().sameAs(drawFresh(marked)).shouldBeTrue()

        view.render = highlights
        draw().sameAs(before).shouldBeTrue()
        before.sameAs(drawFresh(marked)).shouldBeFalse()
    }

    @Test
    fun `a pale note on an outlined spot is weaker than a note of the player`() {
        val given = context.getColor(R.color.board_given)

        val pale = drawFresh(COLORING.render(HintStage.WHY, COLORING.noted(10, 76)))
        val own = drawFresh(COLORING.render(HintStage.WHY))

        pale.countPixels(given) shouldBeLessThan own.countPixels(given)
    }

    @Test
    fun `a value draws in the color of its origin`() {
        val given = context.getColor(R.color.board_given)
        val hint = context.getColor(R.color.board_hint)
        val board = testSudoku(SudokuSize.FOUR).board

        val bitmap = draw(board)

        (bitmap.countPixels(given) > 0).shouldBeTrue()
        view.render = BoardRender(board.with(1, Cell(board[1].solution, value = board[1].solution, origin = CellOrigin.HINT)))
        (draw().countPixels(hint) > 0).shouldBeTrue()
    }

    @Test
    fun `a hint digit is thinner than a given and a player digit`() {
        SudokuSize.entries.forEach { size ->
            val given = inkOf(size, CellOrigin.GIVEN)

            inkOf(size, CellOrigin.PLAYER) shouldBe given
            withClue(size) { inkOf(size, CellOrigin.HINT) shouldBeLessThan given * 9 / 10 }
        }
    }

    @Test
    fun `a digit of a corner cell stands on the line of its row and column`() {
        val board = testSudoku(SudokuSize.NINE).board

        for (digit in 1..SudokuSize.NINE.value) {
            val filled =
                listOf(0, 1, 8, 9, 17, 63, 71, 72, 73, 80).fold(board) { filled, index ->
                    filled.with(index, Cell(digit, value = digit, origin = CellOrigin.PLAYER))
                }
            val bitmap = draw(filled)
            val color = context.getColor(commonutilsR.color.commonutils_primary_text_icon_color)

            fun ink(index: Int): Rect {
                val cell = view.geometry.shouldNotBeNull().cellBox(index)
                return bitmap.inkBounds(color, cell.left, cell.top, cell.right, cell.bottom)
            }
            withClue(digit) {
                listOf(0 to 9, 8 to 17, 72 to 63, 80 to 71).forEach { (corner, sameColumn) ->
                    ink(corner).left shouldBe ink(sameColumn).left
                    ink(corner).right shouldBe ink(sameColumn).right
                }
                listOf(0 to 1, 72 to 73).forEach { (corner, sameRow) ->
                    ink(corner).top shouldBe ink(sameRow).top
                    ink(corner).bottom shouldBe ink(sameRow).bottom
                }
            }
        }
    }

    @Test
    fun `a note of a corner cell has the size of any other note`() {
        val player = context.getColor(commonutilsR.color.commonutils_primary_text_icon_color)
        val board = testSudoku(SudokuSize.NINE).board
        val cells = listOf(0, 8, 40, 72, 80)
        val bitmap = draw(cells.fold(board) { noted, index -> noted.with(index, Cell(board[index].solution, notes = NoteMask.of(5))) })

        val (width, height) =
            cells
                .map { index ->
                    val cell = view.geometry.shouldNotBeNull().cellBox(index)
                    bitmap.inkBounds(player, cell.left, cell.top, cell.right, cell.bottom)
                }.let { bounds -> bounds.map { it.width() } to bounds.map { it.height() } }

        width.max() - width.min() shouldBeLessThan 3
        height.max() - height.min() shouldBeLessThan 3
    }

    /** The pixels that the digit of the second cell in the second row covers when it comes from [origin]. */
    private fun inkOf(
        size: SudokuSize,
        origin: CellOrigin,
    ): Int {
        val index = size.value + 1
        val board = testSudoku(size).board
        val bitmap = draw(board.with(index, Cell(board[index].solution, value = board[index].solution, origin = origin)))
        val box = view.geometry.shouldNotBeNull().contentBox(index)
        val columns = box.left.toInt()..box.right.toInt()
        val rows = box.top.toInt()..box.bottom.toInt()
        return columns.sumOf { x -> rows.count { y -> bitmap.getPixel(x, y) != BOARD_COLOR } }
    }

    private fun draw(board: Board): Bitmap {
        view.render = BoardRender(board)
        return draw()
    }

    private fun Bitmap.countPixels(color: Int): Int {
        var count = 0
        for (x in 0 until width) for (y in 0 until height) if (getPixel(x, y) == color) count++
        return count
    }

    @Test
    fun `an animation moves the values and ends at rest`() {
        val rest = draw()
        var ended = 0

        view.animateCells(listOf(listOf(0, 3)), CellAnimation.WAVE) { ended++ }
        repeat(FRAMES_INTO_ANIMATION) { shadowOf(Looper.getMainLooper()).runOneTask() }
        val moving = draw()
        ended shouldBe 0
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

        moving.sameAs(rest).shouldBeFalse()
        draw().sameAs(rest).shouldBeTrue()
        ended shouldBe 1
    }

    @Test
    fun `a pulse grows the whole cell and ends at rest`() {
        val rest = draw()
        var ended = 0

        view.animateCells(listOf(listOf(40)), CellAnimation.PULSE) { ended++ }
        repeat(FRAMES_INTO_ANIMATION) { shadowOf(Looper.getMainLooper()).runOneTask() }
        val moving = draw()
        ended shouldBe 0
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))

        moving.sameAs(rest).shouldBeFalse()
        draw().sameAs(rest).shouldBeTrue()
        ended shouldBe 1
    }

    @Test
    fun `a pulse on a filled cell grows the digit with the cell, without rotation`() {
        val board = testSudoku(SudokuSize.NINE).board
        view.render = BoardRender(board.with(40, Cell(board[40].solution, value = board[40].solution, origin = CellOrigin.GIVEN)))
        val cell = view.geometry.shouldNotBeNull().cellBox(40)
        val rest = draw().inkBounds(context.getColor(R.color.board_given), cell.left, cell.top, cell.right, cell.bottom)

        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(PULSE_FRAME_MILLIS))
        view.animateCells(listOf(listOf(40)), CellAnimation.PULSE)
        repeat((CellAnimation.PULSE.legMillis / PULSE_FRAME_MILLIS).toInt()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(PULSE_FRAME_MILLIS))
        }
        val halfWidth = (cell.right - cell.left) * CellAnimation.PULSE.scale / 2
        val halfHeight = (cell.bottom - cell.top) * CellAnimation.PULSE.scale / 2
        val pulsed =
            draw().inkBounds(
                context.getColor(R.color.board_given),
                cell.centerX - halfWidth,
                cell.centerY - halfHeight,
                cell.centerX + halfWidth,
                cell.centerY + halfHeight,
            )

        pulsed.width().toFloat() / rest.width() shouldBe (1.5f plusOrMinus 0.15f)
        pulsed.height().toFloat() / rest.height() shouldBe (1.5f plusOrMinus 0.15f)
    }

    private fun Bitmap.inkBounds(
        color: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): Rect {
        val bounds = Rect()
        for (x in left.toInt() until right.toInt()) {
            for (y in top.toInt() until bottom.toInt()) {
                if (getPixel(x, y) == color) bounds.union(x, y, x + 1, y + 1)
            }
        }
        return bounds
    }

    @Test
    fun `an animation draws nothing different before its first frame`() {
        val rest = draw()

        view.animateCells(listOf(listOf(0, 3)), CellAnimation.WAVE)
        val started = draw()
        view.animateCells(listOf(listOf(40)), CellAnimation.PULSE)
        val pulseStarted = draw()

        started.sameAs(rest).shouldBeTrue()
        pulseStarted.sameAs(rest).shouldBeTrue()
    }

    @Test
    fun `removing the render during an animation lets it end quietly`() {
        var ended = 0
        view.animateCells(listOf(listOf(0)), CellAnimation.PULSE) { ended++ }

        view.render = null
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))

        ended shouldBe 1
    }

    @Test
    fun `a view without a size draws nothing`() {
        val bare = SudokuBoardView(context)
        bare.render = BoardRender(testSudoku(SudokuSize.NINE).board)
        val bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)

        bare.draw(Canvas(bitmap))

        bitmap.getPixel(5, 5) shouldBe Color.TRANSPARENT
    }

    @Test
    fun `notes on a cell that holds a value stay hidden`() {
        val board = testSudoku(SudokuSize.FOUR).board
        val plain = board.with(1, Cell(board[1].solution, value = board[1].solution))
        val noted = board.with(1, Cell(board[1].solution, value = board[1].solution, notes = NoteMask.of(1, 2)))

        view.render = BoardRender(plain)
        val without = draw()
        view.render = BoardRender(noted)

        draw().sameAs(without).shouldBeTrue()
    }

    @Test
    fun `only a board with a listener takes the focus`() {
        val board = SudokuBoardView(context)
        board.isFocusable.shouldBeFalse()

        board.onCellClick = {}
        board.isFocusable.shouldBeTrue()

        board.onCellLongClick = {}
        board.onCellClick = null
        board.isFocusable.shouldBeTrue()

        board.onCellLongClick = null
        board.isFocusable.shouldBeFalse()
    }

    @Test
    fun `a focused view leaves the arrow keys to the focus search`() {
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val focusable = SudokuBoardView(activity)
        val board = testSudoku(SudokuSize.NINE).board
        focusable.render = BoardRender(board, selected = 4)
        focusable.onCellClick = { clicked = it }
        activity.setContentView(focusable, ViewGroup.LayoutParams(SIDE, SIDE))

        focusable.requestFocusFromTouch().shouldBeTrue()

        listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
        ).forEach { keyCode ->
            focusable.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode)).shouldBeFalse()
        }
        clicked.shouldBeNull()
    }

    @Test
    fun `an animation without steps ends at once`() {
        var ended = 0

        view.animateCells(emptyList(), CellAnimation.PULSE) { ended++ }

        ended shouldBe 1
    }

    @Test
    fun `animating without a board does nothing`() {
        var ended = 0
        view.render = null

        view.animateCells(listOf(listOf(0)), CellAnimation.PULSE) { ended++ }

        ended shouldBe 0
    }

    @Test
    fun `animating a view that was never measured ends without drawing a frame`() {
        var ended = 0
        val unmeasured = SudokuBoardView(context)
        unmeasured.render = BoardRender(testSudoku(SudokuSize.NINE).board)

        unmeasured.animateCells(listOf(listOf(0)), CellAnimation.PULSE) { ended++ }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))

        unmeasured.geometry.shouldBeNull()
        unmeasured.isAnimating.shouldBeFalse()
        ended shouldBe 1
    }

    @Test
    fun `detaching cancels a running animation without ending it`() {
        var ended = 0
        val activity = Robolectric.buildActivity(AppCompatActivity::class.java).setup().get()
        val parent = FrameLayout(activity)
        activity.setContentView(parent)
        val view = SudokuBoardView(activity)
        view.render = BoardRender(testSudoku(SudokuSize.NINE).board)
        parent.addView(view, SIDE, SIDE)

        view.animateCells(listOf(listOf(0)), CellAnimation.PULSE) { ended++ }
        parent.removeView(view)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

        ended shouldBe 0
    }

    @Test
    fun `two animations on the same cells both finish`() {
        var ended = 0

        view.animateCells(listOf(listOf(40)), CellAnimation.WAVE) { ended++ }
        view.animateCells(listOf(listOf(40, 41)), CellAnimation.BOARD_WAVE) { ended++ }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

        ended shouldBe 2
    }
}
