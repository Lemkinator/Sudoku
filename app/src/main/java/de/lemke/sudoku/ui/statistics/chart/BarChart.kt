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

data class BarChart(
    val bars: List<Bar>,
    val showAxis: Boolean,
) {
    /** The count of the highest bar, 0 without one. */
    val highest: Int get() = bars.maxOfOrNull { it.total } ?: 0
}

/** One column: its [segments] from the bottom up, the texts below and above it, and what TalkBack says. */
data class Bar(
    val segments: List<BarSegment>,
    val label: String?,
    val strongLabel: Boolean,
    val value: String?,
    val description: String,
) {
    val total: Int get() = segments.sumOf { it.count }
}

data class BarSegment(
    val count: Int,
    @param:ColorInt val color: Int,
)
