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

private const val CORNERS = 4
private const val MOST_NAKED_SET_CELLS = 3

/** Four cells of two rows, two columns and two boxes that all can take both digits of [pair]. */
private class Rectangle(
    val corners: List<Int>,
    val pair: Int,
)

/** The corner across from corner `i` in [Rectangle.corners]. */
private fun opposite(corner: Int) = CORNERS - 1 - corner

private fun Notes.rectangles(): List<Rectangle> =
    buildList {
        forEachTwo(rows.size) { top, bottom ->
            forEachTwo(columns.size) { left, right ->
                val topLeft = rows[top][left]
                val topRight = rows[top][right]
                val bottomLeft = rows[bottom][left]
                val bottomRight = rows[bottom][right]
                val common = mask(topLeft) and mask(topRight) and mask(bottomLeft) and mask(bottomRight)
                if (common.countOneBits() >= 2 && spansTwoBoxes(topLeft, topRight, bottomLeft, bottomRight)) {
                    val corners = listOf(topLeft, topRight, bottomLeft, bottomRight)
                    forEachTwo(rules.digits) { low, high ->
                        val pair = bit(low + 1) or bit(high + 1)
                        if (common and pair == pair) add(Rectangle(corners, pair))
                    }
                }
            }
        }
    }

private fun Notes.spansTwoBoxes(
    first: Int,
    second: Int,
    third: Int,
    fourth: Int,
): Boolean = (1 shl boxOf(first) or (1 shl boxOf(second)) or (1 shl boxOf(third)) or (1 shl boxOf(fourth))).countOneBits() == 2

private inline fun forEachTwo(
    count: Int,
    action: (Int, Int) -> Unit,
) {
    for (first in 0 until count) {
        for (second in first + 1 until count) action(first, second)
    }
}

/** The pair in its four corners and, as the second group, what else they hold and the candidates of [set]. */
private fun Notes.rectanglePattern(
    rectangle: Rectangle,
    shared: List<IntArray> = emptyList(),
    set: List<Int> = emptyList(),
): Pattern {
    val crossing = (rows + columns).filter { line -> rectangle.corners.any { it in line } }
    return Pattern(
        (crossing + shared).map { it.toList() }.distinct(),
        listOf(
            candidatesIn(rectangle.corners, rectangle.pair),
            candidatesIn(rectangle.corners, rectangle.pair.inv()) + candidatesIn(set, rules.allDigits),
        ),
    )
}

/** Three corners hold only the pair: the fourth would give a second solution with either of its digits. */
internal fun Notes.uniqueRectangles(): List<Step> =
    rectangles().mapNotNull { rectangle ->
        val roof = rectangle.corners.filter { mask(it) != rectangle.pair }
        if (roof.size == 1) removal(Technique.UNIQUE_RECTANGLE_1, roof, rectangle.pair) { rectanglePattern(rectangle) } else null
    }

/** The types 2 to 6: the corners with more than the pair must not all end up with it. */
internal fun Notes.otherUniqueRectangles(): List<Step> =
    buildList {
        rectangles().forEach { rectangle ->
            val roof = rectangle.corners.filter { mask(it) != rectangle.pair }
            val extras = roof.fold(0) { found, cell -> found or (mask(cell) and rectangle.pair.inv()) }
            val sameSingle = extras.countOneBits() == 1
            if (sameSingle && roof.size in 2 until CORNERS) {
                removalSeenByAllOrNull(Technique.UNIQUE_RECTANGLES_2_TO_6, extras, roof) { rectanglePattern(rectangle) }?.let(::add)
            }
            if (roof.size == 2) {
                if (!sees(roof[0], roof[1])) {
                    addAll(diagonalRectangle(rectangle, roof))
                } else {
                    addAll(adjacentRectangle(rectangle, roof, extras))
                }
            }
        }
    }

/** Types 3 and 4: the two corners share a line, and with it maybe a box. */
private fun Notes.adjacentRectangle(
    rectangle: Rectangle,
    roof: List<Int>,
    extras: Int,
): List<Step> =
    units.filter { unit -> roof.all { it in unit } }.flatMap { unit ->
        val virtual = if (extras.countOneBits() > 1) virtualNakedSets(rectangle, unit, roof, extras) else emptyList()
        virtual + lockedRectangle(rectangle, unit, roof)
    }

/** Type 3: the extra digits of the two corners act as one cell of a naked set in a unit they share. */
private fun Notes.virtualNakedSets(
    rectangle: Rectangle,
    unit: IntArray,
    roof: List<Int>,
    extras: Int,
): List<Step> =
    buildList {
        val open = unit.filter { it !in roof && mask(it) != 0 }
        val masks = IntArray(open.size) { mask(open[it]) }
        for (size in 1..MOST_NAKED_SET_CELLS) {
            choose(masks, size, limit = size + 1, base = extras) { chosen, digits ->
                val set = chosen.map { open[it] }
                removalOrNull(Technique.UNIQUE_RECTANGLES_2_TO_6, open.filter { it !in set }, digits) {
                    rectanglePattern(rectangle, listOf(unit), set)
                }?.let(::add)
            }
        }
    }

/** Type 4: a digit of the pair has no other place in a shared unit, so neither corner takes the other one. */
private fun Notes.lockedRectangle(
    rectangle: Rectangle,
    unit: IntArray,
    roof: List<Int>,
): List<Step> =
    buildList {
        rectangle.pair.forEachBit { digit ->
            val locked = 1 shl digit
            if (cellsWith(unit, locked).all { it in roof }) {
                add(
                    removal(Technique.UNIQUE_RECTANGLES_2_TO_6, roof, rectangle.pair - locked) {
                        rectanglePattern(rectangle, listOf(unit))
                    },
                )
            }
        }
    }

/** Type 6: a digit of the pair fits only in the corners in their rows and columns, so it takes the two that hold only the pair. */
private fun Notes.diagonalRectangle(
    rectangle: Rectangle,
    roof: List<Int>,
): List<Step> =
    buildList {
        rectangle.pair.forEachBit { digit ->
            val locked = 1 shl digit
            if (rectangle.corners.all { keepsToCorners(it, locked, rectangle.corners) }) {
                add(removal(Technique.UNIQUE_RECTANGLES_2_TO_6, roof, locked) { rectanglePattern(rectangle) })
            }
        }
    }

private fun Notes.keepsToCorners(
    cell: Int,
    mask: Int,
    corners: List<Int>,
): Boolean =
    lines
        .filter { cell in it }
        .all { line -> cellsWith(line, mask).all { it in corners } }

/**
 * One corner holds only the pair, and a digit of it has no place outside the rectangle in the row and column of the opposite corner:
 * that corner cannot take the other digit.
 */
internal fun Notes.hiddenRectangles(): List<Step> =
    buildList {
        rectangles().forEach { rectangle ->
            rectangle.corners.forEachIndexed { index, clean ->
                val across = rectangle.corners[opposite(index)]
                if (mask(clean) == rectangle.pair && mask(across) != rectangle.pair) {
                    rectangle.pair.forEachBit { digit ->
                        val locked = 1 shl digit
                        if (keepsToCorners(across, locked, rectangle.corners)) {
                            add(
                                removal(Technique.HIDDEN_RECTANGLE, listOf(across), rectangle.pair - locked) {
                                    rectanglePattern(rectangle)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
