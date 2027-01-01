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
import de.lemke.sudoku.domain.model.Cell
import de.lemke.sudoku.domain.model.CellOrigin
import de.lemke.sudoku.domain.model.NoteMask
import de.lemke.sudoku.domain.model.Sudoku
import de.lemke.sudoku.domain.model.SudokuSize
import de.lemke.sudoku.engine.Candidate
import de.lemke.sudoku.engine.HintStep
import de.lemke.sudoku.engine.Rules
import de.lemke.sudoku.engine.Solutions
import de.lemke.sudoku.engine.SudokuEngine
import de.lemke.sudoku.engine.Technique
import de.lemke.sudoku.testSudoku
import io.kotest.matchers.types.shouldBeInstanceOf

private const val DIGITS = "123456789ABCDEFG"
private const val EMPTY = '.'

/** A position with a step of [technique] that places or removes [changes]. Both texts hold one character per cell. */
internal class HintBoard(
    private val size: SudokuSize,
    private val technique: Technique,
    private val changes: Set<Candidate>,
    private val givens: String,
    private val position: String,
) {
    private val engine = SudokuEngine()
    private val rules = Rules.boxes(size.boxRows, size.boxColumns)
    private val digits = position.map { DIGITS.indexOf(it) + 1 }

    val step: HintStep by lazy {
        engine.steps(rules, digits, technique).single { it.removes + setOfNotNull(it.places) == changes }
    }

    /** The board without a note. */
    val board: Board by lazy {
        val solution = engine.solve(rules, digits).shouldBeInstanceOf<Solutions.Unique>().board
        val start = Board.of(size, solution, givens.indices.filter { givens[it] != EMPTY }.toSet())
        position.indices.filter { position[it] != EMPTY }.fold(start) { board, index ->
            board.with(index, board[index].copy(value = solution[index]))
        }
    }

    /** The board with every possible note, but none in the cells [without]. */
    fun noted(vararg without: Int): Board =
        board.cells.indices.filter { board[it].value == null && it !in without }.fold(board) { noted, index ->
            noted.with(index, Cell(board[index].solution, notes = NoteMask(step.candidates[index])))
        }

    fun render(
        stage: HintStage,
        board: Board = noted(),
    ) = BoardRender(board, marks = marksOf(step, stage))
}

internal fun notesOf(
    digit: Int,
    vararg cells: Int,
): Set<Candidate> = cells.map { Candidate(it, digit) }.toSet()

internal val HIDDEN_SINGLE =
    HintBoard(
        size = SudokuSize.NINE,
        technique = Technique.BOX_SINGLE,
        changes = notesOf(8, 11),
        givens = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
        position = ".2.5..8..1...39.56.65..8..9.1........8.4...3..59...2.....6.5..3..2..49.1..4...582",
    )

internal val POINTING =
    HintBoard(
        size = SudokuSize.NINE,
        technique = Technique.POINTING,
        changes = notesOf(8, 35, 53),
        givens = "......63.8.7.5.2...6.....5.6.24.1.....8......41.............32...329..859..3.5..1",
        position = "245.1.63.897653214361.2495.6.2471.9.7.8...14.419....7.586147329173296485924385761",
    )

/** The strategy with the longest name. */
internal val RECTANGLE_TYPE_2 =
    HintBoard(
        size = SudokuSize.NINE,
        technique = Technique.UNIQUE_RECTANGLES_2_TO_6,
        changes = notesOf(9, 5, 18),
        givens = "4..1.......26.8..4..1....2.2.9....73....7.5....84.3.1..93.1....6...8.2..5...9.4..",
        position = "4.51......726.81.4..1.4..2.249..1.73136.7.54.7584.391.893214...614.8.239527396481",
    )

internal val COLORING =
    HintBoard(
        size = SudokuSize.NINE,
        technique = Technique.SIMPLE_COLORING,
        changes = notesOf(7, 22),
        givens = ".6352.9..9.....2.........835.7...1..2...4.......89..7...54...28.....6...1....83.9",
        position = "86352.9..9.1.8.2...521.9.83587..2194219745836.3.891572.9541..28.289.6...1..2.83.9",
    )

