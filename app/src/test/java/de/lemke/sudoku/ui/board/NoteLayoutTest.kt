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
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import kotlin.math.abs
import kotlin.math.hypot

private const val TOLERANCE = 1e-3f
private val content = Box(6f, 6f, 94f, 94f)

private fun Float.shouldBeNear(expected: Float) =
    withClue("expected $expected but was $this") { (abs(this - expected) <= TOLERANCE) shouldBe true }

private fun Box.shouldBeNear(expected: Box) {
    left.shouldBeNear(expected.left)
    top.shouldBeNear(expected.top)
    right.shouldBeNear(expected.right)
    bottom.shouldBeNear(expected.bottom)
}

/** Whether a dot of a corner cell stays clear of the border line, of the arc and of the ring that follows it. */
private fun BoardGeometry.shouldShowClear(
    index: Int,
    x: Float,
    y: Float,
    radius: Float = 0f,
) {
    val cell = cellBox(index)
    val ring = ringWidth(index)
    val edge = metrics.border + ring
    val fromSide = minOf(x, metrics.side - x)
    val fromTop = minOf(y, metrics.side - y)
    withClue("$size, side ${metrics.side}, cell $index, dot at $x, $y with radius $radius") {
        fromSide - radius shouldBeGreaterThanOrEqual edge
        fromTop - radius shouldBeGreaterThanOrEqual edge
        x - radius shouldBeGreaterThanOrEqual cell.left + ring
        y - radius shouldBeGreaterThanOrEqual cell.top + ring
        x + radius shouldBeLessThanOrEqual cell.right - ring
        y + radius shouldBeLessThanOrEqual cell.bottom - ring
        if (fromSide < cornerRadius && fromTop < cornerRadius) {
            hypot(cornerRadius - fromSide, cornerRadius - fromTop) + radius shouldBeLessThanOrEqual cornerRadius - edge
        }
    }
}

/** The corners of a bold digit of [textSize] around the middle of [box]. */
private fun BoardGeometry.shouldShowDigitClear(
    index: Int,
    box: Box,
    textSize: Float,
) {
    for (x in listOf(-0.28f, 0.28f)) {
        for (y in listOf(-0.36f, 0.36f)) shouldShowClear(index, box.centerX + x * textSize, box.centerY + y * textSize)
    }
}

private fun board(
    size: SudokuSize,
    side: Float,
) = BoardGeometry(size, BoardMetrics.of(side, 26f, density = 1f))

private val BoardGeometry.corners: List<Int>
    get() = listOf(0, size.value - 1, size.cellCount - size.value, size.cellCount - 1)

class NoteLayoutTest : ShouldSpec(
    {
        should("pick the grid side by count") {
            listOf(0, 1, 2, 4, 5, 9, 10, 16).map(::noteGridSide) shouldBe listOf(0, 2, 2, 2, 3, 3, 4, 4)
        }

        should("size the value text at 0.62 of the cell") { valueTextSize(100f).shouldBeNear(62f) }

        should("size one note by the 2x2 slot") { noteTextSize(content, 1, 62f).shouldBeNear(30.8f) }

        should("put a single note in the top left slot of the 2x2 grid") {
            noteSlots(content, 1) shouldBe listOf(Box(6f, 6f, 50f, 50f))
        }

        should("size four notes by their slot") {
            noteTextSize(content, 4, 62f).shouldBeNear(30.8f)
            noteSlots(content, 4)[3].shouldBeNear(Box(50f, 50f, 94f, 94f))
        }

        should("size nine notes by their slot") {
            noteTextSize(content, 9, 62f).shouldBeNear(20.533f)
            noteSlots(content, 9)[4].shouldBeNear(Box(35.333f, 35.333f, 64.667f, 64.667f))
        }

        should("fill the first three slots of the 2x2 grid for three notes") {
            val slots = noteSlots(content, 3)
            slots.size shouldBe 3
            slots[0].shouldBeNear(Box(6f, 6f, 50f, 50f))
            slots[1].shouldBeNear(Box(50f, 6f, 94f, 50f))
            slots[2].shouldBeNear(Box(6f, 50f, 50f, 94f))
        }

        should("size sixteen notes in a 16x16 cell") {
            noteTextSize(Box(0f, 0f, 63.36f, 63.36f), 16, 44.64f).shouldBeNear(11.088f)
        }

        should("size a single note on 4x4 by the 2x2 slot") {
            noteTextSize(Box(13.5f, 13.5f, 211.5f, 211.5f), 1, 139.5f).shouldBeNear(69.3f)
        }

        should("center the grid in a content box that is wider than tall") {
            noteSlots(Box(0f, 0f, 100f, 50f), 4)[0].shouldBeNear(Box(25f, 0f, 50f, 25f))
        }

        should("give a single big note the whole cell and more of them the usual grid") {
            listOf(1, 2, 4, 5).map(::bigNoteGridSide) shouldBe listOf(1, 2, 2, 3)
            noteSlots(content, 1, bigNoteGridSide(1)).single().shouldBeNear(content)
            bigNoteTextSize(content, 1).shouldBeNear(61.6f)
            bigNoteTextSize(content, 2).shouldBeNear(30.8f)
        }

        should("keep the number of a corner cell clear") {
            val boards =
                listOf(150f, 340f, 800f).flatMap { listOf(board(SudokuSize.FOUR, it), board(SudokuSize.NINE, it)) } +
                    listOf(340f, 800f).map { board(SudokuSize.SIXTEEN, it) }
            for (board in boards) {
                for (index in board.corners) {
                    val cell = board.cellBox(index)
                    board.shouldShowDigitClear(index, cell, valueTextSize(cell.width))
                }
            }
        }

        should("keep plain and marked notes of a corner cell clear") {
            val boards =
                listOf(150f, 340f, 800f).map { board(SudokuSize.NINE, it) } +
                    listOf(340f, 800f).map { board(SudokuSize.SIXTEEN, it) }
            for (board in boards) {
                for (index in board.corners) {
                    val box = board.noteBox(index)
                    val count = board.size.value
                    val textSize = noteTextSize(box, count, valueTextSize(board.cellBox(index).width))
                    for (slot in noteSlots(box, count)) {
                        val reach = 0.4f * slot.width
                        board.shouldShowDigitClear(index, slot, textSize)
                        board.shouldShowClear(index, slot.centerX, slot.centerY, radius = 0.48f * slot.width)
                        board.shouldShowClear(index, slot.centerX - reach, slot.centerY - reach, radius = 0.04f * slot.width)
                        board.shouldShowClear(index, slot.centerX + reach, slot.centerY + reach, radius = 0.04f * slot.width)
                    }
                }
            }
        }

        should("keep the plain notes of a 4x4 corner cell clear") {
            for (board in listOf(340f, 800f).map { board(SudokuSize.FOUR, it) }) {
                for (index in board.corners) {
                    val box = board.noteBox(index)
                    val textSize = noteTextSize(box, 4, valueTextSize(board.cellBox(index).width))
                    for (slot in noteSlots(box, 4)) board.shouldShowDigitClear(index, slot, textSize)
                }
            }
        }

        should("have no slots and no text for zero notes") {
            noteSlots(content, 0) shouldBe emptyList()
            noteTextSize(content, 0, 62f).shouldBeNear(0f)
        }
    },
)
