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

import android.content.Context
import android.icu.text.ListFormatter
import androidx.annotation.StringRes
import de.lemke.sudoku.R
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.toSudokuDigitChar
import de.lemke.sudoku.engine.HintStep
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.ui.board.BoardDescriber
import de.lemke.sudoku.ui.board.BoardRender

/** The words of a hint. [englishTitle] is the English name of a strategy, null where [title] says the same. */
data class HintText(
    val title: String,
    val englishTitle: String?,
    val text: String,
)

/** What [panel] says about [board]. With [namesPlaces] it also says where, for a player who cannot see the marks. */
internal fun Context.hintTextOf(
    panel: HintPanel,
    board: Board,
    namesPlaces: Boolean,
): HintText {
    val places = if (namesPlaces) placesOf(panel, board) else emptyList()
    val text = (sentencesOf(panel, board) + places).joinToString(" ")
    return if (panel is HintPanel.Why) {
        val strategy = panel.step.technique.strategyName
        val name = getString(strategy.local)
        HintText(name, getString(strategy.english).takeIf { it != name }, text)
    } else {
        HintText(getString(R.string.hint), englishTitle = null, text)
    }
}

/** What the closed [panel] has changed on [board], in the words of the cells; null if nothing. */
internal fun Context.hintResultOf(
    panel: HintPanel?,
    board: Board,
): String? {
    val render = BoardRender(board)
    val describer = BoardDescriber(resources)
    return when (panel) {
        is HintPanel.WrongNumber -> {
            describer.describe(render, panel.cell).takeIf { board[panel.cell].value == null }
        }

        is HintPanel.NumberDone -> {
            describer.describe(render, panel.cell)
        }

        is HintPanel.NotesDone -> {
            panel.step.changedCells.joinToString(". ") { cell ->
                panel.step.removes
                    .filter { it.cell == cell }
                    .map { it.digit }
                    .sorted()
                    .fold(describer.describe(render, cell)) { before, digit ->
                        getString(R.string.cell_ruled_out, before, digit.toSudokuDigitChar())
                    }
            }
        }

        is HintPanel.Look, is HintPanel.Why, HintPanel.Unexplained, null -> {
            null
        }
    }
}

private fun Context.sentencesOf(
    panel: HintPanel,
    board: Board,
): List<String> =
    when (panel) {
        is HintPanel.WrongNumber -> listOf(getString(R.string.hint_wrong_number))
        is HintPanel.Look -> listOf(getString(areaText(panel.step, board)), getString(panel.step.kindText))
        is HintPanel.Why -> reasonsOf(panel, board)
        is HintPanel.NumberDone -> listOf(getString(R.string.hint_done_number, spoken(setOf(panel.digit))))
        is HintPanel.NotesDone -> listOf(getString(R.string.hint_done_notes))
        HintPanel.Unexplained -> listOf(getString(R.string.hint_unexplained))
    }

private fun Context.reasonsOf(
    why: HintPanel.Why,
    board: Board,
): List<String> {
    val reason = why.step.reasonOn(board)
    val render = why.renderOn(board)
    return listOfNotNull(
        getString(reason.text, spoken(reason.digits), spoken(reason.otherDigits)),
        getString(R.string.hint_earlier_notes).takeIf { why.step.usesEarlierNotes },
        getString(R.string.hint_pale_notes).takeIf { board.cells.indices.any { cell -> !render.missingNotesOf(cell).isEmpty() } },
    )
}

private fun spoken(digits: Set<Int>): String = ListFormatter.getInstance().format(digits.sorted().map { it.toSudokuDigitChar() })

private enum class UnitKind { ROW, COLUMN, BLOCK }

private fun Board.kindOf(unit: List<Int>): UnitKind =
    when {
        unit.map { position(it).row }.distinct().size == 1 -> UnitKind.ROW
        unit.map { position(it).column }.distinct().size == 1 -> UnitKind.COLUMN
        else -> UnitKind.BLOCK
    }

@StringRes
private fun areaText(
    step: HintStep,
    board: Board,
): Int =
    when (board.kindOf(step.pattern.units.first())) {
        UnitKind.ROW -> R.string.hint_look_row
        UnitKind.COLUMN -> R.string.hint_look_column
        UnitKind.BLOCK -> R.string.hint_look_block
    }

@get:StringRes
private val HintStep.kindText: Int
    get() =
        when {
            technique == Technique.NAKED_SINGLE -> R.string.hint_look_cell
            places != null -> R.string.hint_look_single
            else -> R.string.hint_look_notes
        }

private fun Context.placesOf(
    panel: HintPanel,
    board: Board,
): List<String> =
    when (panel) {
        is HintPanel.WrongNumber -> {
            listOf(cellPlace(panel.cell, board))
        }

        is HintPanel.Look -> {
            listOf(
                unitPlace(
                    panel.step.pattern.units
                        .first(),
                    board,
                ),
            )
        }

        is HintPanel.Why -> {
            panel.step.changedCells.map { cellPlace(it, board) }
        }

        is HintPanel.NumberDone -> {
            listOf(cellPlace(panel.cell, board))
        }

        is HintPanel.NotesDone, HintPanel.Unexplained -> {
            emptyList()
        }
    }

private val HintStep.changedCells: List<Int> get() = (removes + setOfNotNull(places)).map { it.cell }.distinct().sorted()

private fun Context.cellPlace(
    cell: Int,
    board: Board,
): String {
    val position = board.position(cell)
    return getString(R.string.hint_place_cell, position.row + 1, position.column + 1)
}

private fun Context.unitPlace(
    unit: List<Int>,
    board: Board,
): String {
    val first = board.position(unit.first())
    val last = board.position(unit.last())
    return when (board.kindOf(unit)) {
        UnitKind.ROW -> getString(R.string.hint_place_row, first.row + 1)
        UnitKind.COLUMN -> getString(R.string.hint_place_column, first.column + 1)
        UnitKind.BLOCK -> getString(R.string.hint_place_block, first.row + 1, last.row + 1, first.column + 1, last.column + 1)
    }
}