/** A kite around one box. */
internal val KITE_16 =
    HintBoard(
        size = SudokuSize.SIXTEEN,
        technique = Technique.TWO_STRING_KITE,
        changes = notesOf(2, 127),
        givens =
            "F.5........9.1......C2......AE.....GE..A2.C.9.......5......7CF.." +
                ".2...A..E.3...6...6.G..197.B..D..G.B...8.5.AE..9.7...CFD......4." +
                ".......6.....4..2....G.3A......B..7E9....G41.5.........C...53.A." +
                "...A.8...2E41...E..21......FB6C..6...B..58...974...9.36G.....2.5",
        position =
            "F.5........941.D....C2....5.AE.8...GE..A2FC.9.5...2.59.....7CF.." +
                ".2...A..E.3..B6...6.G..197FB..D..G.B...845.AE..997E.BCFD.1...A4." +
                ".5A....6C....4..2....G.3A......B..7E9.A2DG41.5.......4.C...53.A." +
                "...AF8..62E41...E..21......FB6CA.6G..B.E58...974...9.36G....82E5",
    )

/** A kite whose cells lie in the first and the last columns and in rows 5 to 16. */
internal val WIDE_KITE_16 =
    HintBoard(
        size = SudokuSize.SIXTEEN,
        technique = Technique.TWO_STRING_KITE,
        changes = notesOf(2, 79),
        givens =
            "..5.A..F..8D.....4...D..9...GB6.E..2.36..G7..4....C.....4....52." +
                "....1.B.......8..A..E..5.6...947......2683.9A...G7B5........3.E." +
                "9BE.4....8.52.........7E2.9....62C..9......BD..F7.G.6.D8.......5" +
                ".6.E......5C.G..3.FB.94..7.........4...2..D....E.....5.71...F.D.",
        position =
            "..5.A4.F.28D.....4.72D..95..GB6.E..2536..G7..4F...C.7E..4....52." +
                "....1.B.5..7C.8..A..E..5.6...947.....72683.9A.5.G7B5........36E." +
                "9BE.4....8.52...5.....7E2.9....62C..9.5....BD..F7.G.62D8.......5" +
                ".6.E......5C.G..35FB.94..7..6......4.6.2..D.5..E.....5E71...F.D.",
    )

/** An imported game can have several solutions. It stores one of them. */
private fun imported(
    givens: String,
    digits: String,
    solution: String,
    notes: Map<Int, NoteMask>,
): Sudoku {
    val cells =
        solution.indices.map { index ->
            Cell(
                solution = solution[index].digitToInt(),
                value = digits[index].digitToInt().takeIf { it != 0 },
                origin = if (givens[index] == '0') CellOrigin.PLAYER else CellOrigin.GIVEN,
                notes = notes[index] ?: NoteMask.EMPTY,
            )
        }
    return testSudoku(size = SudokuSize.NINE).copy(board = Board(SudokuSize.NINE, cells))
}

/** Only strategies that assume a single solution go on here. */
internal val TWO_SOLUTIONS =
    imported(
        givens = "030019002009480100107000000681000005300508007004000000406000050000004021010200000",
        digits = "030719642269485173147326598681947235392568417004132986426871359003604821010203764",
        solution = "835719642269485173147326598681947235392568417754132986426871359573694821918253764",
        notes = mapOf(63 to NoteMask.of(5, 7, 9)),
    )

/** The easiest step is a unique rectangle. It fits the stored solution, but not each of the others. */
internal val SEVERAL_SOLUTIONS =
    imported(
        givens = "002801900090600000704000001000010340006000000200000009800050000513029004000000007",
        digits = "002841970090600400704000001900010340006000000200000009807050090513729004009000007",
        solution = "652841973391672485784935621975218346136497258248563719867354192513729864429186537",
        notes = mapOf(60 to NoteMask.of(1, 2), 62 to NoteMask.of(2, 3), 78 to NoteMask.of(1, 2, 5), 79 to NoteMask.of(1, 2, 3, 5)),
    )
