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

private const val SHORTEST_REMOTE_CHAIN = 3
private const val SHORTEST_XY_CHAIN = 4

/** The number of steps from [start] to every cell that [neighbors] reaches from it, -1 for the others. */
internal fun distances(
    cellCount: Int,
    start: Int,
    neighbors: (Int) -> List<Int>,
): IntArray {
    val distances = IntArray(cellCount) { -1 }
    distances[start] = 0
    val queue = ArrayDeque(listOf(start))
    while (queue.isNotEmpty()) {
        val cell = queue.removeFirst()
        neighbors(cell).filter { distances[it] < 0 }.forEach {
            distances[it] = distances[cell] + 1
            queue += it
        }
    }
    return distances
}

/** Cells with the same two candidates take them in turn: two that lie an odd number of steps apart hold both. */
internal fun Notes.remotePairs(): List<Step> =
    buildList {
        cellsWithCount(2).groupBy { mask(it) }.forEach { (pair, cells) ->
            cells.forEach { start ->
                val distances = distances(rules.cellCount, start) { cell -> cells.filter { sees(cell, it) } }
                cells
                    .filter { it > start && distances[it] >= SHORTEST_REMOTE_CHAIN && distances[it] % 2 == 1 }
                    .forEach { end -> removalSeenByAll(Technique.REMOTE_PAIRS, pair, listOf(start, end))?.let(::add) }
            }
        }
    }

/**
 * A chain of cells with two candidates, each linked to the next by a digit they share. If the first is not its free digit, the last is
 * it, so what sees both ends loses it. Each start cell and digit gives its shortest such chain.
 */
internal fun Notes.xyChains(): List<Step> =
    buildList {
        val pairs = cellsWithCount(2).toSet()
        pairs.forEach { start ->
            mask(start).forEachBit { digit -> xyChain(pairs, start, 1 shl digit)?.let(::add) }
        }
    }

/** A cell of a chain, left by the digit [leaves]. */
private class Link(
    val cell: Int,
    val leaves: Int,
    val previous: Link?,
) {
    val length: Int = (previous?.length ?: 0) + 1

    operator fun contains(other: Int): Boolean = cell == other || previous?.contains(other) == true
}

private fun Notes.xyChain(
    pairs: Set<Int>,
    start: Int,
    free: Int,
): Step? {
    val seen = mutableSetOf<Pair<Int, Int>>()
    val queue = ArrayDeque(listOf(Link(start, mask(start) - free, previous = null)))
    while (queue.isNotEmpty()) {
        val link = queue.removeFirst()
        val longer =
            rules.peers[link.cell]
                .filter { it in pairs && mask(it) and link.leaves != 0 && it !in link }
                .map { Link(it, mask(it) - link.leaves, link) }
                .filter { seen.add(it.cell to it.leaves) }
        longer
            .filter { it.leaves == free && it.length >= SHORTEST_XY_CHAIN }
            .firstNotNullOfOrNull { removalSeenByAll(Technique.XY_CHAIN, free, listOf(start, it.cell)) }
            ?.let { return it }
        queue += longer
    }
    return null
}
