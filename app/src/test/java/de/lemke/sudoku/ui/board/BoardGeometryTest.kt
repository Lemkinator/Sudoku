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
) = BoardGeometry(size, BoardMetrics(side, cornerRadius, thinLine = 1f, boxLine = 2f, border = 2f, ring = 3f, areaLine = 2f))

private fun outline(
    halfWidth: Float,
    halfHeight: Float,
) = listOf(-halfWidth, halfWidth).flatMap { x -> listOf(-halfHeight, halfHeight).map { y -> InkDot(x, y) } }

class BoardGeometryTest : ShouldSpec(
    {
        val g9 = geometry(SudokuSize.NINE, 900f, 78f)
        val g1000 = geometry(SudokuSize.NINE, 1000f, 78f)
        val g16 = geometry(SudokuSize.SIXTEEN, 1152f, 78f)
        val g4 = geometry(SudokuSize.FOUR, 200f, 78f)
        val phone9 = BoardGeometry(SudokuSize.NINE, BoardMetrics.of(945f, 68.25f, density = 2.625f))
        val metrics16 = BoardMetrics(1600f, 130f, thinLine = 0f, boxLine = 0f, border = 0f, ring = 0f, areaLine = 2f)
        val large16 = BoardGeometry(SudokuSize.SIXTEEN, metrics16)
        val square4 = geometry(SudokuSize.FOUR, 4f, 0f)

        should("9x9 edges of a 1000 px board") { (0..3).map(g1000::edge) shouldBe listOf(0f, 111f, 222f, 333f) }

        should("end the last edge on the board side") { g1000.edge(9) shouldBe 1000f }

        should("tile the board with cell boxes") {
            g1000.cellBox(1) shouldBe Box(111f, 0f, 222f, 111f)
            g1000.cellBox(10) shouldBe Box(111f, 111f, 222f, 222f)
        }

        should("the center of a 9x9 corner number equals the center of its row and column") {
            val digit = outline(halfWidth = 18f, halfHeight = 23f)

            listOf(0 to 4, 8 to 4, 72 to 76, 80 to 76).forEach { (corner, sameRow) ->
                phone9.valueBox(corner, digit).centerY shouldBe phone9.valueBox(sameRow, digit).centerY
            }
            listOf(0 to 36, 8 to 44, 72 to 36, 80 to 44).forEach { (corner, sameColumn) ->
                phone9.valueBox(corner, digit).centerX shouldBe phone9.valueBox(sameColumn, digit).centerX
            }
        }

        should("a number that the arc would touch moves by the same way in both directions until it is clear") {
            val digit = outline(halfWidth = 30f, halfHeight = 30f)

            large16.valueBox(0, digit).shouldBeCloseTo(Box(19.4903f, 19.4903f, 119.4903f, 119.4903f))
            large16.valueBox(15, digit).shouldBeCloseTo(Box(1480.5097f, 19.4903f, 1580.5097f, 119.4903f))
            large16.valueBox(240, digit).shouldBeCloseTo(Box(19.4903f, 1480.5097f, 119.4903f, 1580.5097f))
            large16.valueBox(255, digit).shouldBeCloseTo(Box(1480.5097f, 1480.5097f, 1580.5097f, 1580.5097f))
        }

        should("only the part of a number next to the arc counts") {
            val withoutThatPart = outline(halfWidth = 30f, halfHeight = 30f).filterNot { it.x < 0f && it.y < 0f }

            large16.valueBox(0, withoutThatPart) shouldBe Box(0f, 0f, 100f, 100f)
        }

        should("a number never leaves its cell to get clear of the arc") {
            val digit = outline(halfWidth = 35f, halfHeight = 30f)

            large16.valueBox(0, digit).shouldBeCloseTo(Box(15f, 15f, 115f, 115f))
        }

        should("a character without an outline stays in the middle") { large16.valueBox(0, emptyList()) shouldBe Box(0f, 0f, 100f, 100f) }

        should("a number beside a corner cell stays in the middle") {
            large16.valueBox(1, outline(halfWidth = 30f, halfHeight = 30f)) shouldBe Box(100f, 0f, 200f, 100f)
            large16.valueBox(17, outline(halfWidth = 30f, halfHeight = 30f)) shouldBe Box(100f, 100f, 200f, 200f)
        }

        should("the content box has the same padding in every cell") {
            g9.contentBox(0).shouldBeCloseTo(Box(6f, 6f, 94f, 94f))
            g9.contentBox(80).shouldBeCloseTo(Box(806f, 806f, 894f, 894f))
        }

        should("a smaller content box stays in the corner of the cell next to the middle") {
            g9.contentBox(0, share = 0.5f).shouldBeCloseTo(Box(50f, 50f, 94f, 94f))
            g9.contentBox(8, share = 0.5f).shouldBeCloseTo(Box(806f, 50f, 850f, 94f))
            g9.contentBox(72, share = 0.5f).shouldBeCloseTo(Box(50f, 806f, 94f, 850f))
            g9.contentBox(80, share = 0.5f).shouldBeCloseTo(Box(806f, 806f, 850f, 850f))
        }

        should("the radius of a dot takes room too") {
            g9.isClear(0, 30f, 30f, listOf(InkDot(0f, 0f, radius = 3f))) shouldBe true
            g9.isClear(0, 30f, 30f, listOf(InkDot(0f, 0f, radius = 4f))) shouldBe false
        }

        should("the ring takes room in a corner cell only") {
            val dot = listOf(InkDot(0f, 0f))

            g16.isClear(0, 73f, 5f, dot) shouldBe false
            g16.isClear(1, 73f, 5f, dot) shouldBe true
        }

        should("9x9 corner cells are the four corners") { g9.cornerCells shouldBe setOf(0, 8, 72, 80) }

        should("16x16 cell 17 has padding only") { g16.contentBox(17).shouldBeCloseTo(Box(76.32f, 76.32f, 139.68f, 139.68f)) }

        should("16x16 arc cells are the corners and their neighbors") {
            g16.cornerCells shouldBe setOf(0, 1, 16, 14, 15, 31, 224, 240, 241, 239, 254, 255)
        }

        should("4x4 arc cells are all but the middle ones") {
            g4.cornerCells shouldBe setOf(0, 1, 2, 3, 4, 7, 8, 11, 12, 13, 14, 15)
        }

        should("a board without rounded corners has padding only") {
            square4.cornerCells shouldBe emptySet()
            square4.contentBox(0).shouldBeCloseTo(Box(0.06f, 0.06f, 0.94f, 0.94f))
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
                BoardMetrics(900f, 78f, thinLine = 3f, boxLine = 5f, border = 5f, ring = 8f, areaLine = 5f)
        }

        should("keep every line at least one pixel") {
            BoardMetrics.of(300f, 26f, density = 0.3f) shouldBe
                BoardMetrics(300f, 26f, thinLine = 1f, boxLine = 1f, border = 1f, ring = 1f, areaLine = 1f)
        }

        should("cap the ring at 3 dp on large cells") {
            listOf(SudokuSize.FOUR, SudokuSize.NINE, SudokuSize.SIXTEEN).map {
                BoardGeometry(it, BoardMetrics.of(900f, 78f, density = 1f)).ringWidth(0)
            } shouldBe listOf(3f, 3f, 3f)
        }

        should("cap the line around an area at 2 dp and thin it on small cells") {
            BoardGeometry(SudokuSize.NINE, BoardMetrics.of(900f, 78f, density = 1f)).areaLineWidth shouldBe 2f
            BoardGeometry(SudokuSize.SIXTEEN, BoardMetrics.of(320f, 26f, density = 1f)).areaLineWidth shouldBe 1f
        }

        should("thin the ring to a share of a small cell") {
            BoardGeometry(SudokuSize.SIXTEEN, BoardMetrics.of(391f, 26f, density = 1f)).ringWidth(1).toDouble() shouldBe
                (1.75 plusOrMinus TOLERANCE)
        }
    },
)
