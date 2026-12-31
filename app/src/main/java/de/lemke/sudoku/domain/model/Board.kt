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

package de.lemke.sudoku.domain.model

import de.lemke.sudoku.engine.HintStep
import java.util.Collections

private const val PERCENT_SCALE = 100

class Board private constructor(
    val size: SudokuSize,
    owned: Owned,
    val preserved: PreservedFields,
) {
    private class Owned(val cells: List<Cell>)

    val cells: List<Cell> = Collections.unmodifiableList(owned.cells)

    constructor(
        size: SudokuSize,
        cells: List<Cell>,
        preserved: PreservedFields = PreservedFields.NONE,
    ) : this(size, Owned(cells.toList()), preserved)

    init {
        require(cells.size == size.cellCount) { "Expected ${size.cellCount} cells but got ${cells.size}" }
        val digits = 1..size.value
        cells.forEachIndexed { index, cell ->
            require(cell.solution in digits) { "Cell $index has solution ${cell.solution}" }
            require(cell.value == null || cell.value in digits) { "Cell $index has value ${cell.value}" }
            require(cell.notes.bits ushr size.value == 0) { "Cell $index has notes beyond ${size.value}" }
        }
    }

    val completed: Boolean get() = cells.all { it.correct }

    val progress: Int
        get() {
            val playable = cells.count { it.origin != CellOrigin.GIVEN }
            val solved = cells.count { it.origin != CellOrigin.GIVEN && it.correct }
            return if (playable == 0) PERCENT_SCALE else solved * PERCENT_SCALE / playable
        }

    val completedDigits: Set<Int>
        get() =
            cells
                .filter { it.correct }
                .groupingBy { it.solution }
                .eachCount()
                .filterValues { it >= size.value }
                .keys

    /** The empty cells that hold no note yet. */
    val cellsWithoutNotes: List<Int> get() = cells.indices.filter { cells[it].value == null && cells[it].notes.isEmpty() }

    override fun equals(other: Any?): Boolean = other is Board && size == other.size && cells == other.cells && preserved == other.preserved

    override fun hashCode(): Int = (31 * size.hashCode() + cells.hashCode()) * 31 + preserved.hashCode()

    override fun toString(): String = "Board(size=$size, cells=$cells, preserved=$preserved)"

    operator fun get(index: Int): Cell = cells[index]

    fun position(index: Int): Position = Position.create(index, size)

    fun rowOf(index: Int): List<Int> = rowIndices(position(index).row)

    fun columnOf(index: Int): List<Int> = columnIndices(position(index).column)

    fun blockOf(index: Int): List<Int> = blockIndices(position(index).block)

    fun peers(index: Int): Set<Int> = (rowOf(index) + columnOf(index) + blockOf(index)).toSet() - index

    fun isRowCompleted(row: Int): Boolean = rowIndices(row).all { cells[it].correct }

    fun isColumnCompleted(column: Int): Boolean = columnIndices(column).all { cells[it].correct }

    fun isBlockCompleted(block: Int): Boolean = blockIndices(block).all { cells[it].correct }

    fun initial(): Board =
        Board(
            size,
            Owned(cells.map { if (it.origin == CellOrigin.GIVEN) it.copy(notes = NoteMask.EMPTY) else Cell(it.solution) }),
            preserved,
        )

    fun with(
        index: Int,
        cell: Cell,
    ): Board = Board(size, Owned(cells.toMutableList().also { it[index] = cell }), preserved)

    /** Writes every digit that no correct number excludes into [cellsWithoutNotes]; null when there is no such cell. */
    fun withNotesFilled(): Board? {
        val open = cellsWithoutNotes.toSet()
        if (open.isEmpty()) return null
        return Board(
            size,
            Owned(cells.mapIndexed { index, cell -> if (index in open) cell.copy(notes = NoteMask.of(possibleDigits(index))) else cell }),
            preserved,
        )
    }

    /**
     * Takes the notes away that [step] rules out. A cell that has no notes, or would end without any, gets those that the step leaves it;
     * else the next hint would repeat the step.
     */
    fun withNotesRuledOut(step: HintStep): Board =
        step.removes.groupBy({ it.cell }, { it.digit }).entries.fold(this) { board, (index, digits) ->
            val gone = NoteMask.of(digits)
            val own = board[index].notes - gone
            board.with(index, board[index].copy(notes = if (own.isEmpty()) NoteMask(step.candidates[index]) - gone else own))
        }

    /** The cell to fill in without a reason: [selected] if it is empty, else the empty one with the fewest possible digits. */
    fun cellToFillIn(selected: Int?): Int =
        selected?.takeIf { cells[it].value == null }
            ?: cells.indices.filter { cells[it].value == null }.minBy { possibleDigits(it).size }

    private fun possibleDigits(index: Int): Set<Int> =
        (1..size.value).toSet() -
            peers(index)
                .map { cells[it] }
                .filter { it.correct }
                .map { it.solution }
                .toSet()

    private fun rowIndices(row: Int): List<Int> = List(size.value) { row * size.value + it }

    private fun columnIndices(column: Int): List<Int> = List(size.value) { it * size.value + column }

    private fun blockIndices(block: Int): List<Int> {
        val firstRow = block / size.boxRows * size.boxRows
        val firstColumn = block % size.boxRows * size.boxColumns
        return List(size.value) { (firstRow + it / size.boxColumns) * size.value + firstColumn + it % size.boxColumns }
    }

    companion object {
        fun of(
            size: SudokuSize,
            solution: List<Int>,
            givens: Set<Int>,
        ): Board =
            Board(
                size,
                solution.mapIndexed { index, digit ->
                    if (index in givens) Cell(digit, digit, CellOrigin.GIVEN) else Cell(digit)
                },
            )
    }
}
