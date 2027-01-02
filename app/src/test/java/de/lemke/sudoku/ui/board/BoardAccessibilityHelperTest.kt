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
import android.graphics.Rect
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.View.MeasureSpec
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import androidx.test.core.app.ApplicationProvider
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.SudokuSize
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAccessibilityRecord

private const val SIDE = 400
private const val CELLS_PER_EVENT_LIMIT = 8
private val SOLUTION_4 = listOf(1, 2, 3, 4, 3, 4, 1, 2, 2, 3, 4, 1, 4, 1, 2, 3)

private class RecordingParent(context: Context) : FrameLayout(context) {
    val sourceViews = mutableListOf<Int>()
    val contentChanges = mutableListOf<Int>()

    override fun requestSendAccessibilityEvent(
        child: View,
        event: AccessibilityEvent,
    ): Boolean {
        sourceViews += Shadow.extract<ShadowAccessibilityRecord>(event).virtualDescendantId
        contentChanges += event.contentChangeTypes
        return true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class BoardAccessibilityHelperTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var view: SudokuBoardView
    private lateinit var helper: BoardAccessibilityHelper
    private var clicked: Int? = null
    private var longClicked: Int? = null

    @Before
    fun setup() {
        view = SudokuBoardView(context)
        view.onCellClick = { clicked = it }
        view.onCellLongClick = { longClicked = it }
        view.render = BoardRender(golden4())
        view.measure(MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY))
        view.layout(0, 0, SIDE, SIDE)
        helper = BoardAccessibilityHelper(view)
    }

    private fun golden4(): Board {
        val board = Board.of(SudokuSize.FOUR, SOLUTION_4, setOf(0, 3, 6, 9, 12, 15))
        return board
            .with(1, Cell(2, notes = NoteMask.of(2, 3)))
            .with(2, Cell(3, value = 4))
            .with(4, Cell(3, value = 3, origin = CellOrigin.HINT))
            .with(5, Cell(4, value = 4))
    }

    private fun node(id: Int): AccessibilityNodeInfoCompat =
        checkNotNull(checkNotNull(helper.getAccessibilityNodeProvider(view)).createAccessibilityNodeInfo(id))

    private fun description(id: Int) = node(id).contentDescription

    @Test
    fun `a given cell reads its value`() {
        description(0) shouldBe "Row 1, column 1, 1, given"
    }

    @Test
    fun `an empty cell reads its notes`() {
        description(1) shouldBe "Row 1, column 2, empty, notes 2, 3"
    }

    @Test
    fun `a wrong value reads wrong`() {
        description(2) shouldBe "Row 1, column 3, 4, wrong"
    }

    @Test
    fun `a hint cell reads hint`() {
        description(4) shouldBe "Row 2, column 1, 3, hint"
    }

    @Test
    fun `a correct player value reads plain`() {
        description(5) shouldBe "Row 2, column 2, 4"
    }

    @Test
    fun `an empty cell without notes reads empty`() {
        description(8) shouldBe "Row 3, column 1, empty"
    }

    @Test
    fun `a 16x16 note reads as a letter`() {
        val solution = List(256) { (4 * (it / 16 % 4) + it / 16 / 4 + it % 16) % 16 + 1 }
        val board = Board.of(SudokuSize.SIXTEEN, solution, emptySet())
        view.render = BoardRender(board.with(5, Cell(solution[5], notes = NoteMask.of(1, 10, 16))))
        view.measure(MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY))
        view.layout(0, 0, SIDE, SIDE)

