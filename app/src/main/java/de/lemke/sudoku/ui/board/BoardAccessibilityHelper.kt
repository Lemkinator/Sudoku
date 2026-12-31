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

import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.StringRes
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.customview.widget.ExploreByTouchHelper
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.toSudokuDigitChar

private const val NO_VIEW = ExploreByTouchHelper.INVALID_ID
private const val MAX_CELL_EVENTS = 8

class BoardAccessibilityHelper(private val view: SudokuBoardView) : ExploreByTouchHelper(view) {
    override fun getVirtualViewAt(
        x: Float,
        y: Float,
    ): Int = if (view.isPassive) NO_VIEW else view.cellAt(x, y) ?: NO_VIEW

    override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        val render = view.render ?: return
        if (view.isPassive) return
        virtualViewIds.addAll(0 until render.board.size.cellCount)
    }

    override fun onPopulateNodeForVirtualView(
        virtualViewId: Int,
        node: AccessibilityNodeInfoCompat,
    ) {
        val render = view.render
        val geometry = view.geometry
        if (render == null || geometry == null) {
            node.contentDescription = view.resources.getString(R.string.cell_empty)
            setBoundsInScreenFromBoundsInParent(node, Rect())
            return
        }
        val position = render.board.position(virtualViewId)
        val box = view.zoom.toView(geometry.cellBox(virtualViewId))
        node.contentDescription = describe(render, virtualViewId)
        setBoundsInScreenFromBoundsInParent(node, Rect(box.left.toInt(), box.top.toInt(), box.right.toInt(), box.bottom.toInt()))
        node.isSelected = virtualViewId == render.selected
        if (view.onCellClick != null) node.addAction(AccessibilityActionCompat.ACTION_CLICK)
        if (view.onCellLongClick != null) node.addAction(AccessibilityActionCompat.ACTION_LONG_CLICK)
        node.setCollectionItemInfo(AccessibilityNodeInfoCompat.CollectionItemInfoCompat.obtain(position.row, 1, position.column, 1, false))
    }

    override fun onPopulateNodeForHost(node: AccessibilityNodeInfoCompat) {
        val render = view.render ?: return
        val size = render.board.size.value
        if (view.isPassive) {
            node.contentDescription = view.contentDescription ?: view.resources.getString(R.string.board_description, size)
            return
        }
        node.setCollectionInfo(AccessibilityNodeInfoCompat.CollectionInfoCompat.obtain(size, size, false))
    }

    override fun onPerformActionForVirtualView(
        virtualViewId: Int,
        action: Int,
        arguments: Bundle?,
    ): Boolean =
        when (action) {
            AccessibilityNodeInfo.ACTION_CLICK -> report(virtualViewId, view.onCellClick)
            AccessibilityNodeInfo.ACTION_LONG_CLICK -> report(virtualViewId, view.onCellLongClick)
            else -> false
        }

    private fun report(
        index: Int,
        listener: ((Int) -> Unit)?,
    ): Boolean {
        if (listener == null) return false
        listener(index)
        return true
    }

    fun onRenderChanged(
        old: BoardRender?,
        new: BoardRender?,
    ) {
        if (old == null || new == null || old.board.size != new.board.size) {
            invalidateRoot()
            return
        }
        if (view.isPassive) return
        val changed =
            (0 until new.board.size.cellCount).filter { index ->
                val wasSelected = index == old.selected
                val isSelected = index == new.selected
                val selectionChanged = wasSelected != isSelected
                val wordsChanged = old.marks != new.marks && describe(old, index) != describe(new, index)
                selectionChanged || wordsChanged || old.board[index] != new.board[index]
            }
        if (changed.size > MAX_CELL_EVENTS) invalidateRoot() else changed.forEach(::invalidateVirtualView)
    }

    private fun describe(
        render: BoardRender,
        index: Int,
    ): String {
        val resources = view.resources
        val cell = render.board[index]
        val position = render.board.position(index)
        val content =
            when {
                cell.value == null -> withNotes(resources.getString(R.string.cell_empty), render, index)
                cell.origin == CellOrigin.GIVEN -> resources.getString(R.string.cell_given, cell.value.toSudokuDigitChar())
                cell.origin == CellOrigin.HINT -> resources.getString(R.string.cell_hint, cell.value.toSudokuDigitChar())
                cell.error -> resources.getString(R.string.cell_wrong, cell.value.toSudokuDigitChar())
                else -> cell.value.toSudokuDigitChar().toString()
            }
        return resources.getString(
            R.string.cell_description,
            position.row + 1,
            position.column + 1,
            withMarks(content, render.marks, index),
        )
    }

    private fun withNotes(
        content: String,
        render: BoardRender,
        index: Int,
    ): String {
        val missing = render.missingNotesOf(index)
        val own = render.notesOf(index) - missing
        val withOwn = if (own.isEmpty()) content else view.resources.getString(R.string.cell_notes, content, own.spoken())
        return if (missing.isEmpty()) withOwn else view.resources.getString(R.string.cell_missing_notes, withOwn, missing.spoken())
    }

    private fun withMarks(
        content: String,
        marks: BoardMarks?,
        index: Int,
    ): String {
        if (marks == null) return content
        val resources = view.resources
        val withReason = if (marks.isReason(index)) resources.getString(R.string.cell_reason, content) else content
        val withTarget = if (index == marks.target) resources.getString(R.string.cell_target, withReason) else withReason
        val withSpots =
            if (marks.hasTwoGroups) {
                withTarget
                    .withEach(marks.digitsFilledIn(index), R.string.cell_note_filled)
                    .withEach(marks.digitsOutlinedIn(index), R.string.cell_note_outlined)
            } else {
                withTarget
            }
        return withSpots.withEach(marks.digitsRuledOutIn(index), R.string.cell_ruled_out)
    }

    private fun String.withEach(
        notes: NoteMask,
        @StringRes text: Int,
    ): String = notes.digits.fold(this) { before, digit -> view.resources.getString(text, before, digit.toSudokuDigitChar()) }

    private fun NoteMask.spoken(): String = digits.joinToString(", ") { it.toSudokuDigitChar().toString() }
}
