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

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

private const val MEASURED_TEXT_SIZE = 100f
private const val ALLOWED_ERROR = 0.5f
private const val VALUES_PER_POINT = 3

/** The outline of each character as it stands in the middle of its box, for a text size of 1. */
internal class GlyphOutlines {
    private val outlines = mutableMapOf<Pair<Char, Typeface>, List<InkDot>>()
    private val paint =
        Paint().apply {
            textAlign = Paint.Align.CENTER
            textSize = MEASURED_TEXT_SIZE
        }

    fun of(
        char: Char,
        typeface: Typeface,
    ): List<InkDot> = outlines.getOrPut(char to typeface) { measure(char, typeface) }

    private fun measure(
        char: Char,
        typeface: Typeface,
    ): List<InkDot> {
        paint.typeface = typeface
        val path = Path()
        paint.getTextPath(char.toString(), 0, 1, 0f, paint.fontMetrics.centeredBaseline, path)
        // Each point has its place on the path in front of x and y.
        return path
            .approximate(ALLOWED_ERROR)
            .asList()
            .chunked(VALUES_PER_POINT) { (_, x, y) -> InkDot(x, y).scaledBy(1 / MEASURED_TEXT_SIZE) }
    }
}

/** How far below the center of a box the baseline of a centered text lies. */
internal val Paint.FontMetrics.centeredBaseline: Float get() = -(ascent + descent) / 2
