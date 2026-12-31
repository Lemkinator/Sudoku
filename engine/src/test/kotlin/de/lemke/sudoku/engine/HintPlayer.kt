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

package de.lemke.sudoku.engine

/** Plays a puzzle by hints alone, from the correct [digits] and the [notes] on. */
internal class HintPlayer(
    private val rules: Rules,
    private val givens: List<Int>,
    digits: List<Int> = givens,
    notes: Map<Int, Int> = emptyMap(),
) {
    private val engine = SudokuEngine()
    private val digits = digits.toMutableList()
    private val notes = MutableList(rules.cellCount) { notes[it] ?: 0 }

    val openCells: Int get() = digits.count { it == 0 }

    fun hint(
        near: Int? = null,
        checkCancelled: () -> Unit = {},
    ): HintStep? = engine.hint(rules, PlayedBoard(givens, digits, notes), near, checkCancelled)

    /** A cell that has no notes, or would end without any, gets those that the step leaves it. */
    fun carryOut(step: HintStep) {
        step.places?.let { (cell, digit) ->
            digits[cell] = digit
            notes[cell] = 0
        }
        step.removes.groupBy({ it.cell }, { bit(it.digit) }).forEach { (cell, gone) ->
            val kept = gone.sum().inv()
            notes[cell] = (notes[cell] and kept).takeIf { it != 0 } ?: step.candidates[cell] and kept
        }
    }
}

/** What contradicts [solution] in a step, empty for a sound one. */
internal fun HintStep.mistakes(solution: List<Int>): List<String> =
    buildList {
        listOfNotNull(places).filter { solution[it.cell] != it.digit }.forEach { add("$technique places $it") }
        removes.filter { solution[it.cell] == it.digit }.forEach { add("$technique removes $it") }
        candidates.forEachIndexed { cell, mask ->
            if (mask != 0 &&
                mask and bit(solution[cell]) == 0
            ) {
                add("$technique lacks the digit of $cell")
            }
        }
    }
