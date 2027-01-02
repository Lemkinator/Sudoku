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
import android.graphics.Path
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import androidx.annotation.ColorInt
import androidx.core.graphics.withClip
import androidx.core.graphics.withScale

private const val NUMBER_RADIUS = 0.43f
private const val SPOT_RADIUS = 0.5f
private const val OUTLINE_REACH = 0.44f
private const val OUTLINE_CORNER = 0.16f
private const val OUTLINE_WIDTH = 0.12f
private const val STRIKE_WIDTH = 0.11f
private const val STRIKE_REACH = 0.46f
private const val STRIKE_REACH_IN_SPOT = 0.33f
private const val RULED_OUT_ALPHA = 0.2f

private const val ENTER_SCALE = 0.3f
private const val OVERSHOOT_SCALE = 1.12f
private const val OVERSHOOT_AT = 0.7f
private const val STRIKE_FADE_SHARE = 0.57f

private const val HALO_ALPHA = 0.6f
private const val RING_HALO_ALPHA = 0.5f
private const val NUMBER_HALO_GROWTH = 0.3f
private const val NOTE_HALO_GROWTH = 0.45f
private const val RING_HALO_LINES = 5
private const val AREA_HALO_LINES = 3

private const val ARRIVAL_X = 0.22f
private const val ARRIVAL_Y = 0.25f

/** The easing of One UI for things that arrive. */
private val arrival: Interpolator = PathInterpolator(ARRIVAL_X, ARRIVAL_Y, 0f, 1f)

private fun fadeAt(progress: Float): Float = arrival.getInterpolation((progress / OVERSHOOT_AT).coerceAtMost(1f))

/** A mark grows a little over its size and then back to it. */
private fun scaleAt(progress: Float): Float =
    if (progress < OVERSHOOT_AT) {
        ENTER_SCALE + (OVERSHOOT_SCALE - ENTER_SCALE) * arrival.getInterpolation(progress / OVERSHOOT_AT)
    } else {
        OVERSHOOT_SCALE + (1f - OVERSHOOT_SCALE) * arrival.getInterpolation((progress - OVERSHOOT_AT) / (1f - OVERSHOOT_AT))
    }

/** What the marks of a note cover, for a slot width of 1. */
internal fun NoteMark.ink(): List<InkDot> {
    val spotInk =
        when (spot) {
            NoteSpot.NONE -> if (ruledOut) listOf(InkDot(0f, 0f, SPOT_RADIUS)) else emptyList()
            NoteSpot.FILLED -> listOf(InkDot(0f, 0f, SPOT_RADIUS))
            NoteSpot.OUTLINED -> outlineInk
        }
    if (!ruledOut) return spotInk
    val reach = strikeReach(spot)
    return spotInk + listOf(InkDot(-reach, -reach, STRIKE_WIDTH / 2), InkDot(reach, reach, STRIKE_WIDTH / 2))
}

private val outlineInk: List<InkDot> =
    (OUTLINE_REACH - OUTLINE_CORNER).let { corner ->
        listOf(-corner, corner).flatMap { x -> listOf(-corner, corner).map { y -> InkDot(x, y, OUTLINE_CORNER + OUTLINE_WIDTH / 2) } }
    }

private fun strikeReach(spot: NoteSpot): Float = if (spot == NoteSpot.FILLED) STRIKE_REACH_IN_SPOT else STRIKE_REACH

/** The outline of [cells] together, cut by the [inner] edge of the board. */
internal fun BoardGeometry.outlineOf(
    cells: Set<Int>,
    inner: Path,
): Path {
    val union = Path()
    cells.forEach { index ->
        val box = cellBox(index)
        union.op(Path().apply { addRect(box.left, box.top, box.right, box.bottom, Path.Direction.CW) }, Path.Op.UNION)
    }
    union.op(inner, Path.Op.INTERSECT)
    return union
}

private class PlacedNumber(
    val cell: Int,
    val plain: PlacedDigit,
    val marked: PlacedDigit,
)

