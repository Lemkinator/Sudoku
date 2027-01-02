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

package de.lemke.sudoku.ui.game

import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.ui.board.BoardMarks
import de.lemke.sudoku.ui.board.BoardRender
import de.lemke.sudoku.ui.board.HintStage
import de.lemke.sudoku.ui.board.marksOf

fun boardRenderOf(
    board: Board,
    input: BoardInput,
    highlightRegional: Boolean,
    highlightNumber: Boolean,
): BoardRender {
    val selected = (input.selection as? Selection.Cell)?.index
    val digit =
        when (val selection = input.selection) {
            is Selection.Cell -> board[selection.index].value
            is Selection.Digit -> selection.digit
            Selection.Delete, null -> null
        }
    return BoardRender(board, selected, highlightedDigit = digit.takeIf { highlightNumber }, showPeers = highlightRegional)
}

/** What an open hint shows on [board]; null where the board looks as in a game without a hint. */
fun HintPanel?.renderOn(board: Board): BoardRender? =
    when (this) {
        is HintPanel.WrongNumber -> BoardRender(board, marks = BoardMarks(target = cell))
        is HintPanel.Look -> BoardRender(board, marks = marksOf(step, HintStage.LOOK))
        is HintPanel.Why -> renderOn(board)
        is HintPanel.NumberDone -> BoardRender(board, marks = BoardMarks(changed = setOf(cell)))
        is HintPanel.NotesDone -> BoardRender(board, marks = marksOf(step, HintStage.DONE))
        HintPanel.Unexplained, null -> null
    }

fun HintPanel.Why.renderOn(board: Board): BoardRender = BoardRender(board, marks = marksOf(step, HintStage.WHY))
