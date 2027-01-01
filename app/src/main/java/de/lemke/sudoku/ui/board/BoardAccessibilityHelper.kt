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
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.customview.widget.ExploreByTouchHelper
import de.lemke.sudoku.R

private const val NO_VIEW = ExploreByTouchHelper.INVALID_ID
private const val MAX_CELL_EVENTS = 8

class BoardAccessibilityHelper(private val view: SudokuBoardView) : ExploreByTouchHelper(view) {
    private val describer = BoardDescriber(view.resources)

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
        node.contentDescription = describer.describe(render, virtualViewId)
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
            node.contentDescription = view.contentDescription ?: describer.describe(render.board.size)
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
                val wordsChanged = old.marks != new.marks && describer.describe(old, index) != describer.describe(new, index)
                selectionChanged || wordsChanged || old.board[index] != new.board[index]
            }
        if (changed.size > MAX_CELL_EVENTS) invalidateRoot() else changed.forEach(::invalidateVirtualView)
    }
}