/** Draws [BoardMarks] around the digits of a board: the halos go below the digits, the marks above them. */
internal class MarkPainter(
    private val colors: BoardColors,
    private val digits: DigitPainter,
    private val geometry: BoardGeometry,
    private val render: BoardRender,
    private val marks: BoardMarks,
    placed: PlacedBoard,
    private val inner: Path,
) {
    private val numbers: List<PlacedNumber> =
        marks.blockers.mapNotNull { cell ->
            placed.values[cell]?.let { PlacedNumber(cell, it, PlacedDigit(it.digit, it.box, it.textSize, it.typeface, colors.board)) }
        }
    private val notes: List<PlacedNote> = placed.notes.filter { it.isMarked }
    private val area: Path = geometry.outlineOf(marks.area, inner)
    private val rings: Map<Int, Path> = marks.ringed.associateWith { geometry.outlineOf(setOf(it), inner) }
    private var standingArea: Set<Int> = emptySet()
    private var standingAreaOutline: Path = Path()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

    fun drawBelowDigits(
        canvas: Canvas,
        motion: MarkMotion,
    ) {
        if (motion.progressOf(Mark.Area) < 1f) drawArrivingArea(canvas, motion)
        val areaBreath = motion.breathOf(Mark.Area)
        if (areaBreath > 0f) drawAreaLine(canvas, area, AREA_HALO_LINES * geometry.areaLineWidth, HALO_ALPHA * areaBreath)
        numbers.forEach { number ->
            val breath = motion.breathOf(Mark.Number(number.cell))
            if (breath > 0f) drawDisc(canvas, number, 1 + NUMBER_HALO_GROWTH * breath, HALO_ALPHA * breath)
        }
        notes.forEach { drawHalo(canvas, it, motion) }
        rings.keys.forEach { drawRingHalo(canvas, it, motion.breathOf(Mark.Ring(it))) }
    }

    fun drawAboveDigits(
        canvas: Canvas,
        motion: MarkMotion,
    ) {
        val areaProgress = arrival.getInterpolation(motion.progressOf(Mark.Area))
        if (areaProgress < 1f) drawAreaLine(canvas, standingAreaOutline, geometry.areaLineWidth, 1 - areaProgress)
        drawAreaLine(canvas, area, geometry.areaLineWidth, areaProgress)
        numbers.forEach { drawNumber(canvas, it, motion.progressOf(Mark.Number(it.cell))) }
        notes.forEach { note ->
            when (note.mark.spot) {
                NoteSpot.NONE -> drawRuledOut(canvas, note, motion)
                NoteSpot.FILLED, NoteSpot.OUTLINED -> drawReason(canvas, note, motion)
            }
        }
        rings.forEach { (cell, outline) ->
            strokePaint.setFadedColor(if (render.board[cell].error) colors.player else colors.ring, motion.progressOf(Mark.Ring(cell)))
            strokePaint.strokeWidth = 2 * geometry.ringWidth(cell)
            canvas.withClip(outline) { drawPath(outline, strokePaint) }
        }
    }

    /** The cells of the area that are new, still partly in the color of their box. */
    private fun drawArrivingArea(
        canvas: Canvas,
        motion: MarkMotion,
    ) {
        if (standingArea != motion.timeline.standingArea) {
            standingArea = motion.timeline.standingArea
            standingAreaOutline = geometry.outlineOf(standingArea, inner)
        }
        val missing = 1 - arrival.getInterpolation(motion.progressOf(Mark.Area))
        (marks.area - standingArea).filter { render.toneOf(it) == CellTone.PEER }.forEach { index ->
            val box = geometry.cellBox(index)
            fillPaint.setFadedColor(if (render.boxToneOf(index) == CellTone.BOX_TINT) colors.tint else colors.board, missing)
            canvas.drawRect(box.left, box.top, box.right, box.bottom, fillPaint)
        }
    }

    private fun drawAreaLine(
        canvas: Canvas,
        outline: Path,
        width: Float,
        alpha: Float,
    ) {
        strokePaint.setFadedColor(colors.ring, alpha)
        strokePaint.strokeWidth = 2 * width
        canvas.withClip(outline) { drawPath(outline, strokePaint) }
    }

    private fun drawNumber(
        canvas: Canvas,
        number: PlacedNumber,
        progress: Float,
    ) {
        val fade = fadeAt(progress)
        if (fade < 1f) digits.draw(canvas, number.plain, 1 - fade)
        val scale = scaleAt(progress)
        canvas.withClip(inner) {
            drawDisc(this, number, scale, fade)
            withScale(scale, scale, number.plain.box.centerX, number.plain.box.centerY) { digits.draw(this, number.marked, fade) }
        }
    }

    private fun drawDisc(
        canvas: Canvas,
        number: PlacedNumber,
        scale: Float,
        alpha: Float,
    ) {
        val box = number.plain.box
        fillPaint.setFadedColor(colors.ring, alpha)
        canvas.drawCircle(box.centerX, box.centerY, scale * NUMBER_RADIUS * geometry.cellBox(number.cell).width, fillPaint)
    }

    private fun drawReason(
        canvas: Canvas,
        note: PlacedNote,
        motion: MarkMotion,
    ) {
        val progress = motion.progressOf(Mark.Note(note.note, note.mark.spot))
        val fade = fadeAt(progress)
        if (fade < 1f) digits.draw(canvas, note.plain, 1 - fade)
        val scale = scaleAt(progress)
        canvas.withScale(scale, scale, note.slot.centerX, note.slot.centerY) {
            if (note.mark.spot == NoteSpot.FILLED) {
                drawSpot(this, note.slot, colors.ring, fade)
            } else {
                drawOutlined(this, note.slot, fillColor = colors.board, scale = 1f, alpha = fade)
            }
            digits.draw(this, note.marked, fade)
        }
        if (note.mark.ruledOut) drawStrike(canvas, note, motion.progressOf(Mark.RuledOut(note.note)))
    }

    private fun drawRuledOut(
        canvas: Canvas,
        note: PlacedNote,
        motion: MarkMotion,
    ) {
        val progress = motion.progressOf(Mark.RuledOut(note.note))
        val fade = (progress / STRIKE_FADE_SHARE).coerceAtMost(1f)
        drawSpot(canvas, note.slot, colors.error, RULED_OUT_ALPHA * fade)
        if (fade < 1f) digits.draw(canvas, note.plain, 1 - fade)
        digits.draw(canvas, note.marked, fade)
        drawStrike(canvas, note, progress)
    }

    private fun drawSpot(
        canvas: Canvas,
        slot: Box,
        @ColorInt color: Int,
        alpha: Float,
        scale: Float = 1f,
    ) {
        fillPaint.setFadedColor(color, alpha)
        canvas.drawCircle(slot.centerX, slot.centerY, scale * SPOT_RADIUS * slot.width, fillPaint)
    }

    private fun drawOutlined(
        canvas: Canvas,
        slot: Box,
        @ColorInt fillColor: Int,
        scale: Float,
        alpha: Float,
    ) {
        val reach = scale * OUTLINE_REACH * slot.width
        val corner = scale * OUTLINE_CORNER * slot.width
        listOf(fillPaint to fillColor, strokePaint to colors.ring).forEach { (paint, color) ->
            paint.setFadedColor(color, alpha)
            paint.strokeWidth = OUTLINE_WIDTH * slot.width
            canvas.drawRoundRect(
                slot.centerX - reach,
                slot.centerY - reach,
                slot.centerX + reach,
                slot.centerY + reach,
                corner,
                corner,
                paint,
            )
        }
    }

    /** Runs from the top left to the bottom right, because the other way it hides the stem of a 7. */
    private fun drawStrike(
        canvas: Canvas,
        note: PlacedNote,
        progress: Float,
    ) {
        if (progress == 0f) return
        val slot = note.slot
        val reach = slot.width * strikeReach(note.mark.spot)
        val length = 2 * reach * arrival.getInterpolation(progress)
        strokePaint.color = if (note.mark.spot == NoteSpot.FILLED) colors.board else colors.error
        strokePaint.strokeWidth = STRIKE_WIDTH * slot.width
        val left = slot.centerX - reach
        val top = slot.centerY - reach
        canvas.drawLine(left, top, left + length, top + length, strokePaint)
    }

    private fun drawHalo(
        canvas: Canvas,
        note: PlacedNote,
        motion: MarkMotion,
    ) {
        val spot = note.mark.spot
        val breath = motion.breathOf(if (spot == NoteSpot.NONE) Mark.RuledOut(note.note) else Mark.Note(note.note, spot))
        if (breath <= 0f) return
        val scale = 1 + NOTE_HALO_GROWTH * breath
        when (spot) {
            NoteSpot.NONE -> drawSpot(canvas, note.slot, colors.error, HALO_ALPHA * breath, scale)
            NoteSpot.FILLED -> drawSpot(canvas, note.slot, colors.ring, HALO_ALPHA * breath, scale)
            NoteSpot.OUTLINED -> drawOutlined(canvas, note.slot, fillColor = colors.ring, scale = scale, alpha = HALO_ALPHA * breath)
        }
    }

    private fun drawRingHalo(
        canvas: Canvas,
        cell: Int,
        breath: Float,
    ) {
        if (breath <= 0f) return
        val box = geometry.cellBox(cell)
        strokePaint.setFadedColor(colors.ring, RING_HALO_ALPHA * breath)
        strokePaint.strokeWidth = RING_HALO_LINES * geometry.ringWidth(cell) * breath
        canvas.drawRect(box.left, box.top, box.right, box.bottom, strokePaint)
    }
}