        description(5) shouldBe "Row 1, column 6, empty, notes 1, A, G"
    }

    private fun show(render: BoardRender) {
        view.render = render
        view.measure(MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(SIDE, MeasureSpec.EXACTLY))
        view.layout(0, 0, SIDE, SIDE)
    }

    @Test
    fun `a cell with a note that goes says so at the end`() {
        show(POINTING.render(HintStage.WHY))

        description(35) shouldBe "Row 4, column 9, empty, notes 3, 8, 8 goes away"
        description(26) shouldBe "Row 3, column 9, empty, notes 7, 8, reason"
    }

    @Test
    fun `a cell without notes names the missing ones`() {
        show(POINTING.render(HintStage.WHY, POINTING.noted(53)))

        description(53) shouldBe "Row 6, column 9, empty, missing notes 2, 3, 6, 8, 8 goes away"
    }

    @Test
    fun `a cell with some of its notes names its own and the missing ones`() {
        val board = POINTING.noted()
        show(POINTING.render(HintStage.WHY, board.with(53, board[53].copy(notes = NoteMask.of(3, 6)))))

        description(53) shouldBe "Row 6, column 9, empty, notes 3, 6, missing notes 2, 8, 8 goes away"
    }

    @Test
    @Config(qualifiers = "de")
    fun `the words of the marks are translated`() {
        show(POINTING.render(HintStage.WHY, POINTING.noted(8, 53)))
        description(53) shouldBe "Zeile 6, Spalte 9, leer, fehlende Notizen 2, 3, 6, 8, 8 fällt weg"
        description(8) shouldBe "Zeile 1, Spalte 9, leer, fehlende Notizen 7, 8, Grund"

        show(HIDDEN_SINGLE.render(HintStage.WHY, HIDDEN_SINGLE.board))
        description(11) shouldBe "Zeile 2, Spalte 3, leer, Ziel"
    }

    @Test
    fun `a filled cell that proves a single is a reason and the empty cell the target`() {
        show(HIDDEN_SINGLE.render(HintStage.WHY, HIDDEN_SINGLE.board))

        description(6) shouldBe "Row 1, column 7, 8, given, reason"
        description(11) shouldBe "Row 2, column 3, empty, target"
        description(0) shouldBe "Row 1, column 1, empty"
    }

    @Test
    fun `a cell that a step has changed is called changed`() {
        show(POINTING.render(HintStage.DONE))

        description(53) shouldBe "Row 6, column 9, empty, notes 2, 3, 6, 8, changed"
        description(8) shouldBe "Row 1, column 9, empty, notes 7, 8"
    }

    @Test
    fun `a wrong number in question is only called wrong`() {
        val board = POINTING.board.let { it.with(53, it[53].copy(value = it[53].solution % 9 + 1)) }
        show(BoardRender(board, marks = BoardMarks(target = 53)))

        description(53).endsWith(", wrong") shouldBe true
    }

    @Test
    fun `two groups are told apart by their spots`() {
        show(COLORING.render(HintStage.WHY))

        description(18) shouldBe "Row 3, column 1, empty, notes 4, 7, 7 filled"
        description(10) shouldBe "Row 2, column 2, empty, notes 4, 7, 7 outlined"
        description(22) shouldBe "Row 3, column 5, empty, notes 6, 7, 7 goes away"
    }

    @Test
    fun `a cell can hold notes of both groups and a filled cell stays a reason`() {
        val marks =
            BoardMarks(
                area = emptySet(),
                blockers = setOf(0),
                filled = notesOf(4, 10),
                outlined = notesOf(7, 10),
                candidates = mapOf(10 to NoteMask.of(4, 7)),
            )
        show(BoardRender(COLORING.noted(), marks = marks))

        description(10) shouldBe "Row 2, column 2, empty, notes 4, 7, 4 filled, 7 outlined"
        description(0) shouldBe "Row 1, column 1, 8, reason"
    }

    @Test
    @Config(qualifiers = "de")
    fun `the words of the spots are German`() {
        show(COLORING.render(HintStage.WHY))

        description(18) shouldBe "Zeile 3, Spalte 1, leer, Notizen 4, 7, 7 gefüllt"
        description(10) shouldBe "Zeile 2, Spalte 2, leer, Notizen 4, 7, 7 umrandet"
    }

    @Test
    @Config(qualifiers = "es")
    fun `the words of the spots are Spanish`() {
        show(COLORING.render(HintStage.WHY))

        description(18) shouldBe "Fila 3, columna 1, vacía, notas 4, 7, 7 con círculo relleno"
        description(10) shouldBe "Fila 2, columna 2, vacía, notas 4, 7, 7 con recuadro"
    }

    @Test
    fun `the click action selects the cell`() {
        helper.getAccessibilityNodeProvider(view)!!.performAction(2, AccessibilityNodeInfo.ACTION_CLICK, null).shouldBeTrue()

        clicked shouldBe 2
    }

    @Test
    fun `the long click action erases the cell`() {
        helper.getAccessibilityNodeProvider(view)!!.performAction(2, AccessibilityNodeInfo.ACTION_LONG_CLICK, null).shouldBeTrue()

        longClicked shouldBe 2
    }

    @Test
    fun `an unknown action is refused`() {
        helper.getAccessibilityNodeProvider(view)!!.performAction(2, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null).shouldBeFalse()

        clicked shouldBe null
    }

    private fun makePassive() {
        view.onCellClick = null
        view.onCellLongClick = null
    }

    @Test
    fun `a passive board refuses the actions`() {
        makePassive()
        val provider = helper.getAccessibilityNodeProvider(view)!!

        provider.performAction(2, AccessibilityNodeInfo.ACTION_CLICK, null).shouldBeFalse()
        provider.performAction(2, AccessibilityNodeInfo.ACTION_LONG_CLICK, null).shouldBeFalse()
    }

    @Test
    fun `a passive board is one entry with one description`() {
        makePassive()

        val host = node(ExploreByTouchHelper.HOST_ID)

        host.childCount shouldBe 0
        host.contentDescription shouldBe "Sudoku board, 4 by 4"
        host.collectionInfo shouldBe null
    }

    @Test
    fun `a passive board keeps the description of its page`() {
        makePassive()
        view.contentDescription = "Example of an X-Wing"

        node(ExploreByTouchHelper.HOST_ID).contentDescription shouldBe "Example of an X-Wing"
    }

    @Test
    fun `a 9x9 board with a listener has an entry for each cell`() {
        view.render = BoardRender(Board.of(SudokuSize.NINE, List(81) { it % 9 + 1 }, emptySet()))

        node(ExploreByTouchHelper.HOST_ID).childCount shouldBe 81
        node(ExploreByTouchHelper.HOST_ID).contentDescription shouldBe null
    }

    private fun actionsOf(id: Int): List<Int> {
        val cellActions = setOf(AccessibilityNodeInfo.ACTION_CLICK, AccessibilityNodeInfo.ACTION_LONG_CLICK)
        return node(id).actionList.map { it.id }.filter { it in cellActions }
    }

    @Test
    fun `a cell offers only the actions that have a listener`() {
        actionsOf(2) shouldBe listOf(AccessibilityNodeInfo.ACTION_CLICK, AccessibilityNodeInfo.ACTION_LONG_CLICK)

        view.onCellLongClick = null
        actionsOf(2) shouldBe listOf(AccessibilityNodeInfo.ACTION_CLICK)

        view.onCellClick = null
        view.onCellLongClick = { longClicked = it }
        actionsOf(2) shouldBe listOf(AccessibilityNodeInfo.ACTION_LONG_CLICK)
    }

    @Test
    fun `a board that only reports long presses has an entry for each cell`() {
        view.onCellClick = null

        node(ExploreByTouchHelper.HOST_ID).childCount shouldBe 16
    }

    @Test
    fun `a new listener invalidates the whole tree`() {
        makePassive()
        val parent = watchParent()

        view.onCellClick = { clicked = it }

        parent.sourceViews shouldBe listOf(ExploreByTouchHelper.HOST_ID)
    }

    @Test
    fun `changing a cell of a passive board sends no event`() {
        makePassive()
        val parent = watchParent()

        view.render = BoardRender(golden4().with(8, Cell(1, value = 1)))

        parent.sourceViews.shouldBeEmpty()
    }

    @Test
    fun `hovering a cell of a passive board finds no virtual view`() {
        makePassive()
        val manager = shadowOf(context.getSystemService(AccessibilityManager::class.java))
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)

        view.dispatchGenericMotionEvent(hover(150f, 50f)).shouldBeFalse()
    }

    @Test
    fun `the host reports a 4 by 4 grid`() {
        val info = node(ExploreByTouchHelper.HOST_ID).collectionInfo

        info.rowCount to info.columnCount shouldBe (4 to 4)
    }

    @Test
    fun `a cell reports its grid position and bounds`() {
        val node = node(6)
        val bounds = Rect().also(node::getBoundsInParent)

        node.collectionItemInfo.rowIndex to node.collectionItemInfo.columnIndex shouldBe (1 to 2)
        bounds shouldBe Rect(200, 100, 300, 200)
    }

    private fun boundsInParent(id: Int): Rect = Rect().also(node(id)::getBoundsInParent)

    private fun showSixteen() {
        val solution = List(256) { (4 * (it / 16 % 4) + it / 16 / 4 + it % 16) % 16 + 1 }
        view.render = BoardRender(Board.of(SudokuSize.SIXTEEN, solution, emptySet()))
    }

    @Test
    fun `cell bounds follow the zoom`() {
        showSixteen()
        boundsInParent(136) shouldBe Rect(200, 200, 225, 225)

        TouchSender(view).pinchOpen()

        boundsInParent(136) shouldBe Rect(200, 200, 250, 250)
    }

    @Test
    fun `zooming invalidates the whole tree`() {
        showSixteen()
        TouchSender(view).pinchOpen()
        val parent = watchParent()

        view.resetZoom()

        parent.sourceViews shouldBe listOf(ExploreByTouchHelper.HOST_ID)
    }

    @Test
    fun `hovering a cell finds its virtual view and hovering the cut corner finds none`() {
        val manager = shadowOf(context.getSystemService(AccessibilityManager::class.java))
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)

        view.dispatchGenericMotionEvent(hover(150f, 50f)).shouldBeTrue()
        view.dispatchGenericMotionEvent(hover(1f, 1f)).shouldBeFalse()
    }

    @Test
    fun `a cell of a removed board reads as empty`() {
        view.render = null

        node(3).contentDescription shouldBe "empty"
    }

    @Test
    fun `a cell of a view without a size reads as empty`() {
        val bare = SudokuBoardView(context)
        bare.render = BoardRender(golden4())
        val bareHelper = BoardAccessibilityHelper(bare)

        val node = checkNotNull(checkNotNull(bareHelper.getAccessibilityNodeProvider(bare)).createAccessibilityNodeInfo(1))

        node.contentDescription shouldBe "empty"
    }

    @Test
    fun `the host of a removed board reports no grid`() {
        view.render = null

        node(ExploreByTouchHelper.HOST_ID).collectionInfo shouldBe null
    }

    @Test
    fun `without a board the host has no children`() {
        view.render = null

        node(ExploreByTouchHelper.HOST_ID).childCount shouldBe 0
    }

    @Test
    fun `every cell is a child of the host`() {
        node(ExploreByTouchHelper.HOST_ID).childCount shouldBe 16
    }

    private fun watchParent(): RecordingParent {
        val parent = RecordingParent(context)
        parent.addView(view)
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).setEnabled(true)
        return parent
    }

    @Test
    fun `the selected cell reports selected and the others do not`() {
        view.render = BoardRender(golden4(), selected = 5)

        node(5).isSelected.shouldBeTrue()
        node(6).isSelected.shouldBeFalse()
    }

    @Test
    fun `an equal render sends no event`() {
        val parent = watchParent()

        view.render = BoardRender(golden4())

        parent.sourceViews.shouldBeEmpty()
    }

    @Test
    fun `changing one cell invalidates only that cell`() {
        val parent = watchParent()

        view.render = BoardRender(golden4().with(8, Cell(1, value = 1)))

        parent.sourceViews shouldBe listOf(8)
        parent.contentChanges shouldBe listOf(AccessibilityEvent.CONTENT_CHANGE_TYPE_UNDEFINED)
    }

    @Test
    fun `new marks invalidate only the cells whose words change`() {
        show(POINTING.render(HintStage.LOOK))
        val parent = watchParent()

        view.render = POINTING.render(HintStage.WHY)

        parent.sourceViews shouldBe listOf(8, 26, 35, 53)
    }

    @Test
    fun `moving the selection invalidates the old and the new cell`() {
        view.render = BoardRender(golden4(), selected = 5)
        val parent = watchParent()

        view.render = BoardRender(golden4(), selected = 9)

        parent.sourceViews shouldBe listOf(5, 9)
    }

    @Test
    fun `changing the board size invalidates the whole tree`() {
        val parent = watchParent()

        view.render = BoardRender(Board.of(SudokuSize.NINE, List(81) { it % 9 + 1 }, emptySet()))

        parent.sourceViews shouldBe listOf(ExploreByTouchHelper.HOST_ID)
        parent.contentChanges shouldBe listOf(AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE)
    }

    @Test
    fun `changing a handful of cells invalidates each of them`() {
        val parent = watchParent()

        view.render = BoardRender(changedCells(CELLS_PER_EVENT_LIMIT))

        parent.sourceViews shouldBe listOf(1, 2, 4, 5, 7, 8, 10, 11)
    }

    @Test
    fun `changing more cells than the limit invalidates the whole tree once`() {
        val parent = watchParent()

        view.render = BoardRender(changedCells(CELLS_PER_EVENT_LIMIT + 1))

        parent.sourceViews shouldBe listOf(ExploreByTouchHelper.HOST_ID)
        parent.contentChanges shouldBe listOf(AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE)
    }

    private fun changedCells(count: Int): Board =
        listOf(1, 2, 4, 5, 7, 8, 10, 11, 13).take(count).fold(golden4()) { board, index -> board.with(index, Cell(1, value = 1)) }

    @Test
    fun `removing the board invalidates the whole tree`() {
        val parent = watchParent()

        view.render = null

        parent.sourceViews shouldBe listOf(ExploreByTouchHelper.HOST_ID)
    }

    private fun hover(
        x: Float,
        y: Float,
    ): MotionEvent = MotionEvent.obtain(0, 0, MotionEvent.ACTION_HOVER_MOVE, x, y, 0).also { it.source = InputDevice.SOURCE_TOUCHSCREEN }
}
