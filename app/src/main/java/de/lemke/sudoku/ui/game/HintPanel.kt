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
import de.lemke.sudoku.engine.HintStep

/** What the open hint shows. The player walks through its stages; the board changes only when a step is carried out. */
sealed interface HintPanel {
    /** The number in [cell] is wrong, which costs no hint. */
    data class WrongNumber(val cell: Int) : HintPanel

    data class Look(val step: HintStep) : HintPanel

    data class Why(val step: HintStep) : HintPanel

    data class NumberDone(
        val cell: Int,
        val digit: Int,
    ) : HintPanel

    /** The notes of a step are gone, first those of [cell]. The search for the next step belongs to the same hint. */
    data class NotesDone(
        val cell: Int,
        val searching: Boolean,
    ) : HintPanel

    /** No strategy finds a step. */
    data object Unexplained : HintPanel
}

/** The cells that carrying out this step changes, in board order. */
internal val HintStep.changedCells: List<Int> get() = (removes + setOfNotNull(places)).map { it.cell }.distinct().sorted()

/** The cell that this hint changed on [board], where TalkBack goes on once the panel is closed. */
internal fun HintPanel?.changedCellOn(board: Board): Int? =
    when (this) {
        is HintPanel.WrongNumber -> cell.takeIf { board[it].value == null }
        is HintPanel.NumberDone -> cell
        is HintPanel.NotesDone -> cell
        is HintPanel.Look, is HintPanel.Why, HintPanel.Unexplained, null -> null
    }
