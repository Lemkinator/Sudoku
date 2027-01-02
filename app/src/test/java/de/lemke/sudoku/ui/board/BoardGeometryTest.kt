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
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe

private const val TOLERANCE = 1e-3

private fun Box.shouldBeCloseTo(expected: Box) {
    left.toDouble() shouldBe (expected.left.toDouble() plusOrMinus TOLERANCE)
    top.toDouble() shouldBe (expected.top.toDouble() plusOrMinus TOLERANCE)
    right.toDouble() shouldBe (expected.right.toDouble() plusOrMinus TOLERANCE)
    bottom.toDouble() shouldBe (expected.bottom.toDouble() plusOrMinus TOLERANCE)
}

private fun geometry(
    size: SudokuSize,
    side: Float,
    cornerRadius: Float,
) = BoardGeometry(size, BoardMetrics(side, cornerRadius, thinLine = 1f, boxLine = 2f, border = 2f, ring = 3f))

class BoardGeometryTest : ShouldSpec(
    {
        val g9 = geometry(SudokuSize.NINE, 900f, 78f)
        val g1000 = geometry(SudokuSize.NINE, 1000f, 78f)
        val g16 = geometry(SudokuSize.SIXTEEN, 1152f, 78f)
        val g4 = geometry(SudokuSize.FOUR, 200f, 78f)
        val square4 = geometry(SudokuSize.FOUR, 4f, 0f)

        should("9x9 edges of a 1000 px board") { (0..3).map(g1000::edge) shouldBe listOf(0f, 111f, 222f, 333f) }

        should("end the last edge on the board side") { g1000.edge(9) shouldBe 1000f }

        should("tile the board with cell boxes") {
            g1000.cellBox(1) shouldBe Box(111f, 0f, 222f, 111f)
            g1000.cellBox(10) shouldBe Box(111f, 111f, 222f, 222f)
        }

        should("round a board by half a cell at most") {
            listOf(g4, g9, g16).map { it.cornerRadius } shouldBe listOf(25f, 50f, 36f)
            geometry(SudokuSize.NINE, 9000f, 78f).cornerRadius shouldBe 78f
        }

        should("the content box has the same padding in every cell") {
            g9.contentBox(0).shouldBeCloseTo(Box(6f, 6f, 94f, 94f))
            g9.contentBox(80).shouldBeCloseTo(Box(806f, 806f, 894f, 894f))
        }

        should("notes of a 9x9 corner cell are smaller and further in") {
            g9.noteBox(0).shouldBeCloseTo(Box(27f, 27f, 93f, 93f))
            g9.noteBox(8).shouldBeCloseTo(Box(807f, 27f, 873f, 93f))
            g9.noteBox(72).shouldBeCloseTo(Box(27f, 807f, 93f, 873f))
            g9.noteBox(80).shouldBeCloseTo(Box(807f, 807f, 873f, 873f))
        }

        should("notes of a 16x16 corner cell are smaller and further in") {
            g16.noteBox(0).shouldBeCloseTo(Box(19.44f, 19.44f, 66.96f, 66.96f))
        }

        should("notes of any other cell fill the content box") {
            listOf(1, 9, 40).map(g9::noteBox) shouldBe listOf(1, 9, 40).map(g9::contentBox)
        }

        should("notes of a 4x4 corner cell fill the content box") {
            listOf(0, 3, 12, 15).map(g4::noteBox) shouldBe listOf(0, 3, 12, 15).map(g4::contentBox)
        }

        should("a tap in the cut corner hits nothing") { g9.contains(5f, 5f) shouldBe false }

        should("a tap in the cut bottom-right corner hits nothing") { g9.contains(895f, 895f) shouldBe false }

        should("a tap inside the arc hits the corner cell") {
            g9.contains(850f, 50f) shouldBe true
            g9.indexAt(850f, 50f) shouldBe 8
        }

        should("the center hits cell 40") { g9.indexAt(450f, 450f) shouldBe 40 }

        should("a tap on the top edge between the corners hits the first row") { g9.indexAt(450f, 0f) shouldBe 4 }

        should("a tap on the left edge hits the first column") { g9.indexAt(0f, 450f) shouldBe 36 }

        should("a tap on a shared cell edge hits the cell after it") { g9.indexAt(100f, 100f) shouldBe 10 }

        should("a tap just inside the far edge hits the last cell of the row") { g9.indexAt(899.5f, 450f) shouldBe 44 }

        should("a tap outside the board hits nothing") {
            val outside = listOf(-1f to 450f, 450f to -1f, 900f to 450f, 450f to 900f)

            outside.map { (x, y) -> g9.indexAt(x, y) } shouldBe listOf(null, null, null, null)
            outside.map { (x, y) -> g9.contains(x, y) } shouldBe listOf(false, false, false, false)
        }

        should("a tap on the corner of a square board hits the corner cell") { square4.indexAt(0f, 0f) shouldBe 0 }

        should("round line weights to whole pixels") {
            BoardMetrics.of(900f, 78f, density = 2.625f) shouldBe
                BoardMetrics(900f, 78f, thinLine = 3f, boxLine = 5f, border = 5f, ring = 8f)
        }

        should("keep every line at least one pixel") {
            BoardMetrics.of(300f, 26f, density = 0.3f) shouldBe
                BoardMetrics(300f, 26f, thinLine = 1f, boxLine = 1f, border = 1f, ring = 1f)
        }

        should("cap the ring at 3 dp on large cells") {
            listOf(SudokuSize.FOUR, SudokuSize.NINE, SudokuSize.SIXTEEN).map {
                BoardGeometry(it, BoardMetrics.of(900f, 78f, density = 1f)).ringWidth(0)
            } shouldBe listOf(3f, 3f, 3f)
        }

        should("thin the ring to a share of a small cell") {
            BoardGeometry(SudokuSize.SIXTEEN, BoardMetrics.of(391f, 26f, density = 1f)).ringWidth(1).toDouble() shouldBe
                (1.75 plusOrMinus TOLERANCE)
        }
    },
)
