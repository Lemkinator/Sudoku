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

package de.lemke.sudoku.domain

import de.lemke.commonutils.di.DefaultDispatcher
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.engine.HintStep
import de.lemke.sudoku.engine.PlayedBoard
import de.lemke.sudoku.engine.SudokuEngine
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** What helps the player next. */
sealed interface Hint {
    /** The number in [cell] is wrong, so nothing can be proven from it. */
    data class WrongNumber(val cell: Int) : Hint

    data class Explained(val step: HintStep) : Hint

    /** No strategy finds a step. */
    data object Unexplained : Hint
}

/** Finds the easiest next step, for the cell `near` if it can; null for a game that allows no hint. */
class FindHintUseCase @Inject constructor(
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {
    private val engine = SudokuEngine()

    suspend operator fun invoke(
        sudoku: Sudoku,
        near: Int?,
    ): Hint? =
        withContext(defaultDispatcher) {
            val board = sudoku.board
            val wrong = board.cells.indexOfFirst { it.error }
            when {
                !sudoku.info.isHintAvailable -> {
                    null
                }

                wrong >= 0 -> {
                    Hint.WrongNumber(wrong)
                }

                else -> {
                    val step = engine.hint(board.size.rules, board.played(), near) { ensureActive() }
                    step?.takeIf(board::allows)?.let(Hint::Explained) ?: Hint.Unexplained
                }
            }
        }
}

private fun Board.played(): PlayedBoard =
    PlayedBoard(
        givens = cells.map { if (it.origin == CellOrigin.GIVEN) it.solution else 0 },
        digits = cells.map { it.value ?: 0 },
        notes = cells.map { it.notes.bits },
    )

/** Some strategies rely on a single solution, which an imported puzzle can lack. */
private fun Board.allows(step: HintStep): Boolean =
    listOfNotNull(step.places).all { this[it.cell].solution == it.digit } && step.removes.none { this[it.cell].solution == it.digit }
