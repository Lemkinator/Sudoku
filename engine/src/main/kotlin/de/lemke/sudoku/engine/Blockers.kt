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

/**
 * The fewest filled cells that keep the digit of [place] out of every other open cell of [unit]. A cell that lost the digit to a
 * removal instead has no such blocker.
 */
internal fun Notes.blockersIn(
    unit: IntArray,
    place: Candidate,
): Set<Int> =
    fewestFrom(
        unit
            .filter { it != place.cell && digit(it) == 0 }
            .map { open -> rules.peers[open].filter { digit(it) == place.digit }.sorted() }
            .filter { it.isNotEmpty() },
    )

/** One filled cell for each digit that a peer of [cell] holds. */
internal fun Notes.blockersOf(cell: Int): Set<Int> =
    rules.peers[cell]
        .filter { digit(it) != 0 }
        .groupBy { digit(it) }
        .values
        .map { it.min() }
        .toSet()

/** The smallest set with a cell of each of [choices]. */
private fun fewestFrom(choices: List<List<Int>>): Set<Int> {
    val first = choices.firstOrNull() ?: return emptySet()
    return first.map { cell -> fewestFrom(choices.filter { cell !in it }) + cell }.minBy { it.size }
}
