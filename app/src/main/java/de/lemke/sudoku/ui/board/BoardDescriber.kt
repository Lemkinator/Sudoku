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

import android.content.res.Resources
import androidx.annotation.StringRes
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.domain.model.toSudokuDigitChar

/** The words for a board and its cells. */
class BoardDescriber(private val resources: Resources) {
    fun describe(size: SudokuSize): String = resources.getString(R.string.board_description, size.value)

    /** The board as one text that names only [cells]. */
    fun describe(
        render: BoardRender,
        cells: List<Int>,
    ): String = (listOf(describe(render.board.size)) + cells.map { describe(render, it) }).joinToString(". ")

    fun describe(
        render: BoardRender,
        index: Int,
    ): String {
        val cell = render.board[index]
        val position = render.board.position(index)
        val content =
            when {
                cell.value == null -> withNotes(resources.getString(R.string.cell_empty), render, index)
                cell.origin == CellOrigin.GIVEN -> resources.getString(R.string.cell_given, cell.value.toSudokuDigitChar())
                cell.origin == CellOrigin.HINT -> resources.getString(R.string.cell_hint, cell.value.toSudokuDigitChar())
                cell.error -> resources.getString(R.string.cell_wrong, cell.value.toSudokuDigitChar())
                else -> cell.value.toSudokuDigitChar().toString()
            }
        return resources.getString(
            R.string.cell_description,
            position.row + 1,
            position.column + 1,
            withMarks(content, render, index),
        )
    }

    private fun withNotes(
        content: String,
        render: BoardRender,
        index: Int,
    ): String {
        val missing = render.missingNotesOf(index)
        val own = render.notesOf(index) - missing
        val withOwn = if (own.isEmpty()) content else resources.getString(R.string.cell_notes, content, own.spoken())
        return if (missing.isEmpty()) withOwn else resources.getString(R.string.cell_missing_notes, withOwn, missing.spoken())
    }

    private fun withMarks(
        content: String,
        render: BoardRender,
        index: Int,
    ): String {
        val marks = render.marks ?: return content
        val withReason = if (marks.isReason(index)) resources.getString(R.string.cell_reason, content) else content
        val withRing =
            when {
                // "Wrong" already says what the ring is about.
                render.board[index].error -> withReason

                index == marks.target -> resources.getString(R.string.cell_target, withReason)

                index in marks.changed -> resources.getString(R.string.cell_changed, withReason)

                else -> withReason
            }
        val withSpots =
            if (marks.hasTwoGroups) {
                withRing
                    .withEach(marks.digitsFilledIn(index), R.string.cell_note_filled)
                    .withEach(marks.digitsOutlinedIn(index), R.string.cell_note_outlined)
            } else {
                withRing
            }
        return withSpots.withEach(marks.digitsRuledOutIn(index), R.string.cell_ruled_out)
    }

    private fun String.withEach(
        notes: NoteMask,
        @StringRes text: Int,
    ): String = notes.digits.fold(this) { before, digit -> resources.getString(text, before, digit.toSudokuDigitChar()) }

    private fun NoteMask.spoken(): String = digits.joinToString(", ") { it.toSudokuDigitChar().toString() }
}
