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

import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Candidate

enum class CellTone {
    NONE,
    BOX_TINT,
    PEER,
    SAME_DIGIT,
    SELECTED,
    ERROR,
}

data class BoardRender(
    val board: Board,
    val selected: Int? = null,
    val highlightedDigit: Int? = null,
    val showPeers: Boolean = false,
    val highlighted: Set<Int> = emptySet(),
    val marks: BoardMarks? = null,
) {
    /** The cell with the ring. The marks hide the highlights of the player, because both look the same. */
    val ringed: Int? = if (marks == null) selected else marks.target

    private val emphasizedDigit: Int? = highlightedDigit.takeIf { marks == null }

    private val peers: Set<Int> =
        if (marks == null) {
            selected?.takeIf { showPeers && !board[it].locked }?.let(board::peers).orEmpty() + highlighted
        } else {
            marks.area
        }

    fun toneOf(index: Int): CellTone {
        val cell = board[index]
        return when {
            cell.error -> CellTone.ERROR
            index == ringed -> CellTone.SELECTED
            marks != null && index in marks.blockers -> CellTone.SAME_DIGIT
            emphasizedDigit != null && cell.value == emphasizedDigit -> CellTone.SAME_DIGIT
            index in peers -> CellTone.PEER
            isTinted(index) -> CellTone.BOX_TINT
            else -> CellTone.NONE
        }
    }

    fun isEmphasizedNote(digit: Int): Boolean = digit == emphasizedDigit

    /**
     * The notes that the cell shows. A cell with a marked note shows those of the explanation. On 16x16 it shows only the marked ones,
     * because a mark on one of sixteen small notes is hard to see.
     */
    fun notesOf(index: Int): NoteMask {
        if (marks == null) return board[index].notes
        return if (hasBigNotes(index)) marks.markedDigitsIn(index) else marks.candidates[index] ?: board[index].notes
    }

    /** The shown notes that the player lacks. */
    fun missingNotesOf(index: Int): NoteMask = notesOf(index) - board[index].notes

    fun hasBigNotes(index: Int): Boolean = marks != null && board.size == SudokuSize.SIXTEEN && index in marks.candidates

    fun markOf(
        index: Int,
        digit: Int,
    ): NoteMark {
        if (marks == null || index !in marks.candidates) return NoteMark.PLAIN
        val note = Candidate(index, digit)
        val spot =
            when (note) {
                in marks.filled -> NoteSpot.FILLED
                in marks.outlined -> NoteSpot.OUTLINED
                else -> NoteSpot.NONE
            }
        return NoteMark(spot, ruledOut = note in marks.ruledOut, pale = digit in missingNotesOf(index))
    }

    private fun isTinted(index: Int): Boolean {
        val position = board.position(index)
        val size = board.size
        val rowInOddBand = position.row % (2 * size.boxRows) >= size.boxRows
        val columnInOddBand = position.column % (2 * size.boxColumns) >= size.boxColumns
        return rowInOddBand != columnInOddBand
    }
}
