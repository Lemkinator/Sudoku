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

/** The cells from [end] to the start of [distances], each a neighbor of the one before. */
private fun wayBack(
    end: Int,
    distances: IntArray,
    neighbors: (Int) -> List<Int>,
): List<Int> = (distances[end] downTo 1).runningFold(end) { cell, left -> neighbors(cell).first { distances[it] == left - 1 } }

/** The links between [cells], and their candidates in two groups in turn. */
private fun Notes.chainPattern(cells: List<Int>): Pattern {
    val (odd, even) = cells.withIndex().partition { it.index % 2 == 0 }
    return Pattern(
        cells.zipWithNext(::unitWith).distinct(),
        listOf(odd, even).map { turn -> candidatesIn(turn.map { it.value }, rules.allDigits) },
    )
}

/** Cells with the same two candidates take them in turn: two that lie an odd number of steps apart hold both. */
internal fun Notes.remotePairs(): List<Step> =
    buildList {
        cellsWithCount(2).groupBy { mask(it) }.forEach { (pair, cells) ->
            val neighbors = { cell: Int -> cells.filter { sees(cell, it) } }
            cells.forEach { start ->
                val distances = distances(rules.cellCount, start, neighbors)
                cells
                    .filter { it > start && distances[it] >= SHORTEST_REMOTE_CHAIN && distances[it] % 2 == 1 }
                    .forEach { end ->
                        removalSeenByAllOrNull(Technique.REMOTE_PAIRS, pair, listOf(start, end)) {
                            chainPattern(wayBack(end, distances, neighbors))
                        }?.let(::add)
                    }
            }
        }
    }

/**
 * A chain of cells with two candidates, each linked to the next by a digit they share. If the first is not its free digit, the last is
 * it, so what sees both ends loses it. Each start cell and digit gives what its shortest such chains remove together, or only one of
 * them if the notes explain their steps.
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

    val cells: List<Int> get() = generateSequence(this) { it.previous }.map { it.cell }.toList()

    operator fun contains(other: Int): Boolean = cell == other || previous?.contains(other) == true
}

private fun Notes.xyChain(
    pairs: Set<Int>,
    start: Int,
    free: Int,
): Step? {
    val seen = mutableSetOf<Pair<Int, Int>>()
    var chains = listOf(Link(start, mask(start) - free, previous = null))
    while (chains.isNotEmpty()) {
        chains = chains.flatMap { longer(pairs, it) }.filter { it.cell to it.leaves !in seen }
        chains.forEach { seen += it.cell to it.leaves }
        val steps =
            chains
                .filter { it.leaves == free && it.length >= SHORTEST_XY_CHAIN }
                .mapNotNull { chain ->
                    removalSeenByAllOrNull(Technique.XY_CHAIN, free, listOf(start, chain.cell)) { chainPattern(chain.cells) }
                }
        if (steps.isNotEmpty()) return if (explain) steps.first() else merged(steps)
    }
    return null
}

private fun merged(steps: List<Step>) = Step(Technique.XY_CHAIN, places = null, steps.flatMap { it.removes }.toSet(), NO_PATTERN)

private fun Notes.longer(
    pairs: Set<Int>,
    link: Link,
): List<Link> =
    rules.peers[link.cell]
        .filter { it in pairs && mask(it) and link.leaves != 0 && it !in link }
        .map { Link(it, mask(it) - link.leaves, link) }
