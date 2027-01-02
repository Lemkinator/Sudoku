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
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlin.math.abs

private const val TOLERANCE = 1e-3f
private val content = Box(6f, 6f, 94f, 94f)

private fun Float.shouldBeWithin(
    expected: Float,
    tolerance: Float,
) = withClue("expected $expected but was $this") { (abs(this - expected) <= tolerance) shouldBe true }

private fun Float.shouldBeNear(expected: Float) = shouldBeWithin(expected, TOLERANCE)

private fun Box.shouldBeNear(expected: Box) {
    left.shouldBeNear(expected.left)
    top.shouldBeNear(expected.top)
    right.shouldBeNear(expected.right)
    bottom.shouldBeNear(expected.bottom)
}

private val digit = listOf(-0.27f, 0.27f).flatMap { x -> listOf(-0.355f, 0.355f).map { y -> InkDot(x, y) } }
private val spot = listOf(InkDot(0f, 0f, 0.48f))

private fun phone(size: SudokuSize) = BoardGeometry(size, BoardMetrics.of(945f, 68.25f, density = 2.625f))

private fun notes(
    count: Int,
    mark: List<InkDot> = emptyList(),
) = List(count) { NoteInk(digit, mark) }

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

        should("keep the grid of any other cell at the edge of the board") {
            val board = phone(SudokuSize.NINE)
            val grid = board.noteGrid(1, notes(9), side = 3, textSize = 21.56f)

            grid.slots shouldBe noteSlots(board.contentBox(1), 9)
            grid.textSize shouldBe 21.56f
        }

        should("keep the grid of a corner cell whose notes are clear of the arc") {
            val board = phone(SudokuSize.NINE)
            val grid = board.noteGrid(80, notes(5), side = 3, textSize = 21.56f)

            grid.slots shouldBe noteSlots(board.contentBox(80), 5)
            grid.textSize shouldBe 21.56f
        }

        should("move the slots of a corner cell together and keep the size of the digits") {
            val grid = phone(SudokuSize.NINE).noteGrid(0, notes(9), side = 3, textSize = 21.56f)

            grid.textSize shouldBe 21.56f
            grid.slots[0].width.shouldBeWithin(24.694f, 0.02f)
            grid.slots[8].right.shouldBeNear(98.7f)
            grid.slots[8].bottom.shouldBeNear(98.7f)
        }

        should("move the slots closer together for a spot around the digits") {
            val board = phone(SudokuSize.NINE)
            val plain = board.noteGrid(0, notes(2), side = 2, textSize = 32.34f)
            val marked = board.noteGrid(0, notes(2, spot), side = 2, textSize = 32.34f)

            plain.slots[0].width.shouldBeWithin(38.902f, 0.02f)
            marked.slots[0].width.shouldBeWithin(37.233f, 0.02f)
            marked.textSize shouldBe 32.34f
        }

        should("shrink the digits only where their slots get too small for them") {
            val grid = phone(SudokuSize.SIXTEEN).noteGrid(0, notes(16), side = 4, textSize = 9.086f)

            grid.textSize shouldBeLessThan 9.086f
            grid.textSize.shouldBeWithin(0.9f * grid.slots[0].width, 0.001f)
            grid.slots[0].width.shouldBeWithin(7.45f, 0.02f)
        }

        should("know what the marks of a note cover") {
            NoteMark.PLAIN.ink() shouldBe emptyList()
            NoteMark(NoteSpot.FILLED, ruledOut = false, pale = false).ink() shouldBe listOf(InkDot(0f, 0f, 0.5f))
            NoteMark(NoteSpot.OUTLINED, ruledOut = false, pale = false).ink().map { it.x to it.y } shouldBe
                listOf(-0.28f to -0.28f, -0.28f to 0.28f, 0.28f to -0.28f, 0.28f to 0.28f)
            NoteMark(NoteSpot.NONE, ruledOut = true, pale = false).ink() shouldBe
                listOf(InkDot(0f, 0f, 0.5f), InkDot(-0.46f, -0.46f, 0.055f), InkDot(0.46f, 0.46f, 0.055f))
            NoteMark(NoteSpot.FILLED, ruledOut = true, pale = false).ink() shouldBe
                listOf(InkDot(0f, 0f, 0.5f), InkDot(-0.33f, -0.33f, 0.055f), InkDot(0.33f, 0.33f, 0.055f))
        }

        should("give a marked digit more size, as far as its slot allows") {
            val board = phone(SudokuSize.NINE)

            board.noteGrid(1, notes(9), side = 3, textSize = 21.56f).markedTextSize.shouldBeNear(25.225f)
            val slot = noteSlots(board.contentBox(1), 9).first()
            board.noteGrid(1, notes(9), side = 3, textSize = 26f).markedTextSize.shouldBeNear(0.9f * slot.width)
        }

        should("have no slots and no text for zero notes") {
            noteSlots(content, 0) shouldBe emptyList()
            noteTextSize(content, 0, 62f).shouldBeNear(0f)
        }
    },
)
