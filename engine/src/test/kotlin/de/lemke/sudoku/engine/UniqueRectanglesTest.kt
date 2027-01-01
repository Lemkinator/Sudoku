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

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.ShouldSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe

private const val MOST_SET_CELLS = 3
private const val PAIR_MASK = 0b11
private const val PERCENT = 100
private const val MOST_OPEN_PERCENT = 40

private val RECTANGLE_TECHNIQUES = listOf(Technique.UNIQUE_RECTANGLE_1, Technique.UNIQUE_RECTANGLES_2_TO_6, Technique.HIDDEN_RECTANGLE)

/** Finds the same steps as the engine, from every pair of digits that the corners of a rectangle share. */
private class EveryRectangle(
    private val notes: Notes,
) {
    private val side = notes.rules.digits
    private val cells = 0 until notes.rules.cellCount
    private val found = RECTANGLE_TECHNIQUES.associateWith { mutableSetOf<Set<Candidate>>() }

    fun steps(): Map<Technique, Set<Set<Candidate>>> {
        for (top in 0 until side) {
            for (bottom in top + 1 until side) {
                for (left in 0 until side) {
                    for (right in left + 1 until side) {
                        check(listOf(top * side + left, top * side + right, bottom * side + left, bottom * side + right))
                    }
                }
            }
        }
        return found
    }

    private fun check(corners: List<Int>) {
        val common = corners.fold(notes.rules.allDigits) { shared, cell -> shared and notes.mask(cell) }
        if (common.countOneBits() < 2 || corners.map(notes::boxOf).distinct().size != 2) return
        for (low in 1..side) {
            for (high in low + 1..side) {
                val pair = bit(low) or bit(high)
                if (common and pair == pair) check(corners, pair)
            }
        }
    }

    private fun check(
        corners: List<Int>,
        pair: Int,
    ) {
        val roof = corners.filter { notes.mask(it) != pair }
        val extras = roof.fold(0) { all, cell -> all or notes.mask(cell) } and pair.inv()
        if (roof.size == 1) add(Technique.UNIQUE_RECTANGLE_1, roof, pair)
        if (roof.size in 2..3 && extras.countOneBits() == 1) {
            add(Technique.UNIQUE_RECTANGLES_2_TO_6, cells.filter { cell -> roof.all { notes.sees(it, cell) } }, extras)
        }
        if (roof.size == 2 && notes.sees(roof[0], roof[1])) checkSharedUnits(roof, pair, extras)
        pair.forEachBit { index ->
            val digit = 1 shl index
            if (roof.size == 2 && !notes.sees(roof[0], roof[1]) && corners.all { staysInside(it, digit, corners) }) {
                add(Technique.UNIQUE_RECTANGLES_2_TO_6, roof, digit)
            }
            corners.forEachIndexed { corner, clean ->
                val across = corners[corners.lastIndex - corner]
                if (clean !in roof && across in roof && staysInside(across, digit, corners)) {
                    add(Technique.HIDDEN_RECTANGLE, listOf(across), pair - digit)
                }
            }
        }
    }

    private fun checkSharedUnits(
        roof: List<Int>,
        pair: Int,
        extras: Int,
    ) = notes.units.filter { unit -> roof.all { it in unit } }.forEach { unit ->
        val others = unit.filter { it !in roof && notes.mask(it) != 0 }
        if (extras.countOneBits() > 1) {
            val masks = IntArray(others.size) { notes.mask(others[it]) }
            for (size in 1..MOST_SET_CELLS) {
                choose(masks, size, limit = size + 1, base = extras) { chosen, digits ->
                    add(Technique.UNIQUE_RECTANGLES_2_TO_6, others.filterIndexed { index, _ -> index !in chosen }, digits)
                }
            }
        }
        pair.forEachBit { index ->
            val digit = 1 shl index
            if (others.none { notes.mask(it) and digit != 0 }) add(Technique.UNIQUE_RECTANGLES_2_TO_6, roof, pair - digit)
        }
    }

    /** Whether the row and the column of [cell] hold [digit] only in [corners]. */
    private fun staysInside(
        cell: Int,
        digit: Int,
        corners: List<Int>,
    ): Boolean = cells.none { (it / side == cell / side || it % side == cell % side) && it !in corners && notes.mask(it) and digit != 0 }

    private fun add(
        technique: Technique,
        from: List<Int>,
        digits: Int,
    ) {
        val removes = notes.candidatesIn(from, digits)
        if (removes.isNotEmpty()) found.getValue(technique) += removes
    }
}

/** Notes in which a random rectangle and some other cells hold the same pair. */
private fun randomNotes(
    rules: Rules,
    seed: Long,
): Notes {
    val random = SplitMix64(seed)
    val open = random.below(2 * MOST_OPEN_PERCENT) - MOST_OPEN_PERCENT
    val clean = random.below(PERCENT)
    val rows = List(2) { random.below(rules.digits) }
    val columns = List(2) { random.below(rules.digits) }
    val notes = Notes(rules, List(rules.cellCount) { 0 }, explain = true)
    repeat(rules.cellCount) { cell ->
        val noise = (random.next() and random.next()).toInt() and rules.allDigits
        val isCorner = cell / rules.digits in rows && cell % rules.digits in columns
        val mask =
            when {
                !isCorner && random.below(PERCENT) >= open -> noise and PAIR_MASK.inv()
                random.below(PERCENT) < clean -> PAIR_MASK
                else -> noise or PAIR_MASK
            }
        notes.ruleOut(notes.candidatesIn(listOf(cell), mask.inv()))
    }
    return notes
}

class UniqueRectanglesTest :
    ShouldSpec({
        listOf(
            Triple("4x4", Rules.boxes(2, 2), 400L),
            Triple("6x6", Rules.boxes(2, 3), 150L),
            Triple("9x9", Rules.boxes(3, 3), 150L),
            Triple("16x16", Rules.boxes(4, 4), 1_500L),
        ).forEach { (size, rules, boards) ->
            should("find on $size every step that a list of all pairs of digits finds") {
                val counts = RECTANGLE_TECHNIQUES.associateWith { 0 }.toMutableMap()
                for (seed in 0 until boards) {
                    val notes = randomNotes(rules, seed)
                    val expected = EveryRectangle(notes).steps()
                    RECTANGLE_TECHNIQUES.forEach { technique ->
                        val steps =
                            notes
                                .steps(technique)
                                .map { it.removes }
                                .filter { it.isNotEmpty() }
                                .toSet()
                        withClue("seed $seed $technique") { steps shouldBe expected.getValue(technique) }
                        counts[technique] = counts.getValue(technique) + steps.size
                    }
                }
                counts.forEach { (technique, count) -> withClue(technique) { count shouldBeGreaterThan 20 } }
            }
        }
    })
