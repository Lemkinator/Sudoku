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
import de.lemke.sudoku.ui.board.BoardMarks
import de.lemke.sudoku.ui.board.BoardRender
import de.lemke.sudoku.ui.board.HintStage
import de.lemke.sudoku.ui.board.marksOf

private const val EMPTY = '.'
private val SIZE = SudokuSize.NINE
private val RULES = Rules.boxes(SIZE.boxRows, SIZE.boxColumns)
private val NOTED_CELL = Regex("""r(\d)c(\d):(\d+)""")
private val UNIT = Regex("""([rcb])(\d)""")
private const val UNIT_KINDS = "rcb"

/** The notes that [text] names as in `r4c9:8 r6c9:38`. */
private fun candidatesOf(text: String): Set<Candidate> =
    NOTED_CELL
        .findAll(text)
        .flatMap { noted ->
            val (row, column, digits) = noted.destructured
            val cell = (row.toInt() - 1) * SIZE.value + column.toInt() - 1
            digits.map { Candidate(cell, it.digitToInt()) }
        }.toSet()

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

sealed interface Scene {
    @get:StringRes
    val text: Int
}

class StepScene(
    val stage: SceneStage,
    @param:StringRes override val text: Int,
) : Scene

/**
 * A scene whose marks are named by hand: the area as in `c2 b1`, or just the marked cells without [units], and the notes of the two
 * groups as in `r2c2:7 r9c5:57`.
 */
class HandMarkedScene(
    @param:StringRes override val text: Int,
    filled: String,
    outlined: String = "",
    units: String = "",
) : Scene {
    val filled: Set<Candidate> = candidatesOf(filled)
    val outlined: Set<Candidate> = candidatesOf(outlined)
    val cells: Set<Int> = (this.filled + this.outlined).map { it.cell }.toSet()
    val area: Set<Int> =
        UNIT
            .findAll(units)
            .flatMap { unit ->
                val (kind, number) = unit.destructured
                RULES.units[UNIT_KINDS.indexOf(kind) * SIZE.value + number.toInt() - 1]
            }.toSet()
            .ifEmpty { cells }
}

/** A position told in [scenes]. [puzzle], [position] and [solution] hold one character per cell. */
sealed class Example(
    val puzzle: String,
    val position: String,
    val solution: String,
) {
    abstract val scenes: List<Scene>

    /** The scene whose marks show what to look for. */
    abstract val searchSceneIndex: Int

    /** The marks that stand for the whole strategy. */
    abstract val pattern: BoardMarks

    protected val positionBoard: Board by lazy {
        val start = Board.of(SIZE, solution.map { it.digitToInt() }, puzzle.indices.filter { puzzle[it] != EMPTY }.toSet())
        Board(SIZE, start.cells.mapIndexed { index, cell -> if (position[index] == EMPTY) cell else cell.copy(value = cell.solution) })
    }

    /** The position with every possible note. */
    protected val notedBoard: Board by lazy {
        val cells =
            positionBoard.cells.mapIndexed { index, cell ->
                if (cell.value == null) cell.copy(notes = NoteMask.of(possibleDigits(index))) else cell
            }
        Board(SIZE, cells)
    }

    abstract fun render(sceneIndex: Int): BoardRender

    /** The cells that the scene is about. */
    abstract fun cellsOf(sceneIndex: Int): List<Int>

    private fun possibleDigits(index: Int): Set<Int> =
        (1..SIZE.value).toSet() - positionBoard.peers(index).mapNotNull { positionBoard[it].value }.toSet()
}

/** A position that shows an idea without a step, with its possible notes. */
class HandMarkedExample(
    puzzle: String,
    position: String,
    solution: String,
    override val scenes: List<HandMarkedScene>,
    override val searchSceneIndex: Int,
) : Example(puzzle, position, solution) {
    override val pattern: BoardMarks get() = marksOf(scenes[searchSceneIndex])

    override fun render(sceneIndex: Int): BoardRender = BoardRender(notedBoard, marks = marksOf(scenes[sceneIndex]))

    override fun cellsOf(sceneIndex: Int): List<Int> = scenes[sceneIndex].cells.sorted()

    private fun marksOf(scene: HandMarkedScene): BoardMarks {
        val candidates = scene.cells.associateWith { notedBoard[it].notes }
        return BoardMarks(scene.area, filled = scene.filled, outlined = scene.outlined, candidates = candidates)
    }
}

/**
 * A position with one step of [technique]. [result] names the digit the step places or the notes it removes, as in `r4c9:8 r6c9:38`.
 */
class StepExample(
    puzzle: String,
    position: String,
    solution: String,
    val technique: Technique,
    val result: String,
    override val scenes: List<StepScene>,
) : Example(puzzle, position, solution) {
    val step: HintStep by lazy {
        val digits = position.map { if (it == EMPTY) 0 else it.digitToInt() }
        val changes = candidatesOf(result)
        SudokuEngine().steps(RULES, digits, technique).first { it.removes + setOfNotNull(it.places) == changes }
    }

    /** The reason. A page that has none tells it all with the area. */
    override val searchSceneIndex: Int = scenes.indexOfFirst { it.stage == SceneStage.REASON }.coerceAtLeast(0)

    override val pattern: BoardMarks get() = marksOf(step, HintStage.WHY)

    /** The position, with every possible note if the step is about notes. */
    private val before: Board by lazy { if (step.removes.isEmpty()) positionBoard else notedBoard }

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

    override fun render(sceneIndex: Int): BoardRender = render(scenes[sceneIndex].stage)

    /** The marked cells, or the changed ones once the step is done. */
    override fun cellsOf(sceneIndex: Int): List<Int> =
        render(sceneIndex)
            .marks
            ?.markedCells
            .orEmpty()
            .sorted()

    fun render(stage: SceneStage): BoardRender {
        val marks = marksOf(step, stage.hintStage)
        return BoardRender(
            board = if (stage == SceneStage.DONE) after else before,
            marks = if (stage.showsResult) marks else marks.copy(ruledOut = emptySet(), target = null),
        )
    }
}
