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
import android.graphics.Typeface
import androidx.annotation.ColorInt
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.toSudokuDigitChar
import de.lemke.sudoku.engine.Candidate

private val CellOrigin.typeface: Typeface get() = if (this == CellOrigin.HINT) Typeface.DEFAULT else Typeface.DEFAULT_BOLD

/** A digit in the middle of its [box]. */
internal class PlacedDigit(
    val digit: Char,
    val box: Box,
    val textSize: Float,
    val typeface: Typeface,
    @param:ColorInt val color: Int,
)

/** A note in its slot, as it looks without its [mark] and with it. */
internal class PlacedNote(
    val note: Candidate,
    val mark: NoteMark,
    val plain: PlacedDigit,
    val marked: PlacedDigit,
) {
    val slot: Box get() = plain.box
    val isMarked: Boolean get() = mark.ruledOut || mark.spot != NoteSpot.NONE
}

/** Where the digits of a board stand and how they look. */
internal class PlacedBoard(
    private val geometry: BoardGeometry,
    private val render: BoardRender,
    private val colors: BoardColors,
    private val outlines: GlyphOutlines,
) {
    /** The digit of each filled cell. */
    val values: List<PlacedDigit?> =
        render.board.cells.indices
            .map(::valueOf)

    /** The notes of all empty cells. */
    val notes: List<PlacedNote> =
        render.board.cells.indices
            .filter { render.board[it].value == null }
            .flatMap(::notesOf)

    private fun valueOf(index: Int): PlacedDigit? {
        val cell = render.board[index]
        val digit = cell.value?.toSudokuDigitChar() ?: return null
        val typeface = cell.origin.typeface
        val textSize = valueTextSize(geometry.cellBox(index).width)
        return PlacedDigit(
            digit = digit,
            box = geometry.valueBox(index, outlines.of(digit, typeface).map { it.scaledBy(textSize) }),
            textSize = textSize,
            typeface = typeface,
            color =
                if (cell.error) {
                    colors.errorDigit
                } else {
                    when (cell.origin) {
                        CellOrigin.GIVEN -> colors.given
                        CellOrigin.HINT -> colors.hint
                        CellOrigin.PLAYER -> colors.player
                    }
                },
        )
    }

    private fun notesOf(index: Int): List<PlacedNote> {
        val digits = render.notesOf(index).digits
        if (digits.isEmpty()) return emptyList()
        val marks = digits.map { render.markOf(index, it) }
        val grid = noteGridOf(index, digits, marks)
        return digits.mapIndexed { at, digit ->
            val mark = marks[at]
            val slot = grid.slots[at]
            val char = digit.toSudokuDigitChar()
            val plainColor = if (mark.pale) colors.palePlayer else colors.player
            val emphasized = render.isEmphasizedNote(digit)
            PlacedNote(
                note = Candidate(index, digit),
                mark = mark,
                plain =
                    if (emphasized) {
                        PlacedDigit(char, slot, grid.textSize, Typeface.DEFAULT_BOLD, if (mark.pale) colors.paleGiven else colors.given)
                    } else {
                        PlacedDigit(char, slot, grid.textSize, Typeface.DEFAULT, plainColor)
                    },
                marked =
                    PlacedDigit(
                        digit = char,
                        box = slot,
                        textSize = grid.markedTextSize,
                        typeface = Typeface.DEFAULT_BOLD,
                        color =
                            when {
                                mark.spot != NoteSpot.FILLED -> plainColor
                                mark.pale -> colors.paleOnSpot
                                else -> colors.board
                            },
                    ),
            )
        }
    }

    private fun noteGridOf(
        index: Int,
        digits: List<Int>,
        marks: List<NoteMark>,
    ): NoteGrid {
        val content = geometry.contentBox(index)
        val isBig = render.hasBigNotes(index)
        return geometry.noteGrid(
            index = index,
            // Any note turns bold while its digit is selected.
            notes = digits.zip(marks) { digit, mark -> NoteInk(outlines.of(digit.toSudokuDigitChar(), Typeface.DEFAULT_BOLD), mark.ink()) },
            side = if (isBig) bigNoteGridSide(digits.size) else noteGridSide(digits.size),
            textSize =
                if (isBig) {
                    bigNoteTextSize(content, digits.size)
                } else {
                    noteTextSize(content, digits.size, valueTextSize(geometry.cellBox(index).width))
                },
        )
    }
}

internal class DigitPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fontMetrics = Paint.FontMetrics()
    private val chars = CharArray(1)

    fun draw(
        canvas: Canvas,
        digit: PlacedDigit,
        alpha: Float = 1f,
    ) {
        chars[0] = digit.digit
        paint.textSize = digit.textSize
        paint.typeface = digit.typeface
        paint.setFadedColor(digit.color, alpha)
        paint.getFontMetrics(fontMetrics)
        canvas.drawText(chars, 0, 1, digit.box.centerX, digit.box.centerY + fontMetrics.centeredBaseline, paint)
    }
}

/** Takes [color] with [share] of its own opacity. */
internal fun Paint.setFadedColor(
    @ColorInt color: Int,
    share: Float,
) {
    this.color = color
    if (share < 1f) alpha = (alpha * share).toInt()
}
