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

import de.lemke.sudoku.domain.model.SudokuSize
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

private const val CELL_PADDING = 0.06f
private const val THIN_LINE_DP = 1f
private const val BOX_LINE_DP = 2f
private const val BORDER_DP = 2f
private const val RING_DP = 3f
private const val RING_SHARE = 0.07f
private const val AREA_LINE_DP = 2f
private const val AREA_LINE_SHARE = 0.05f
private const val CLEARANCE_SHARE = 0.02f

data class BoardMetrics(
    val side: Float,
    val cornerRadius: Float,
    val thinLine: Float,
    val boxLine: Float,
    val border: Float,
    val ring: Float,
    val areaLine: Float,
) {
    fun lineWidth(isBoxLine: Boolean): Float = if (isBoxLine) boxLine else thinLine

    companion object {
        fun of(
            side: Float,
            cornerRadius: Float,
            density: Float,
        ) = BoardMetrics(
            side = side,
            cornerRadius = cornerRadius,
            thinLine = wholePixels(THIN_LINE_DP * density),
            boxLine = wholePixels(BOX_LINE_DP * density),
            border = wholePixels(BORDER_DP * density),
            ring = wholePixels(RING_DP * density),
            areaLine = wholePixels(AREA_LINE_DP * density),
        )

        private fun wholePixels(value: Float): Float = value.roundToInt().coerceAtLeast(1).toFloat()
    }
}

class BoardGeometry(
    val size: SudokuSize,
    val metrics: BoardMetrics,
) {
    val cornerRadius = minOf(metrics.cornerRadius, metrics.side / 2)

    private val outerCells = setOf(0, size.value - 1, size.cellCount - size.value, size.cellCount - 1)

    /** The cells that lose a part of their box to the rounded corner. */
    val cornerCells: Set<Int> =
        (0 until size.cellCount)
            .filter { index ->
                val box = cellBox(index)
                listOf(box.left, box.right).any { x -> listOf(box.top, box.bottom).any { y -> overhang(index, x, y) > 0f } }
            }.toSet()

    /** The width of the line around the area of an explanation. */
    val areaLineWidth: Float = minOf(AREA_LINE_SHARE * metrics.side / size.value, metrics.areaLine)

    fun edge(i: Int): Float = (i * metrics.side / size.value).roundToInt().toFloat()

    fun cellBox(index: Int): Box {
        val row = index / size.value
        val col = index % size.value
        return Box(edge(col), edge(row), edge(col + 1), edge(row + 1))
    }

    fun contentBox(index: Int): Box {
        val box = cellBox(index)
        val padding = CELL_PADDING * box.width
        return box.inset(padding, padding, padding, padding)
    }

    /**
     * The box whose center a number with this [outline] takes: the one of its cell. If the rounded corner or the ring along it would
     * touch the number, the box moves to the middle of the board as far as it must, but never over the edge of the cell.
     */
    fun valueBox(
        index: Int,
        outline: List<InkDot>,
    ): Box {
        val box = cellBox(index)
        if (index !in cornerCells) return box
        val (towardsX, towardsY) = inward(index)
        val needed = outline.fold(0f) { most, dot -> maxOf(most, overhang(index, box.centerX + dot.x, box.centerY + dot.y, dot.radius)) }
        val innerHalf = outline.fold(0f) { most, dot -> maxOf(most, maxOf(dot.x * towardsX, dot.y * towardsY) + dot.radius) }
        val shift = minOf(needed, box.width / 2 - innerHalf)
        return box.inset(shift * towardsX, shift * towardsY, -shift * towardsX, -shift * towardsY)
    }

    /** The content box at a [share] of its size, in the corner of the cell that is next to the middle of the board. */
    fun contentBox(
        index: Int,
        share: Float,
    ): Box {
        val content = contentBox(index)
        val (towardsX, towardsY) = inward(index)
        val cutX = (1 - share) * content.width * towardsX
        val cutY = (1 - share) * content.height * towardsY
        return content.inset(maxOf(cutX, 0f), maxOf(cutY, 0f), maxOf(-cutX, 0f), maxOf(-cutY, 0f))
    }

    /** Whether [outline], drawn around a point, stays clear of the rounded corner and of the ring that follows it. */
    fun isClear(
        index: Int,
        centerX: Float,
        centerY: Float,
        outline: List<InkDot>,
    ): Boolean = outline.all { overhang(index, centerX + it.x, centerY + it.y, it.radius) == 0f }

    fun ringWidth(index: Int): Float = minOf(RING_SHARE * cellBox(index).width, metrics.ring)

    fun indexAt(
        x: Float,
        y: Float,
    ): Int? {
        if (!isInSquare(x, y)) return null
        val col = (0 until size.value).first { x < edge(it + 1) }
        val row = (0 until size.value).first { y < edge(it + 1) }
        return row * size.value + col
    }

    /** Whether the point lies inside the rounded outline of the board. */
    fun contains(
        x: Float,
        y: Float,
    ): Boolean {
        if (!isInSquare(x, y)) return false
        val side = metrics.side
        val dx = x - x.coerceIn(cornerRadius, side - cornerRadius)
        val dy = y - y.coerceIn(cornerRadius, side - cornerRadius)
        return dx * dx + dy * dy <= cornerRadius * cornerRadius
    }

    private fun isInSquare(
        x: Float,
        y: Float,
    ): Boolean = x >= 0f && y >= 0f && x < metrics.side && y < metrics.side

    /** The directions from the cell to the middle of the board, each 1, -1 or 0. */
    private fun inward(index: Int): Pair<Float, Float> {
        val box = cellBox(index)
        return sign(metrics.side / 2 - box.centerX) to sign(metrics.side / 2 - box.centerY)
    }

    /** How far a dot must move to the middle, by the same way in both directions, until the rounded corner leaves it clear. */
    private fun overhang(
        index: Int,
        x: Float,
        y: Float,
        radius: Float = 0f,
    ): Float {
        val reach = (clearRadius(index) - radius).coerceAtLeast(0f)
        val dx = abs(x - x.coerceIn(cornerRadius, metrics.side - cornerRadius))
        val dy = abs(y - y.coerceIn(cornerRadius, metrics.side - cornerRadius))
        if (dx == 0f || dy == 0f || hypot(dx, dy) <= reach) return 0f
        val difference = dx - dy
        return (dx + dy - sqrt((2 * reach * reach - difference * difference).coerceAtLeast(0f))) / 2
    }

    private fun clearRadius(index: Int): Float {
        val ring = if (index in outerCells) ringWidth(index) else 0f
        return cornerRadius - metrics.border - ring - CLEARANCE_SHARE * cellBox(index).width
    }
}
