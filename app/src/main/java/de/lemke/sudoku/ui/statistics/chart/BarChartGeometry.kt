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

import androidx.annotation.ColorInt
import de.lemke.sudoku.ui.board.Box

private const val BAR_SHARE_OF_SLOT = 0.6f
private const val MAX_BAR_WITH_AXIS_DP = 20f
private const val MAX_BAR_DP = 34f
private const val CORNER_DP = 4f
private const val MIN_BAR_DP = 3f
private const val SEGMENT_GAP_DP = 2f
private const val MIN_SEGMENT_DP = 1f
private const val DECADE = 10
private const val FIVE = 5

/** The smallest of 1, 2, 5, 10, 20, 50 and so on that reaches [highest] in two steps. */
fun axisStep(highest: Int): Int =
    generateSequence(1) { it * DECADE }
        .flatMap { sequenceOf(it, 2 * it, FIVE * it) }
        .first { 2 * it >= highest }

data class BarBlock(
    val box: Box,
    @param:ColorInt val color: Int,
    val radius: Float,
)

data class GridLine(
    val value: Int,
    val y: Float,
)

/** Where the bars of [chart] lie in the [plot] area. */
class BarChartGeometry(
    private val plot: Box,
    private val density: Float,
    chart: BarChart,
) {
    private val step = axisStep(chart.highest)
    private val top = if (chart.showAxis) 2 * step else maxOf(chart.highest, 1)
    private val slotWidth = plot.width / chart.bars.size
    private val barWidth =
        minOf(slotWidth * BAR_SHARE_OF_SLOT, density * if (chart.showAxis) MAX_BAR_WITH_AXIS_DP else MAX_BAR_DP)

    /** The whole column of each bar. */
    val slots: List<Box> =
        List(chart.bars.size) { Box(plot.left + it * slotWidth, plot.top, plot.left + (it + 1) * slotWidth, plot.bottom) }

    val blocks: List<List<BarBlock>> = chart.bars.mapIndexed { index, bar -> blocksOf(bar, slots[index].centerX) }

    val gridLines: List<GridLine> =
        if (chart.showAxis) {
            listOf(0, step, 2 * step).map { GridLine(it, plot.bottom - plot.height * it / top) }
        } else {
            emptyList()
        }

    /**
     * The bar is as high as its total on the axis, or 3 dp. Small segments keep 1 dp and the large ones give up the excess; a bar too low
     * for that and the gaps has none.
     */
    private fun blocksOf(
        bar: Bar,
        center: Float,
    ): List<BarBlock> {
        val height = maxOf(plot.height * bar.total / top, MIN_BAR_DP * density)
        val segments = bar.segments.filter { it.count > 0 }
        val heights = segments.map { height * it.count / bar.total }
        val gap = SEGMENT_GAP_DP * density
        val least = MIN_SEGMENT_DP * density
        val gapped = heights.mapIndexed { index, size -> if (index == 0) size else size - gap }
        val fits = gapped.sum() >= least * gapped.size
        val sizes = if (fits) apportion(gapped, least) else heights
        var edge = plot.bottom
        return segments.mapIndexed { index, segment ->
            val bottom = if (index == 0 || !fits) edge else edge - gap
            edge = bottom - sizes[index]
            BarBlock(
                box = Box(center - barWidth / 2, edge, center + barWidth / 2, bottom),
                color = segment.color,
                radius = minOf(CORNER_DP * density, barWidth / 2, sizes[index] / 2),
            )
        }
    }
}
