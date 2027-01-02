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

import android.graphics.Canvas
import android.graphics.Paint

private const val SPOT_RADIUS = 0.48f
private const val OUTLINE_RADIUS = 0.44f
private const val STROKE_WIDTH = 0.08f
private const val STRIKE_REACH = 0.4f
private const val STRIKE_REACH_IN_SPOT = 0.33f

/** What the marks of a note cover, for a slot width of 1. */
internal fun NoteMark.ink(): List<InkDot> {
    val spotInk =
        when (spot) {
            NoteSpot.NONE -> emptyList()
            NoteSpot.FILLED -> listOf(InkDot(0f, 0f, SPOT_RADIUS))
            NoteSpot.OUTLINED -> listOf(InkDot(0f, 0f, OUTLINE_RADIUS + STROKE_WIDTH / 2))
        }
    if (!ruledOut) return spotInk
    val reach = strikeReach(spot)
    return spotInk + listOf(InkDot(-reach, -reach, STROKE_WIDTH / 2), InkDot(reach, reach, STROKE_WIDTH / 2))
}

private fun strikeReach(spot: NoteSpot): Float = if (spot == NoteSpot.FILLED) STRIKE_REACH_IN_SPOT else STRIKE_REACH

/** Draws the marks of a note into its slot: the spot goes below the digit, the strike above it. */
internal class MarkPainter(private val colors: BoardColors) {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

    fun drawSpot(
        canvas: Canvas,
        spot: NoteSpot,
        slot: Box,
    ) {
        when (spot) {
            NoteSpot.NONE -> {
                return
            }

            NoteSpot.FILLED -> {
                fillPaint.color = colors.ring
                canvas.drawCircle(slot.centerX, slot.centerY, SPOT_RADIUS * slot.width, fillPaint)
            }

            NoteSpot.OUTLINED -> {
                fillPaint.color = colors.board
                strokePaint.color = colors.ring
                strokePaint.strokeWidth = STROKE_WIDTH * slot.width
                canvas.drawCircle(slot.centerX, slot.centerY, OUTLINE_RADIUS * slot.width, fillPaint)
                canvas.drawCircle(slot.centerX, slot.centerY, OUTLINE_RADIUS * slot.width, strokePaint)
            }
        }
    }

    /** Runs from the top left to the bottom right, because the other way it hides the stem of a 7. */
    fun drawStrike(
        canvas: Canvas,
        spot: NoteSpot,
        slot: Box,
    ) {
        val reach = slot.width * strikeReach(spot)
        strokePaint.color = if (spot == NoteSpot.FILLED) colors.board else colors.player
        strokePaint.strokeWidth = STROKE_WIDTH * slot.width
        canvas.drawLine(slot.centerX - reach, slot.centerY - reach, slot.centerX + reach, slot.centerY + reach, strokePaint)
    }
}
