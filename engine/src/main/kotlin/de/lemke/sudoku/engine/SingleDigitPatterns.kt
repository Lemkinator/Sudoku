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

/** Two parallel lines with two places each that share one crossing line: what sees both other ends loses the digit. */
internal fun Notes.skyscrapers(): List<Step> =
    buildList {
        listOf(rows, columns).forEach { lines ->
            rules.allDigits.forEachBit { digit ->
                val mask = 1 shl digit
                val places = lines.map { positions(it, mask) }
                val open = lines.indices.filter { places[it].countOneBits() == 2 }
                open.forEachIndexed { index, first ->
                    open.drop(index + 1).forEach { second ->
                        val shared = places[first] and places[second]
                        if (shared.countOneBits() == 1) {
                            val firstEnd = lines[first][(places[first] - shared).countTrailingZeroBits()]
                            val secondEnd = lines[second][(places[second] - shared).countTrailingZeroBits()]
                            removalSeenByAllOrNull(Technique.SKYSCRAPER, mask, listOf(firstEnd, secondEnd)) {
                                val pair = listOf(lines[first], lines[second])
                                val joined = pair.map { it[shared.countTrailingZeroBits()] }
                                twoLinks(pair.map { it.toList() }, listOf(firstEnd, secondEnd), joined, mask)
                            }?.let(::add)
                        }
                    }
                }
            }
        }
    }

/** A row and a column with two places each, one of each in the same box: what sees both other ends loses the digit. */
internal fun Notes.kites(): List<Step> =
    buildList {
        rules.allDigits.forEachBit { digit ->
            val mask = 1 shl digit
            val columnLinks = links(mask, columns)
            links(mask, rows).forEach { row ->
                columnLinks.filter { column -> column.none { it in row } }.forEach { column -> addAll(kitesOf(mask, row, column)) }
            }
        }
    }

private fun Notes.kitesOf(
    mask: Int,
    row: IntArray,
    column: IntArray,
): List<Step> =
    buildList {
        row.forEachIndexed { rowEnd, rowCell ->
            column.forEachIndexed { columnEnd, columnCell ->
                if (sharesBox(rowCell, columnCell)) {
                    val ends = listOf(row[1 - rowEnd], column[1 - columnEnd])
                    removalSeenByAllOrNull(Technique.TWO_STRING_KITE, mask, ends) {
                        val units = listOf(unitOfLink(row, mask, lines), unitOfLink(column, mask, lines), boxes[boxOf(rowCell)].toList())
                        twoLinks(units, ends, listOf(rowCell, columnCell), mask)
                    }?.let(::add)
                }
            }
        }
    }

private fun Notes.twoLinks(
    units: List<List<Int>>,
    ends: List<Int>,
    joined: List<Int>,
    mask: Int,
) = Pattern(units, listOf(candidatesIn(ends, mask), candidatesIn(joined, mask)))

/** The cell that loses the digit through [link]. */
private class LinkedTarget(
    val cell: Int,
    val link: IntArray,
)

/**
 * A box whose places of a digit lie in one row and one column, and a strong link from one of the two to a cell outside: the cell where
 * the line through that far end meets the other arm loses the digit.
 */
internal fun Notes.emptyRectangles(): List<Step> =
    buildList {
        rules.allDigits.forEachBit { digit ->
            val mask = 1 shl digit
            val rowLinks = links(mask, rows)
            val columnLinks = links(mask, columns)
            boxes.forEach { box ->
                val places = cellsWith(box, mask)
                val placeColumns = places.map { it % rules.digits }.distinct()
                places.map { it / rules.digits }.distinct().forEach { row ->
                    placeColumns.forEach { column ->
                        if (formsCross(places, row, column)) {
                            val targets = emptyRectangleTargets(box, row, column, rowLinks, columnLinks)
                            targets.forEach { target ->
                                removalOrNull(Technique.EMPTY_RECTANGLE, listOf(target.cell), mask) {
                                    Pattern(
                                        listOf(box.toList(), unitOfLink(target.link, mask, lines)),
                                        listOf(candidatesIn(places, mask), candidatesIn(target.link.asList(), mask)),
                                    )
                                }?.let(::add)
                            }
                        }
                    }
                }
            }
        }
    }

private fun Notes.formsCross(
    places: List<Int>,
    row: Int,
    column: Int,
): Boolean {
    val width = rules.digits
    return places.all { it / width == row || it % width == column } &&
        places.any { it / width == row && it % width != column } &&
        places.any { it % width == column && it / width != row }
}

private fun Notes.emptyRectangleTargets(
    box: IntArray,
    row: Int,
    column: Int,
    rowLinks: List<IntArray>,
    columnLinks: List<IntArray>,
): List<LinkedTarget> {
    val width = rules.digits
    val fromRow =
        columnLinks.flatMap { link ->
            link
                .indices
                .filter { link[it] / width == row && link[it] !in box }
                .map { link[1 - it] / width }
                .filter { far -> box.none { it / width == far } }
                .map { far -> LinkedTarget(far * width + column, link) }
        }
    val fromColumn =
        rowLinks.flatMap { link ->
            link
                .indices
                .filter { link[it] % width == column && link[it] !in box }
                .map { link[1 - it] % width }
                .filter { far -> box.none { it % width == far } }
                .map { far -> LinkedTarget(row * width + far, link) }
        }
    return fromRow + fromColumn
}

/**
 * The strong links of a digit, colored in turn. A color that meets itself is wrong everywhere; otherwise what sees both colors of a
 * chain loses the digit.
 */
internal fun Notes.simpleColoring(): List<Step> =
    buildList {
        rules.allDigits.forEachBit { digit ->
            val mask = 1 shl digit
            val links = links(mask)
            val colored = mutableSetOf<Int>()
            links.flatMap { it.asIterable() }.forEach { start ->
                if (start !in colored) {
                    val distances = distances(rules.cellCount, start) { cell -> partners(links, cell) }
                    val chain = distances.indices.filter { distances[it] >= 0 }
                    colored += chain
                    colorStep(mask, chain.partition { distances[it] % 2 == 0 }) { connections(mask, links, distances) }?.let(::add)
                }
            }
        }
    }

private fun partners(
    links: List<IntArray>,
    cell: Int,
): List<Int> = links.filter { cell in it }.map { if (it[0] == cell) it[1] else it[0] }

/** One unit for each cell of a chain but its start, that of a link to a cell one step nearer to it. */
private fun Notes.connections(
    mask: Int,
    links: List<IntArray>,
    distances: IntArray,
): List<List<Int>> =
    distances.indices
        .filter { distances[it] > 0 }
        .map { cell -> links.first { link -> cell in link && link.any { distances[it] == distances[cell] - 1 } } }
        .map { unitOfLink(it, mask) }
        .distinct()

private fun Notes.colorStep(
    mask: Int,
    colors: Pair<List<Int>, List<Int>>,
    units: () -> List<List<Int>>,
): Step? {
    val (first, second) = colors
    val wrong = listOf(first, second).firstOrNull { color -> color.any { cell -> color.any { sees(cell, it) } } }
    val targets =
        wrong ?: (0 until rules.cellCount).filter { cell -> first.any { sees(cell, it) } && second.any { sees(cell, it) } }
    return removalOrNull(Technique.SIMPLE_COLORING, targets, mask) {
        Pattern(units(), listOf(candidatesIn(first, mask), candidatesIn(second, mask)))
    }
}
