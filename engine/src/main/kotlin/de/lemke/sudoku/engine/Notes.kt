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

private const val PAIR = 2
private const val TRIPLE = 3
private const val QUAD = 4

/** The box of a cell that lies in none. */
internal const val NO_BOX = -1

/**
 * The working state of a solver: the digit of each filled cell and the candidates of each empty one. A set of digits is a mask with
 * bit `digit - 1` per digit. It starts with the plain notes: every digit that no peer holds. Its steps carry a pattern if it can
 * [explain] them, else [NO_PATTERN].
 */
internal class Notes(
    val rules: Rules,
    puzzle: List<Int>,
    val explain: Boolean = false,
) {
    private val digits = puzzle.toIntArray()
    private val candidates =
        IntArray(rules.cellCount) { cell ->
            if (digits[cell] != 0) {
                0
            } else {
                rules.peers[cell].fold(rules.allDigits) { mask, peer -> if (digits[peer] == 0) mask else mask and bit(digits[peer]).inv() }
            }
        }

    /** The units that hold every digit, told apart by the cells they share with the grid. */
    val units: List<IntArray> = rules.units.filter { it.size == rules.digits }.map { unit -> unit.sorted().toIntArray() }

    /** Row `i` holds the cells of row `i` from left to right, column `j` those of column `j` from the top. */
    val rows: List<IntArray> = linesBy { it / rules.digits }
    val columns: List<IntArray> = linesBy { it % rules.digits }
    val lines: List<IntArray> = rows + columns
    val boxes: List<IntArray> = units - lines.toSet()
    private val boxOfCell =
        IntArray(rules.cellCount) { NO_BOX }.also { boxOfCell ->
            boxes.forEachIndexed { box, cells -> cells.forEach { boxOfCell[it] = box } }
        }

    val isComplete: Boolean get() = digits.none { it == 0 }

    /** The digit in [cell], 0 while it is empty. */
    fun digit(cell: Int): Int = digits[cell]

    /** The candidates of [cell], none once it is filled. */
    fun mask(cell: Int): Int = candidates[cell]

    /** The cells of [unit] that can take a digit of [mask]. */
    fun cellsWith(
        unit: IntArray,
        mask: Int,
    ): List<Int> = unit.filter { candidates[it] and mask != 0 }

    /** Where in [unit] a digit of [mask] can go: bit `i` stands for `unit[i]`. */
    fun positions(
        unit: IntArray,
        mask: Int,
    ): Int {
        var positions = 0
        for (index in unit.indices) {
            if (candidates[unit[index]] and mask != 0) positions = positions or (1 shl index)
        }
        return positions
    }

    /** The index in [boxes] of the box of [cell], [NO_BOX] if it lies in none. */
    fun boxOf(cell: Int): Int = boxOfCell[cell]

    fun sharesBox(
        first: Int,
        second: Int,
    ): Boolean = boxOfCell[first] != NO_BOX && boxOfCell[first] == boxOfCell[second]

    /** Whether two cells share a unit. */
    fun sees(
        first: Int,
        second: Int,
    ): Boolean = rules.sights[first][second]

    fun cellsWithCount(count: Int): List<Int> = candidates.indices.filter { candidates[it].countOneBits() == count }

    /** The units of [among] with two places for a digit of [mask], each as those two cells. */
    fun links(
        mask: Int,
        among: List<IntArray> = units,
    ): List<IntArray> = among.filter { positions(it, mask).countOneBits() == 2 }.map { cellsWith(it, mask).toIntArray() }

    /** The unit of [among] whose only places for the digit of [mask] are the two cells of [link]. */
    fun unitOfLink(
        link: IntArray,
        mask: Int,
        among: List<IntArray> = units,
    ): List<Int> = among.first { unit -> link.all { it in unit } && positions(unit, mask).countOneBits() == 2 }.toList()

    /** A unit with two cells that see each other. */
    fun unitWith(
        first: Int,
        second: Int,
    ): List<Int> = rules.units.first { first in it && second in it }

    /** The box, the row and the column of [cell]. */
    fun unitsAround(cell: Int): List<List<Int>> = (boxes + lines).filter { cell in it }.map { it.toList() }

    /** The step that takes the digits of [mask] out of the cells that see all of [cells], null if none of them holds one. */
    fun removalSeenByAllOrNull(
        technique: Technique,
        mask: Int,
        cells: List<Int>,
        pattern: () -> Pattern,
    ): Step? {
        val targets = rules.peers[cells[0]].filter { cell -> cells.all { it == cells[0] || sees(it, cell) } }
        return removalOrNull(technique, targets, mask, pattern)
    }

    /** The step that takes the digits of [mask] out of [cells], null if none of them holds one. */
    fun removalOrNull(
        technique: Technique,
        cells: Iterable<Int>,
        mask: Int,
        pattern: () -> Pattern,
    ): Step? = if (cells.any { candidates[it] and mask != 0 }) removal(technique, cells, mask, pattern) else null

    /** The step that takes the digits of [mask] out of [cells], at least one of which holds one. */
    fun removal(
        technique: Technique,
        cells: Iterable<Int>,
        mask: Int,
        pattern: () -> Pattern,
    ): Step = Step(technique, places = null, candidatesIn(cells, mask), patternOf(pattern))

    fun placing(
        technique: Technique,
        place: Candidate,
        pattern: () -> Pattern,
    ): Step = Step(technique, place, removes = emptySet(), patternOf(pattern))

    /** The digits of [mask] that [cells] can still take. */
    fun candidatesIn(
        cells: Iterable<Int>,
        mask: Int,
    ): Set<Candidate> {
        val found = mutableSetOf<Candidate>()
        cells.forEach { cell -> (candidates[cell] and mask).forEachBit { found += Candidate(cell, it + 1) } }
        return found
    }

    /** Every step that [technique] offers now. Patterns with the same effect are one step. */
    fun steps(technique: Technique): List<Step> = find(technique).distinctBy { it.places to it.removes }

    fun apply(step: Step) {
        step.places?.let { (cell, digit) -> place(cell, digit) }
        ruleOut(step.removes)
    }

    fun ruleOut(removes: Set<Candidate>) {
        removes.forEach { (cell, digit) -> candidates[cell] = candidates[cell] and bit(digit).inv() }
    }

    private fun patternOf(pattern: () -> Pattern): Pattern = if (explain) pattern() else NO_PATTERN

    private fun linesBy(index: (Int) -> Int): List<IntArray> =
        units.filter { unit -> unit.all { index(it) == index(unit[0]) } }.sortedBy { index(it[0]) }

    private fun place(
        cell: Int,
        digit: Int,
    ) {
        digits[cell] = digit
        candidates[cell] = 0
        for (peer in rules.peers[cell]) candidates[peer] = candidates[peer] and bit(digit).inv()
    }

    private fun find(technique: Technique): List<Step> =
        when (technique) {
            Technique.FULL_HOUSE -> fullHouses()
            Technique.BOX_SINGLE -> hiddenSingles(technique, boxes)
            Technique.LINE_SINGLE -> hiddenSingles(technique, lines)
            Technique.NAKED_SINGLE -> nakedSingles()
            Technique.POINTING -> lockedCandidates(technique, from = boxes, into = lines)
            Technique.CLAIMING -> lockedCandidates(technique, from = lines, into = boxes)
            Technique.NAKED_PAIR -> nakedSets(technique, PAIR)
            Technique.HIDDEN_PAIR -> hiddenSets(technique, PAIR)
            Technique.NAKED_TRIPLE -> nakedSets(technique, TRIPLE)
            Technique.HIDDEN_TRIPLE -> hiddenSets(technique, TRIPLE)
            Technique.X_WING -> fish(technique, PAIR)
            Technique.SKYSCRAPER -> skyscrapers()
            Technique.TWO_STRING_KITE -> kites()
            Technique.XY_WING -> xyWings(technique, pivotSize = PAIR)
            Technique.W_WING -> wWings()
            Technique.SWORDFISH -> fish(technique, TRIPLE)
            Technique.UNIQUE_RECTANGLE_1 -> uniqueRectangles()
            Technique.NAKED_QUAD -> nakedSets(technique, QUAD)
            Technique.HIDDEN_QUAD -> hiddenSets(technique, QUAD)
            Technique.XYZ_WING -> xyWings(technique, pivotSize = TRIPLE)
            Technique.SIMPLE_COLORING -> simpleColoring()
            Technique.REMOTE_PAIRS -> remotePairs()
            Technique.EMPTY_RECTANGLE -> emptyRectangles()
            Technique.UNIQUE_RECTANGLES_2_TO_6 -> otherUniqueRectangles()
            Technique.HIDDEN_RECTANGLE -> hiddenRectangles()
            Technique.BUG_PLUS_ONE -> bugPlusOne()
            Technique.JELLYFISH -> fish(technique, QUAD)
            Technique.FINNED_FISH -> finnedFish(technique, PAIR) + finnedFish(technique, TRIPLE)
            Technique.XY_CHAIN -> xyChains()
        }
}

/** The mask of one [digit]. */
internal fun bit(digit: Int): Int = 1 shl digit - 1

/** Calls [action] with the index of each set bit, from the lowest up. */
internal inline fun Int.forEachBit(action: (Int) -> Unit) {
    var rest = this
    while (rest != 0) {
        action(rest.countTrailingZeroBits())
        rest = rest and rest - 1
    }
}
