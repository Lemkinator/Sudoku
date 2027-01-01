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

package de.lemke.sudoku.ui.learn

import androidx.annotation.StringRes
import de.lemke.sudoku.domain.model.Board
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Candidate
import de.lemke.sudoku.engine.HintStep
import de.lemke.sudoku.engine.Rules
import de.lemke.sudoku.engine.SudokuEngine
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.ui.board.BoardRender
import de.lemke.sudoku.ui.board.HintStage
import de.lemke.sudoku.ui.board.marksOf

private const val EMPTY = '.'
private val SIZE = SudokuSize.NINE
private val CHANGE = Regex("""r(\d)c(\d):(\d+)""")

/** What the board of a [Scene] shows: where to look, why the step holds, also what it changes, the board after it. */
enum class SceneStage(
    val hintStage: HintStage,
    val showsResult: Boolean,
) {
    AREA(HintStage.LOOK, showsResult = false),
    REASON(HintStage.WHY, showsResult = false),
    RESULT(HintStage.WHY, showsResult = true),
    DONE(HintStage.DONE, showsResult = true),
}

class Scene(
    val stage: SceneStage,
    @param:StringRes val text: Int,
)

/**
 * A position with one step of [technique], told in [scenes]. [puzzle], [position] and [solution] hold one character per cell.
 * [result] names the digit the step places or the notes it removes, as in `r4c9:8 r6c9:38`.
 */
class Example(
    val puzzle: String,
    val position: String,
    val solution: String,
    val technique: Technique,
    val result: String,
    val scenes: List<Scene>,
) {
    val step: HintStep by lazy {
        val rules = Rules.boxes(SIZE.boxRows, SIZE.boxColumns)
        val digits = position.map { if (it == EMPTY) 0 else it.digitToInt() }
        val changes = changes()
        SudokuEngine().steps(rules, digits, technique).first { it.removes + setOfNotNull(it.places) == changes }
    }

    /** The position, with every possible note if the step is about notes. */
    private val before: Board by lazy {
        val start = Board.of(SIZE, solution.map { it.digitToInt() }, puzzle.indices.filter { puzzle[it] != EMPTY }.toSet())
        val cells =
            start.cells.mapIndexed { index, cell ->
                when {
                    position[index] != EMPTY -> cell.copy(value = cell.solution)
                    step.removes.isEmpty() -> cell
                    else -> cell.copy(notes = NoteMask(step.candidates[index]))
                }
            }
        Board(SIZE, cells)
    }

    private val after: Board by lazy {
        val cells =
            before.cells.mapIndexed { index, cell ->
                if (index == step.places?.cell) {
                    cell.copy(value = cell.solution)
                } else {
                    cell.copy(notes = cell.notes - NoteMask.of(step.removes.filter { it.cell == index }.map { it.digit }))
                }
            }
        Board(SIZE, cells)
    }

    fun render(stage: SceneStage): BoardRender {
        val marks =
            marksOf(step, stage.hintStage)?.let { if (stage.showsResult) it else it.copy(ruledOut = emptySet(), target = null) }
        return BoardRender(if (stage == SceneStage.DONE) after else before, marks = marks)
    }

    /** The cells that [stage] is about: the marked ones, or the changed ones once the step is done. */
    fun cellsOf(stage: SceneStage): List<Int> {
        val marks = render(stage).marks
        val cells = if (marks == null) (step.removes + setOfNotNull(step.places)).map { it.cell }.toSet() else marks.markedCells
        return cells.sorted()
    }

    private fun changes(): Set<Candidate> =
        CHANGE
            .findAll(result)
            .flatMap { change ->
                val (row, column, digits) = change.destructured
                val cell = (row.toInt() - 1) * SIZE.value + column.toInt() - 1
                digits.map { Candidate(cell, it.digitToInt()) }
            }.toSet()
}
