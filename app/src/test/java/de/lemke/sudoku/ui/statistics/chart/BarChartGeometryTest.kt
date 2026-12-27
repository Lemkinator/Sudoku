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

package de.lemke.sudoku.ui.statistics.chart

import de.lemke.sudoku.ui.board.Box
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe

private const val RED = 1
private const val BLUE = 2

private val PLOT = Box(0f, 0f, 280f, 100f)

private fun chart(
    vararg bars: List<Int>,
    showAxis: Boolean = true,
) = BarChart(
    bars =
        bars.map { counts ->
            val segments = counts.mapIndexed { index, count -> BarSegment(count, if (index == 0) RED else BLUE) }
            Bar(segments, label = null, strongLabel = false, value = null, description = "")
        },
    showAxis = showAxis,
)

private fun week(vararg counts: Int) = chart(*counts.map { listOf(it) }.toTypedArray())

class BarChartGeometryTest : ShouldSpec(
    {
        should("step the axis in 1, 2 and 5") {
            listOf(0, 1, 2, 3, 4, 5, 10, 13, 41).map(::axisStep) shouldBe listOf(1, 1, 1, 2, 2, 5, 5, 10, 50)
        }

        should("give every bar its slot and at most 20 dp next to an axis") {
            val geometry = BarChartGeometry(PLOT, density = 1f, week(2, 4, 0, 1, 1, 1, 1))

            geometry.slots.size shouldBe 7
            geometry.slots[0] shouldBe Box(0f, 0f, 40f, 100f)
            geometry.blocks[0].single().box shouldBe Box(10f, 50f, 30f, 100f)
            geometry.blocks[0].single().radius shouldBe 4f
            geometry.blocks[2] shouldBe emptyList()
            geometry.gridLines shouldBe listOf(GridLine(0, 100f), GridLine(2, 50f), GridLine(4, 0f))
        }

        should("fill the plot with the highest bar without an axis, at most 34 dp wide") {
            val geometry = BarChartGeometry(Box(0f, 0f, 280f, 90f), density = 1f, chart(listOf(3), listOf(6), showAxis = false))

            geometry.blocks[1].single().box shouldBe Box(193f, 0f, 227f, 90f)
            geometry.blocks[0]
                .single()
                .box.top shouldBe 45f
            geometry.gridLines shouldBe emptyList()
        }

        should("keep a small count 3 dp high, with a radius of half that") {
            val block = BarChartGeometry(PLOT, density = 1f, week(500, 1)).blocks[1].single()

            block.box.height shouldBe 3f
            block.radius shouldBe 1.5f
        }

        should("stack segments from the bottom with a gap of 2 dp") {
            val geometry = BarChartGeometry(PLOT, density = 1f, chart(listOf(1, 0, 3), showAxis = false))

            geometry.blocks[0].map { Triple(it.box.top, it.box.bottom, it.color) } shouldBe
                listOf(Triple(75f, 100f, RED), Triple(0f, 73f, BLUE))
        }

        should("keep a tiny segment 1 dp high") {
            val geometry = BarChartGeometry(PLOT, density = 1f, chart(listOf(99, 1), showAxis = false))

            geometry.blocks[0][1].box.height shouldBe 1f
        }

        should("keep a stacked bar as high as its value when small segments need room") {
            val blocks = BarChartGeometry(PLOT, density = 1f, chart(listOf(96, 1, 1, 1, 1))).blocks[0]

            blocks.first().box.bottom shouldBe 100f
            blocks.last().box.top shouldBe (0f plusOrMinus 0.001f)
            blocks.first().box.height shouldBe (88f plusOrMinus 0.001f)
            blocks.drop(1).forEach { it.box.height shouldBe (1f plusOrMinus 0.001f) }
        }

        should("leave out the gaps of a bar too low for them, at its 3 dp") {
            val blocks = BarChartGeometry(PLOT, density = 1f, chart(listOf(1, 1, 1, 1, 1), listOf(200))).blocks[0]

            blocks.first().box.bottom shouldBe 100f
            blocks.last().box.top shouldBe (97f plusOrMinus 0.001f)
            blocks.forEach { it.box.height shouldBe (0.6f plusOrMinus 0.001f) }
            blocks.zipWithNext().forEach { (lower, upper) -> upper.box.bottom shouldBe lower.box.top }
        }

        should("draw no bar for an empty chart") {
            val geometry = BarChartGeometry(PLOT, density = 1f, chart())

            geometry.blocks shouldBe emptyList()
            geometry.gridLines.map { it.value } shouldBe listOf(0, 1, 2)
        }
    },
)
