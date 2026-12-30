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
import io.kotest.matchers.shouldBe

private const val SIDE = 900f

class BoardZoomTest : ShouldSpec(
    {
        val doubled = BoardZoom(2f, -450f, -450f)

        should("start at the full board") { BoardZoom() shouldBe BoardZoom(1f, 0f, 0f) }

        should("scale around the focus") { BoardZoom().scaledBy(2f, 450f, 450f, SIDE) shouldBe doubled }

        should("keep the board point below an off-center focus") {
            val zoom = BoardZoom().scaledBy(2f, 300f, 600f, SIDE)

            zoom shouldBe BoardZoom(2f, -300f, -600f)
            zoom.toBoardX(300f) to zoom.toBoardY(600f) shouldBe (300f to 600f)
        }

        should("stop at three times the size") { BoardZoom().scaledBy(10f, 0f, 0f, SIDE) shouldBe BoardZoom(3f, 0f, 0f) }

        should("return to the full board") { doubled.scaledBy(0.1f, 450f, 450f, SIDE) shouldBe BoardZoom() }

        should("leave no empty edge when it shrinks away from a corner") {
            BoardZoom(3f, 0f, -1800f).scaledBy(0.5f, 900f, 0f, SIDE) shouldBe BoardZoom(1.5f, 0f, -450f)
        }

        should("pan with the finger") { doubled.pannedBy(100f, -50f, SIDE) shouldBe BoardZoom(2f, -350f, -500f) }

        should("stop the pan at the board edges") { doubled.pannedBy(2000f, -2000f, SIDE) shouldBe BoardZoom(2f, 0f, -900f) }

        should("not pan the full board") { BoardZoom().pannedBy(100f, 100f, SIDE) shouldBe BoardZoom() }

        should("map a box to the view and points back to the board") {
            val zoom = BoardZoom(2f, -350f, -500f)

            zoom.toView(Box(400f, 300f, 500f, 400f)) shouldBe Box(450f, 100f, 650f, 300f)
            zoom.toBoardX(450f) to zoom.toBoardY(100f) shouldBe (400f to 300f)
        }

        should("zoom only 16x16 boards") {
            SudokuSize.entries.filter { it.isZoomable } shouldBe listOf(SudokuSize.SIXTEEN)
        }
    },
)
